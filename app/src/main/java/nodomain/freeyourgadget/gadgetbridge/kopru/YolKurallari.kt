package nodomain.freeyourgadget.gadgetbridge.kopru

import kotlin.math.max

/** Haritalar'ın yol tarifi bildirimini çözen ve ne zaman titretileceğine karar veren kurallar. Android'e bağlı değildir. */
object YolKurallari {
    /** mesafe: dönüşe kalan metre. eylem: NavigationInfoSpec.ACTION_*, bilinmiyorsa -1. */
    data class Yol(val mesafe: Int?, val mesafeYazi: String, val talimat: String, val eylem: Int, val varis: String?, val kalan: String?)

    private val BIRIM = mapOf("m" to 1.0, "km" to 1000.0, "ft" to 0.3048, "yd" to 0.9144, "mi" to 1609.344)
    private val MESAFE = Regex("^(\\d+(?:[.,]\\d+)?) ?(km|m|mi|ft|yd)(?![\\p{L}\\d])", RegexOption.IGNORE_CASE)
    /** Cümlenin içindeki mesafe: "250 m sonra sağa dönün", "In 500 ft turn left" */
    private val ICTE = Regex("(?:\\bin )?(?<![\\p{L}\\d.,])(\\d+(?:[.,]\\d+)?) ?(km|m|mi|ft|yd)(?![\\p{L}\\d])(?: sonra)?,?", RegexOption.IGNORE_CASE)
    private val SAAT = Regex("(?<!\\d)\\d{1,2}:\\d{2}(?!\\d)(?: ?[ap]\\.?m\\b)?", RegexOption.IGNORE_CASE)
    private val BOSLUK = Regex("[\\s\\u00A0\\u202F\\u2009]+")
    private val GORUNMEZ = Regex("[\\u200E\\u200F\\u202A-\\u202E\\u2066-\\u2069]")
    private val YON_SOZU = Regex("\\b(?:sag|saga|sagdan|sol|sola|soldan|don|donun|donus|left|right|turn|u-turn|straight|duz)\\b")

    private fun temiz(yazi: String?): String = yazi.orEmpty().replace(GORUNMEZ, "").replace(BOSLUK, " ").trim()

    fun metre(yazi: String): Int? = MESAFE.find(yazi)?.let { (it.groupValues[1].replace(',', '.').toDouble() * BIRIM.getValue(it.groupValues[2].lowercase())).toInt() }

    /**
     * Başlık genellikle dönüşe kalan mesafe, metin yolun adı, alt metin "13 dk. · 4,6 km · 11:55 varış" biçimindedir.
     * Android 16'da başlık bütün cümledir, metin boştur; mesafe [kisa] alanında, kalan yol ilerleme çubuğunda ([kalanMetre]) gelir.
     * Dile bakılmaz; mesafe ve saat biçiminden tanınır. Ne mesafe ne varış saati varsa yol tarifi sayılmaz, null döner.
     */
    fun coz(baslik: String?, metin: String?, alt: String?, eylem: Int, kisa: String? = null, kalanMetre: Int? = null): Yol? {
        val ust = temiz(baslik)
        val orta = temiz(metin)
        val parcalar = temiz(alt).split('·', '•').map(String::trim)
        val varis = parcalar.firstNotNullOfOrNull { SAAT.find(it)?.value }
        val bulunan = MESAFE.find(ust)
        if (bulunan == null && varis == null) return null
        if (bulunan == null) {
            // Mesafe cümleden çıkarılır; yoksa her metrede yeni bir dönüş sanılır
            val icte = ICTE.find(ust)
            val m = icte?.let { MESAFE.find("${it.groupValues[1]} ${it.groupValues[2]}") } ?: MESAFE.find(temiz(kisa))
            val cumle = (if (icte == null) ust else ust.removeRange(icte.range)).replace(BOSLUK, " ").trim(' ', ',', '·', '-')
            return Yol(m?.let { metre(it.value) }, m?.value.orEmpty(), listOf(cumle, orta).filter(String::isNotEmpty).joinToString("\n"), eylem, varis,
                parcalar.firstNotNullOfOrNull { MESAFE.find(it)?.value } ?: kalanMetre?.takeIf { it > 0 }?.let(::uzunluk))
        }
        val ustKalan = ust.substring(bulunan.value.length).trim(' ', '·', '•', '-', '–', '—', ':', ',').removePrefix("sonra ")
        return Yol(
            metre(bulunan.value), bulunan.value, listOf(ustKalan, orta).filter(String::isNotEmpty).joinToString("\n"),
            eylem, varis, parcalar.firstNotNullOfOrNull { MESAFE.find(it)?.value } ?: kalanMetre?.takeIf { it > 0 }?.let(::uzunluk)
        )
    }

    private fun uzunluk(m: Int): String = if (m < 1000) "$m m" else String.format(java.util.Locale.getDefault(), "%.1f km", m / 1000.0)

