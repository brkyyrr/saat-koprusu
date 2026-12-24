package nodomain.freeyourgadget.gadgetbridge.kopru

import java.util.Random
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh

/** Nabızdan müzik üretir: vuruş kalp atışıdır, telefonun eğimi notanın yüksekliğini, hareketi sıklığını belirler. Kayıtlı ses kullanmaz. */
class SesUretici(private val hiz: Int = 44100, tohum: Long = System.nanoTime()) {
    enum class Sahne(val kok: Double, val dizi: IntArray) {
        AKSAM(110.0, intArrayOf(0, 3, 5, 7, 10)),
        SABAH(130.81, intArrayOf(0, 2, 4, 7, 9)),
        DENIZ(98.0, intArrayOf(0, 2, 5, 7, 9)),
    }

    @Volatile var vurus = 72
        set(v) { field = v.coerceIn(EN_AZ, EN_COK) }
    @Volatile var sahne = Sahne.AKSAM
    /** 0 pes, 1 tiz */
    @Volatile var yukseklik = 0.5f
        set(v) { field = v.coerceIn(0f, 1f) }
    /** 0 durgun, 1 hareketli */
    @Volatile var hareket = 0.2f
        set(v) { field = v.coerceIn(0f, 1f) }
    /** Çalınan kalp atışı sayısı; ekrandaki kalp bununla atar */
    @Volatile var atis = 0L; private set

    private class Nota(val frekans: Double, val guc: Float, val sonum: Double) { var t = 0.0 }

    private val rasgele = Random(tohum)
    private val notalar = ArrayList<Nota>()
    private val yanki = FloatArray((hiz * 0.36).toInt())
    private var yankiYeri = 0
    private var bolum = 0
    private var kalan = 0
    private var davul = 9.0
    private var zaman = 0.0
    private var derece = 5
    private val zemin = DoubleArray(3)
    private val evre = DoubleArray(3)

    fun uret(t: FloatArray) {
        for (i in t.indices) {
            if (kalan-- <= 0) { kalan = hiz * 60 / vurus / 2; sekizlik() }
            var x = 0f
            // Kalp atışı: hızla alçalan yumuşak bir vuruş
            if (davul < 0.35) x += (0.5 * exp(-davul * 14) * sin(2 * PI * (48 * davul + 3.2 * (1 - exp(-davul * 28))))).toFloat()
            davul += 1.0 / hiz
            var k = notalar.size
            while (--k >= 0) {
                val n = notalar[k]
                val z = exp(-n.t * n.sonum)
                if (z < 0.001) { notalar.removeAt(k); continue }
                val a = 2 * PI * n.frekans * n.t
                x += (n.guc * z * (sin(a) + 0.35 * exp(-n.t * 9) * sin(a * 4)) * (n.t * 400).coerceAtMost(1.0)).toFloat()
                n.t += 1.0 / hiz
            }
            // Zemin: sahne değişince yeni sese yavaşça kayar
            zaman += 1.0 / hiz
            val s = sahne
            for (j in 0..2) {
                val hedef = s.kok * 2.0.pow(ZEMIN[j] / 12.0)
                zemin[j] = if (zemin[j] == 0.0) hedef else zemin[j] + (hedef - zemin[j]) * 0.00004
                evre[j] = (evre[j] + zemin[j] / hiz) % 1.0
                x += (0.05 * (0.7 + 0.3 * sin(zaman * (0.31 + 0.13 * j))) * sin(2 * PI * evre[j])).toFloat()
            }
            val g = yanki[yankiYeri]
            yanki[yankiYeri] = x * 0.45f + g * 0.38f
            yankiYeri = (yankiYeri + 1) % yanki.size
            t[i] = tanh((x + g * 0.5f) * 0.9f) * 0.85f
        }
    }

    private fun sekizlik() {
        val s = sahne
        if (bolum % 2 == 0) { davul = 0.0; atis++ }
        val sans = (if (bolum % 2 == 0) 0.45 else 0.2) + hareket * 0.55
        if (rasgele.nextDouble() < sans) {
            // Ezgi, telefonun eğiminin gösterdiği notaya adım adım yürür
            val hedef = (yukseklik * 12).toInt()
            derece = (derece + (hedef - derece).coerceIn(-3, 3) + rasgele.nextInt(3) - 1).coerceIn(0, 13)
            val yarim = s.dizi[derece % s.dizi.size] + 12 * (derece / s.dizi.size)
            if (notalar.size < 14) notalar.add(Nota(s.kok * 2 * 2.0.pow(yarim / 12.0), 0.16f + 0.1f * hareket, 3.2))
        }
        bolum = (bolum + 1) % 16
    }

    companion object {
        const val EN_AZ = 45
        const val EN_COK = 190
        private val ZEMIN = doubleArrayOf(0.0, 7.0, 12.0)
    }
}
