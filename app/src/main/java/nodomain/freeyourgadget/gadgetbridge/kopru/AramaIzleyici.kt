package nodomain.freeyourgadget.gadgetbridge.kopru

/**
 * Telefon uygulamasının bildirimlerinden arama durumunu çıkarır. Telefon, rehber ve arama kaydı izni gerekmez.
 * Aynı bildirim saniyede bir yenilenebildiği için yalnız durum değişince olay üretir.
 */
class AramaIzleyici {
    enum class Hal { CALIYOR, KONUSULUYOR, DIGER }
    enum class Olay { GELEN, BASLADI, BITTI }

    companion object {
        private val CEVAP = Regex("\\b(?:cevapla\\w*|yanitla\\w*|kabul\\w*|answer|accept)\\b")
        private val KAPAT = Regex("\\b(?:reddet\\w*|kapat\\w*|bitir\\w*|sonlandir\\w*|decline|reject|dismiss|hang up|end call|end)\\b")

        fun cevapDugmesi(baslik: CharSequence?): Boolean = baslik != null && CEVAP.containsMatchIn(KopruKurallari.sadelestir(baslik.toString()))
        fun kapatDugmesi(baslik: CharSequence?): Boolean = baslik != null && KAPAT.containsMatchIn(KopruKurallari.sadelestir(baslik.toString()))

        /**
         * @param cagriTuru Notification.EXTRA_CALL_TYPE değeri: 1 gelen, 2 süren, 3 süzülen; yoksa 0
         * @param aramaMi bildirimin kategorisi "call" mı
         */
        fun halBul(cagriTuru: Int, aramaMi: Boolean, dugmeler: List<CharSequence?>): Hal = when {
            cagriTuru == 1 || cagriTuru == 3 -> Hal.CALIYOR
            cagriTuru == 2 -> Hal.KONUSULUYOR
            !aramaMi -> Hal.DIGER
            dugmeler.any(::cevapDugmesi) -> Hal.CALIYOR
            dugmeler.any(::kapatDugmesi) -> Hal.KONUSULUYOR
            else -> Hal.DIGER
        }
    }

    private var anahtar: String? = null
    private var hal: Hal? = null

    @Synchronized
    fun bildirim(yeniAnahtar: String, yeniHal: Hal): Olay? = when (yeniHal) {
        Hal.CALIYOR ->
            // Konuşurken gelen ikinci arama da gösterilir; aynı aramanın yenilenen bildirimi gösterilmez.
            if (anahtar == yeniAnahtar && hal == Hal.CALIYOR) null
            else {
                anahtar = yeniAnahtar
                hal = Hal.CALIYOR
                Olay.GELEN
            }

        Hal.KONUSULUYOR ->
            // Çalmadan başlayan arama giden aramadır, saate gönderilmez.
            if (hal == Hal.CALIYOR) {
                anahtar = yeniAnahtar
                hal = Hal.KONUSULUYOR
                Olay.BASLADI
            } else null

        Hal.DIGER -> null
    }

    @Synchronized
    fun kalkti(kalkanAnahtar: String): Olay? {
        if (anahtar != kalkanAnahtar) return null
        anahtar = null
        hal = null
        return Olay.BITTI
    }

    @Synchronized
    fun sifirla() {
        anahtar = null
        hal = null
    }
}