    private val YONLER = listOf(
        Regex("\\bu[ -]?(?:turn|donusu)\\b") to 10, // ACTION_UTURN_LEFT
        Regex("\\b(?:slight left|bear left|hafif sola?)\\b") to 3, Regex("\\b(?:slight right|bear right|hafif saga?)\\b") to 6,
        Regex("\\b(?:sharp left|keskin sola?)\\b") to 4, Regex("\\b(?:sharp right|keskin saga?)\\b") to 7,
        Regex("\\b(?:keep left|soldan devam|solda kal\\w*)\\b") to 8, Regex("\\b(?:keep right|sagdan devam|sagda kal\\w*)\\b") to 9,
        Regex("\\b(?:turn left|sola don\\w*)\\b") to 2, Regex("\\b(?:turn right|saga don\\w*)\\b") to 5,
        Regex("\\b(?:go straight|continue straight|duz (?:git|devam)\\w*)\\b") to 1,
        Regex("\\b(?:yonunde ilerle\\w*|head (?:north|south|east|west|toward)\\w*)\\b") to 1,
    )

    /** Simge tanınmazsa yön yazıdan bulunur. Yalnız açık yön cümlesine bakılır: "Sol Sokak" bir dönüş değildir. */
    fun yazidanEylem(talimat: String): Int = KopruKurallari.sadelestir(talimat).let { y -> YONLER.firstOrNull { it.first.containsMatchIn(y) }?.second ?: -1 }

    /** Saate gidecek başlık ve metin. [yon] simgeden bulunan yöndür; yazıda zaten yön varsa yinelenmez. */
    fun yazi(y: Yol, yon: String, varis: String): Pair<String, String> {
        val gerek = yon.takeIf { it.isNotEmpty() && !YON_SOZU.containsMatchIn(KopruKurallari.sadelestir(y.talimat)) }
        val satirlar = y.talimat.lines().filter(String::isNotEmpty).toMutableList()
        val baslik = listOfNotNull(y.mesafeYazi.takeIf(String::isNotEmpty), gerek).joinToString(" · ").ifEmpty { satirlar.removeFirstOrNull().orEmpty() }
        listOfNotNull(y.varis?.let { "$varis $it" }, y.kalan).joinToString(" · ").takeIf(String::isNotEmpty)?.let(satirlar::add)
        return baslik to satirlar.joinToString("\n")
    }

    /** Haritalar bildirimi her saniye yeniler. Saat her dönüşte iki kez titrer: dönüş belli olunca ve dönüşe az kalınca. */
    class Takip {
        private var son: Yol? = null
        private var ilkMetre = 0
        private var ilkAn = 0L
        private var enYakin = Int.MAX_VALUE
        private var yakinSoylendi = false

        /** Son titreşim dönüşe yaklaşıldığı için miydi? */
        var yakin = false
            private set
        /** Simgesi okunamayan bildirimlerde bir önceki yön korunur. */
        val eylem get() = son?.eylem ?: -1

        fun sifirla() { son = null }

        fun gonderilsin(y: Yol, simdiMs: Long): Boolean {
            val o = son
            son = if (o != null && y.eylem < 0 && y.talimat == o.talimat) y.copy(eylem = o.eylem) else y
            val m = y.mesafe
            val yeni = o == null || y.talimat != o.talimat || (y.eylem >= 0 && o.eylem >= 0 && y.eylem != o.eylem) ||
                // Aynı yolun üstünde ikinci dönüş: mesafe azalırken birden büyür
                (m != null && enYakin != Int.MAX_VALUE && m > enYakin + max(100, enYakin))
            if (yeni) {
                ilkMetre = m ?: 0
                ilkAn = simdiMs
                enYakin = m ?: Int.MAX_VALUE
                yakinSoylendi = m != null && m <= VARSAYILAN_YAKIN
                yakin = yakinSoylendi
                return true
            }
            if (m == null) return false
            if (enYakin == Int.MAX_VALUE) { ilkMetre = m; ilkAn = simdiMs }
            enYakin = minOf(enYakin, m)
            val sn = (simdiMs - ilkAn) / 1000.0
            val hiz = if (sn >= 5) (ilkMetre - m) / sn else 0.0
            val esik = if (hiz > 0.3) (hiz * ONCEDEN_SN).toInt().coerceIn(EN_AZ_YAKIN, EN_COK_YAKIN) else VARSAYILAN_YAKIN
            if (yakinSoylendi || m > esik) return false
            yakinSoylendi = true
            yakin = true
            // Dönüş az önce söylendiyse ikinci titreşim yalnız rahatsız eder
            return ilkMetre > m * 1.5
        }
    }

    private const val ONCEDEN_SN = 12
    private const val EN_AZ_YAKIN = 30
    private const val EN_COK_YAKIN = 300
    private const val VARSAYILAN_YAKIN = 60
}
