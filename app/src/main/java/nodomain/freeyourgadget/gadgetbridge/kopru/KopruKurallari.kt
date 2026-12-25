package nodomain.freeyourgadget.gadgetbridge.kopru

import java.text.Normalizer
import java.util.Locale

/**
 * Saate neyin gidebileceğine karar veren kurallar. Android'e bağlı değildir, tek başına sınanır.
 * İzinli paket listesi bilerek koda gömülüdür: listede olmayan bir uygulama hiçbir ayarla açılamaz.
 * Tek istisna, kullanıcının adresini yazdığı bir sitenin hatırlatmalarıdır: bkz. [SiteKurallari].
 */
object KopruKurallari {
    enum class Kaynak { WHATSAPP, SMS, ARAMA, YOL }

    private val PAKETLER: Map<String, Kaynak> = mapOf(
        "com.whatsapp" to Kaynak.WHATSAPP,
        "com.whatsapp.w4b" to Kaynak.WHATSAPP,
        "com.google.android.apps.messaging" to Kaynak.SMS,
        "com.android.mms" to Kaynak.SMS,
        "com.android.messaging" to Kaynak.SMS,
        "com.samsung.android.messaging" to Kaynak.SMS,
        "com.google.android.dialer" to Kaynak.ARAMA,
        "com.android.dialer" to Kaynak.ARAMA,
        "com.android.incallui" to Kaynak.ARAMA,
        "com.xiaomi.incallui" to Kaynak.ARAMA,
        "com.samsung.android.incallui" to Kaynak.ARAMA,
        // Yalnız süren yol tarifi; baştan kapalıdır, kullanıcı açar
        "com.google.android.apps.maps" to Kaynak.YOL,
    )

    /** Paket izinli değilse null. */
    @JvmStatic
    fun kaynak(paket: String?): Kaynak? = PAKETLER[paket]

    private val DIAKRITIK = Regex("\\p{Mn}+")

    /** Küçük harf, Türkçe harfler sade karşılığına: "ŞİFRE" ve "şifre" aynı olur. */
    fun sadelestir(metin: String): String =
        Normalizer.normalize(metin.replace('ı', 'i').replace('İ', 'i'), Normalizer.Form.NFD)
            .replace(DIAKRITIK, "")
            .lowercase(Locale.ROOT)

    // 4-8 haneli, tek parça ya da "123 456" / "123-456" biçiminde sayı. Tutar, tarih, saat ve uzun numaralar sayılmaz.
    private val KOD_SAYISI = Regex("(?<!\\d[.,:/-])(?<![\\d*+])(?:\\d{4,8}|\\d{3}[ -]\\d{3})(?![\\d:/*]|[.,-]\\d| ?(?:tl|try|usd|eur)\\b)")

    // Harfle karışık kodlar: G-123456 gibi
    private val HARFLI_KOD = Regex("\\b[a-z]{1,3}-\\d{4,8}\\b")

    private val KOD_SOZU = Regex(
        "\\b(?:sifre\\w*|parola\\w*|kod|kodu\\w*|kodun\\w*|kodla|kodlar\\w*|dogrulama\\w*|onay\\w*|otp|pin|" +
            "code|codes|passcode|password|verification|verify|3d secure|tek kullanimlik)\\b"
    )

    /** Mesajda doğrulama kodu ya da tek kullanımlık şifre var gibi mi? Emin olunamayan durumda gizleme yönünde davranır. */
    fun kodIceriyor(metin: String?): Boolean {
        if (metin.isNullOrBlank()) return false
        val sade = sadelestir(metin)
        return (KOD_SAYISI.containsMatchIn(sade) || HARFLI_KOD.containsMatchIn(sade)) && KOD_SOZU.containsMatchIn(sade)
    }

    /** Kullanıcının yazdığı liste: virgül ya da satır sonuyla ayrılır. */
    fun gondericiListesi(yazi: String?): List<String> =
        yazi.orEmpty().split(',', '\n', ';').map { sadelestir(it.trim()) }.filter { it.isNotEmpty() }

    /** Gönderici adı, engellenen adlardan birini içeriyor mu? */
    fun gondericiEngelli(gonderici: String?, engelliler: List<String>): Boolean {
        if (gonderici.isNullOrBlank() || engelliler.isEmpty()) return false
        val sade = sadelestir(gonderici)
        return engelliler.any { sade.contains(it) }
    }
}
