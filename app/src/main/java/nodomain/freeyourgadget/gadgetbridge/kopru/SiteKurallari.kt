package nodomain.freeyourgadget.gadgetbridge.kopru

/**
 * Tarayıcıyla kurulan bir uygulamanın (örneğin Defter) hatırlatmaları için kurallar. Android'e bağlı değildir.
 * Tarayıcı her sitenin bildirimini aynı paketle gösterir; hangi siteden geldiği, içeriğe bakmadan bildirimin etiketinden anlaşılır.
 */
object SiteKurallari {
    private val TARAYICILAR = setOf("com.android.chrome", "com.chrome.beta", "com.microsoft.emmx", "com.brave.browser")
    private const val KURULU_SITE = "org.chromium.webapk."
    private val ADRES = Regex("[a-z0-9-]+(\\.[a-z0-9-]+)+|localhost")
    private val NOKTA_BOSLUK = Regex("\\s*\\.\\s+")
    private val BITTI = listOf("tamam", "bitti", "bitir", "yapildi", "oldu", "done", "complete", "finish")
    private val ERTELE = listOf("ertele", "sonra", "snooze", "later")

    fun paket(paket: String?): Boolean = paket != null && (paket in TARAYICILAR || paket.startsWith(KURULU_SITE))

    /** "https://Defter.ornek.com/gun" -> "defter.ornek.com"; adres değilse null. Klavyenin noktadan sonra eklediği boşluk sayılmaz. */
    fun adres(yazi: String?): String? =
        yazi?.trim()?.replace(NOKTA_BOSLUK, ".")?.lowercase(java.util.Locale.ROOT)?.substringAfter("://")?.substringBefore('/')?.substringBefore(':')?.takeIf(ADRES::matches)

    /** Chrome'un etiketi "p#https://site[:kapı][/]#..." biçimindedir. Adresin tamamı tutmalı, benzeri geçmez. */
    fun siteden(etiket: String?, adres: String?): Boolean {
        if (etiket == null || adres == null || !etiket.startsWith("p#")) return false
        val kaynak = etiket.substring(2).substringBefore('#')
        if (!kaynak.startsWith("https://") && !kaynak.startsWith("http://localhost")) return false
        return kaynak.substringAfter("://").substringBefore('/').substringBefore(':') == adres
    }

    /** Saatten yazılan cevaba uyan düğmenin sırası; hiçbiri uymazsa -1, yani hiçbir düğmeye basılmaz. */
    fun dugme(dugmeler: List<String>, cevap: String?): Int {
        val c = KopruKurallari.sadelestir(cevap.orEmpty()).trim()
        if (c.length < 2) return -1
        val sade = dugmeler.map(KopruKurallari::sadelestir)
        sade.indexOfFirst { it.trim(' ', '✓', '⏰', '✔') == c }.let { if (it >= 0) return it }
        // Erteleme önce: "sonra yapıldı say" gibi karışık bir cevap görevi yanlışlıkla bitirmesin
        for (grup in listOf(ERTELE, BITTI)) if (grup.any(c::contains)) return sade.indexOfFirst { d -> grup.any(d::contains) }
        return -1
    }
}
