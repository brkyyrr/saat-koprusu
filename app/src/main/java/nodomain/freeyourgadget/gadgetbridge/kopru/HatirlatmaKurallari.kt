package nodomain.freeyourgadget.gadgetbridge.kopru

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** İlaç ve su hatırlatmasının kuralları: ne zaman, kaç kez, hangi yanıt ne demek. Android'e bağlı değildir. */
object HatirlatmaKurallari {
    const val SU = 0
    const val ERTELE_DK = 10L
    /** Yanıtlanmayan ilaç hatırlatması en çok bu kadar kez gelir; su bir kez gelir. */
    const val ILAC_TEKRAR = 3
    /** Telefon kapalıyken geçen hatırlatma, bundan eskiyse artık gönderilmez. */
    const val EN_GEC_SAAT = 2L
    const val SAKLAMA_GUN = 90L

    data class Ilac(val no: Int, val ad: String, val saatler: List<LocalTime>, val eklendi: LocalDateTime)
    data class Su(val acik: Boolean, val bas: LocalTime, val bit: LocalTime, val aralikDk: Int, val acildi: LocalDateTime)

    /** no 0 ise su, değilse ilacın numarası */
    data class Doz(val no: Int, val an: LocalDateTime)

    /** ad burada da durur; ilaç silinse bile geçmişte adı görünür. sonraki null ise yeniden hatırlatılmaz. */
    data class Durum(val ad: String, val gonderim: Int = 0, val sonraki: LocalDateTime? = null, val alindi: LocalDateTime? = null)

    data class Plan(val ilaclar: List<Ilac>, val su: Su, val durumlar: Map<Doz, Durum>) {
        val acik get() = su.acik || ilaclar.isNotEmpty()
    }

    fun suSaatleri(su: Su): List<LocalTime> {
        val ilk = su.bas.toSecondOfDay() / 60
        val son = su.bit.toSecondOfDay() / 60
        if (su.aralikDk < 15 || son < ilk) return emptyList()
        return (ilk..son step su.aralikDk).map { LocalTime.of(it / 60, it % 60) }
    }

    /** Plana göre o gün sırası gelecek dozlar. Eklenmeden önceki saatler sayılmaz: 10.30'da eklenen 09.00 ilacı bugün çalmaz. */
    fun planli(p: Plan, gun: LocalDate): List<Doz> = buildList {
        for (i in p.ilaclar) for (s in i.saatler) gun.atTime(s).let { if (it >= i.eklendi) add(Doz(i.no, it)) }
        if (p.su.acik) for (s in suSaatleri(p.su)) gun.atTime(s).let { if (it >= p.su.acildi) add(Doz(SU, it)) }
    }

    /** Günün listesi: plandakiler ve kaydı olanlar, saat sırasıyla. */
    fun gunluk(p: Plan, gun: LocalDate): List<Doz> =
        (planli(p, gun) + p.durumlar.keys.filter { it.an.toLocalDate() == gun }).distinct().sortedWith(compareBy({ it.an }, { it.no }))

    private fun planliUcGun(p: Plan, simdi: LocalDateTime) = (-1L..1L).flatMap { planli(p, simdi.toLocalDate().plusDays(it)) }.filter { it !in p.durumlar }

    /** Şimdi gönderilecekler: vakti yeni gelen dozlar ile ertelenen ya da yanıtlanmayanlar. */
    fun vadesi(p: Plan, simdi: LocalDateTime): List<Doz> {
        val enEski = simdi.minusHours(EN_GEC_SAAT)
        fun vakti(an: LocalDateTime?) = an != null && an <= simdi && an > enEski
        val yeni = planliUcGun(p, simdi).filter { vakti(it.an) }
        val tekrar = p.durumlar.filter { (_, d) -> d.alindi == null && vakti(d.sonraki) }.keys
        // Su için yalnız en yenisi: telefon uykudan kalkınca arka arkaya su bildirimi gelmesin
        val hepsi = (yeni + tekrar).sortedBy { it.an }
        val su = hepsi.lastOrNull { it.no == SU }
        return hepsi.filter { it.no != SU || it == su }
    }

