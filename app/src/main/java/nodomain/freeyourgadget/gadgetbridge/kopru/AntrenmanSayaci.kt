package nodomain.freeyourgadget.gadgetbridge.kopru

/** Set ve dinlenme sayacı. Zamanı dışarıdan alır, bu yüzden Android'siz sınanır. Süreler milisaniyedir. */
class AntrenmanSayaci(val plan: Plan) {
    /** calisma 0 ise set kendi hızında yapılır, tuşa basınca biter. */
    data class Plan(val set: Int, val calisma: Int, val dinlenme: Int)
    enum class Asama { HAZIR, HAZIRLAN, CALIS, DINLEN, BITTI }

    var asama = Asama.HAZIR; private set
    var set = 1; private set
    var duraklatildi = false; private set
    private var bitis = 0L
    private var kalanDurunca = 0L

    val surer: Boolean get() = asama != Asama.HAZIR && asama != Asama.BITTI
    val kendiHizinda: Boolean get() = asama == Asama.CALIS && plan.calisma == 0

    fun kalan(simdi: Long): Long = when {
        !surer || kendiHizinda -> 0
        duraklatildi -> kalanDurunca
        else -> (bitis - simdi).coerceAtLeast(0)
    }

    fun basla(simdi: Long) { set = 1; duraklatildi = false; gec(Asama.HAZIRLAN, simdi) }

    /** Süresi dolan aşamaları geçer. Telefon uyuyup geç uyansa da aşamalar kaymaz. Aşama değiştiyse true. */
    fun ilerle(simdi: Long): Boolean {
        var degisti = false
        while (surer && !duraklatildi && !kendiHizinda && simdi >= bitis) { sonraki(bitis); degisti = true }
        return degisti
    }

    fun sonraki(simdi: Long) {
        duraklatildi = false
        when (asama) {
            Asama.HAZIR, Asama.BITTI -> basla(simdi)
            Asama.HAZIRLAN -> gec(Asama.CALIS, simdi)
            Asama.CALIS -> if (set >= plan.set) asama = Asama.BITTI else if (plan.dinlenme > 0) gec(Asama.DINLEN, simdi) else { set++; gec(Asama.CALIS, simdi) }
            Asama.DINLEN -> { set++; gec(Asama.CALIS, simdi) }
        }
    }

    /** Bulunduğu seti baştan alır; set yeni başladıysa bir öncekine döner. */
    fun onceki(simdi: Long) {
        if (!surer) return
        val yeni = asama != Asama.CALIS || (!kendiHizinda && plan.calisma * 1000L - kalan(simdi) < 3000)
        if (yeni && asama == Asama.CALIS && set > 1) set--
        duraklatildi = false
        gec(if (asama == Asama.HAZIRLAN) Asama.HAZIRLAN else Asama.CALIS, simdi)
    }

    fun duraklat(simdi: Long) {
        if (!surer || kendiHizinda) return
        // Süre tam dolarken basıldıysa önce sıradaki aşamaya geçer, "0:00"da takılmaz
        ilerle(simdi)
        if (!surer || kendiHizinda) return
        if (duraklatildi) bitis = simdi + kalanDurunca else kalanDurunca = (bitis - simdi).coerceAtLeast(0)
        duraklatildi = !duraklatildi
    }

    fun bitir() { asama = Asama.HAZIR; duraklatildi = false }

    private fun gec(yeni: Asama, simdi: Long) {
        asama = yeni
        bitis = simdi + 1000L * when (yeni) { Asama.HAZIRLAN -> HAZIRLIK; Asama.CALIS -> plan.calisma; Asama.DINLEN -> plan.dinlenme; else -> 0 }
    }

    companion object { const val HAZIRLIK = 10 }
}
