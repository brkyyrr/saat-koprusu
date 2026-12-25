package nodomain.freeyourgadget.gadgetbridge.kopru

import kotlin.math.max

/** Haritalar'ın yol tarifi bildirimini çözen ve ne zaman titretileceğine karar veren kurallar. Android'e bağlı değildir. */
object YolKurallari {
    /** mesafe: dönüşe kalan metre. eylem: NavigationInfoSpec.ACTION_*, bilinmiyorsa -1. */
    data class Yol(val mesafe: Int?, val mesafeYazi: String, val talimat: String, val eylem: Int, val varis: String?, val kalan: String?)

    private val BIRIM = mapOf("m" to 1.0, "km" to 1000.0, "ft" to 0.3048, "yd" to 0.9144, "mi" to 1609.344)
    private val MESAFE = Regex("^(\\d+(?:[.,]\\d+)?) ?(km|m|mi|ft|yd)(?![\\p{L}\\d])", RegexOption.IGNORE_CASE)
    private val SAAT = Regex("(?<!\\d)\\d{1,2}:\\d{2}(?!\\d)(?: ?[ap]\\.?m\\b)?", RegexOption.IGNORE_CASE)
    private val BOSLUK = Regex("[\\s\\u00A0\\u202F\\u2009]+")
    private val GORUNMEZ = Regex("[\\u200E\\u200F\\u202A-\\u202E\\u2066-\\u2069]")
    private val YON_SOZU = Regex("\\b(?:sag|saga|sagdan|sol|sola|soldan|don|donun|donus|left|right|turn|u-turn|straight|duz)\\b")

    private fun temiz(yazi: String?): String = yazi.orEmpty().replace(GORUNMEZ, "").replace(BOSLUK, " ").trim()

    fun metre(yazi: String): Int? = MESAFE.find(yazi)?.let { (it.groupValues[1].replace(',', '.').toDouble() * BIRIM.getValue(it.groupValues[2].lowercase())).toInt() }

    /**
     * Başlık genellikle dönüşe kalan mesafe, metin yolun adı, alt metin "13 dk. · 4,6 km · 11:55 varış" biçimindedir.
     * Dile bakılmaz; mesafe ve saat biçiminden tanınır. Ne mesafe ne varış saati varsa yol tarifi sayılmaz, null döner.
     */
    fun coz(baslik: String?, metin: String?, alt: String?, eylem: Int): Yol? {
        val ust = temiz(baslik)
        val orta = temiz(metin)
        val parcalar = temiz(alt).split('·', '•').map(String::trim)
        val varis = parcalar.firstNotNullOfOrNull { SAAT.find(it)?.value }
        val bulunan = MESAFE.find(ust)
        if (bulunan == null && varis == null) return null
        val ustKalan = if (bulunan == null) ust else ust.substring(bulunan.value.length).trim(' ', '·', '•', '-', '–', '—', ':')
        return Yol(
            bulunan?.let { metre(it.value) }, bulunan?.value.orEmpty(), listOf(ustKalan, orta).filter(String::isNotEmpty).joinToString("\n"),
            eylem, varis, parcalar.firstNotNullOfOrNull { MESAFE.find(it)?.value }
        )
    }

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

        fun sifirla() { son = null }

        fun gonderilsin(y: Yol, simdiMs: Long): Boolean {
            val o = son
            son = if (o != null && y.eylem < 0) y.copy(eylem = o.eylem) else y
            val m = y.mesafe
            val yeni = o == null || y.talimat != o.talimat || (y.eylem >= 0 && o.eylem >= 0 && y.eylem != o.eylem) ||
                // Aynı yolun üstünde ikinci dönüş: mesafe azalırken birden büyür
                (m != null && enYakin != Int.MAX_VALUE && m > enYakin + max(100, enYakin))
            if (yeni) {
                ilkMetre = m ?: 0
                ilkAn = simdiMs
                enYakin = m ?: Int.MAX_VALUE
                yakinSoylendi = m != null && m <= VARSAYILAN_YAKIN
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
            // Dönüş az önce söylendiyse ikinci titreşim yalnız rahatsız eder
            return ilkMetre > m * 1.5
        }
    }

    private const val ONCEDEN_SN = 12
    private const val EN_AZ_YAKIN = 30
    private const val EN_COK_YAKIN = 300
    private const val VARSAYILAN_YAKIN = 60
}
