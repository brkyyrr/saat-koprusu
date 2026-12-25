package nodomain.freeyourgadget.gadgetbridge.kopru

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Günlük enerji puanı: geceyi ne kadar dinlenerek geçirdin, günün ne kadarını harcadın. 0-100 arası kaba bir tahmindir,
 * tıbbi bir ölçüm ya da başka bir markanın puanı değildir. Android'e bağlı değildir.
 */
object Enerji {
    /** Nabız değerleri bilinmiyorsa 0. [olaganNabiz], önceki gecelerin ortancasıdır. */
    data class Girdi(
        val uykuDk: Int, val derinRemDk: Int, val geceNabzi: Int = 0, val olaganNabiz: Int = 0,
        val uyanikDk: Int = 0, val yogunDk: Int = 0, val adim: Int = 0
    )

    data class Sonuc(val puan: Int, val baslangic: Int, val girdi: Girdi)

    const val EN_AZ_UYKU_DK = 60
    private const val HEDEF_UYKU_DK = 480.0
    private const val HEDEF_DERIN_REM = 0.40
    private const val EN_AZ = 5.0
    private const val EN_AZ_GECE = 3
    private const val EN_AZ_OLCUM = 10

    /** Gece uykusu ölçülmediyse null: eksik veriden puan uydurulmaz. */
    fun hesapla(g: Girdi): Sonuc? {
        if (g.uykuDk < EN_AZ_UYKU_DK) return null
        val sure = min(1.0, g.uykuDk / HEDEF_UYKU_DK)
        // Saat evreleri vermediyse nitelik, süreyle aynı sayılır
        val nitelik = if (g.derinRemDk > 0) min(1.0, g.derinRemDk / (g.uykuDk * HEDEF_DERIN_REM)) else sure
        val nabizKaybi = if (g.geceNabzi > 0 && g.olaganNabiz > 0) ((g.geceNabzi - g.olaganNabiz) * 2.5).coerceIn(0.0, 20.0) else 0.0
        val baslangic = (80 * sure + 20 * nitelik - nabizKaybi).coerceIn(EN_AZ, 100.0)
        val harcanan = max(0, g.uyanikDk) / 60.0 * 3 + g.yogunDk * 0.25 + g.adim / 1000.0 * 0.8
        return Sonuc((baslangic - harcanan).coerceIn(EN_AZ, 100.0).roundToInt(), baslangic.roundToInt(), g)
    }

    /** Gecenin dinlenme nabzı: en düşük onda birin sınırı. Tek bir hatalı ölçüm sonucu bozmaz. */
    fun geceNabzi(uykudakiler: List<Int>): Int = if (uykudakiler.size < EN_AZ_OLCUM) 0 else uykudakiler.sorted()[uykudakiler.size / 10]

    /** Önceki gecelerin ortancası; en az üç gece gerekir. */
    fun olagan(geceler: List<Int>): Int = geceler.filter { it > 0 }.sorted().let { if (it.size < EN_AZ_GECE) 0 else it[it.size / 2] }

    /** Yoğun sayılan nabız: dinlenme ile en yüksek nabzın ortası. */
    fun yogunSiniri(dinlenme: Int, yas: Int): Int = (if (dinlenme > 0) dinlenme else 60).let { it + (220 - yas.coerceIn(10, 90) - it) / 2 }
}