    /** Alarmın kurulacağı an; bekleyen yoksa null. */
    fun sonraki(p: Plan, simdi: LocalDateTime): LocalDateTime? =
        (planliUcGun(p, simdi).map { it.an } + p.durumlar.values.filter { it.alindi == null }.mapNotNull { it.sonraki }).filter { it > simdi }.minOrNull()

    fun gonderildi(p: Plan, dozlar: List<Doz>, simdi: LocalDateTime): Plan = degistir(p, dozlar) { doz, d ->
        val kez = d.gonderim + 1
        d.copy(gonderim = kez, sonraki = if (doz.no != SU && kez < ILAC_TEKRAR) simdi.plusMinutes(ERTELE_DK) else null)
    }

    fun ertele(p: Plan, dozlar: List<Doz>, simdi: LocalDateTime): Plan =
        degistir(p, dozlar) { _, d -> if (d.alindi != null) d else d.copy(gonderim = 0, sonraki = simdi.plusMinutes(ERTELE_DK)) }

    fun alindi(p: Plan, dozlar: List<Doz>, simdi: LocalDateTime?): Plan = degistir(p, dozlar) { _, d -> d.copy(sonraki = null, alindi = simdi) }

    private fun degistir(p: Plan, dozlar: List<Doz>, is_: (Doz, Durum) -> Durum): Plan =
        p.copy(durumlar = p.durumlar + dozlar.associateWith { is_(it, p.durumlar[it] ?: Durum(ad(p, it))) })

    fun ad(p: Plan, d: Doz): String = p.durumlar[d]?.ad ?: p.ilaclar.firstOrNull { it.no == d.no }?.ad.orEmpty()

    /** İlaç silinince ya da saati değişince yanıtlanmamış kayıtları düşer, alınanlar geçmişte kalır. */
    fun beklemeyiSil(p: Plan, no: Int): Plan = p.copy(durumlar = p.durumlar.filterNot { (doz, d) -> doz.no == no && d.alindi == null && d.sonraki != null })

    fun eskileriSil(p: Plan, bugun: LocalDate): Plan = p.copy(durumlar = p.durumlar.filterKeys { it.an.toLocalDate() >= bugun.minusDays(SAKLAMA_GUN) })

    /** O gün vakti gelmiş dozlardan (alınan, toplam) */
    fun sayi(p: Plan, gun: LocalDate, su: Boolean, simdi: LocalDateTime): Pair<Int, Int> =
        gunluk(p, gun).filter { (it.no == SU) == su && (it.an <= simdi || p.durumlar[it]?.alindi != null) }.let { l -> l.count { p.durumlar[it]?.alindi != null } to l.size }

    enum class Yanit { ALDI, ERTELE }

    private val ERTELE_SOZU = Regex("\\b(?:ertele|erteledim|sonra|birazdan|snooze|later)\\b")
    private val ALDI_SOZU = Regex("\\b(?:aldim|ictim|tamam|evet|oldu|taken|took it|drank|done|yes|ok)\\b")
    private val DEGIL = Regex("\\b(?:not|didn't|hayir|no|degil)\\b")

    /** Emin olunmayan yanıt null döner ve hiçbir şey işaretlenmez: alınmamış ilaç alındı görünmesin. */
    fun yanit(yazi: String?): Yanit? {
        val y = KopruKurallari.sadelestir(yazi.orEmpty()).replace('’', '\'')
        return when {
            ERTELE_SOZU.containsMatchIn(y) -> Yanit.ERTELE
            DEGIL.containsMatchIn(y) -> null
            ALDI_SOZU.containsMatchIn(y) -> Yanit.ALDI
            else -> null
        }
    }

    // ---- Dozların bildirim düğmesinde taşınması ----

    fun yaz(dozlar: List<Doz>): String = dozlar.joinToString(";") { "${it.no}|${it.an}" }

    fun oku(yazi: String?): List<Doz> = yazi.orEmpty().split(';').mapNotNull { p ->
        runCatching { p.split('|').let { Doz(it[0].toInt(), LocalDateTime.parse(it[1])) } }.getOrNull()
    }
}
