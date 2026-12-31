package nodomain.freeyourgadget.gadgetbridge.kopru

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import androidx.core.content.res.ResourcesCompat
import nodomain.freeyourgadget.gadgetbridge.R
import kotlin.math.abs

/** Tek serilik küçük grafik: yedi günün çubukları ya da bir günün ölçümleri. Dokununca o noktanın değeri üstte yazar. */
class GrafikGorunumu @JvmOverloads constructor(c: Context, a: AttributeSet? = null) : View(c, a) {
    /** [x], 0..1 arası yer; [deger] null ise o yerde ölçüm yok. [yazi], dokununca görünen metin. */
    class Nokta(val x: Float, val deger: Int?, val yazi: String)

    private val dp = resources.displayMetrics.density
    private val sp = resources.displayMetrics.scaledDensity
    private val dolgu = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c.getColor(R.color.kopru_ana) }
    private val cizgi = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c.getColor(R.color.kopru_ana); style = Paint.Style.STROKE; strokeWidth = 2 * dp; strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND }
    private val izgara = Paint().apply { color = c.getColor(R.color.kopru_cizgi); strokeWidth = dp }
    private val yazi = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c.getColor(R.color.kopru_soluk); textSize = 12 * sp; typeface = ResourcesCompat.getFont(c, R.font.roboto_flex) }
    private val secYazi = Paint(yazi).apply { color = c.getColor(R.color.kopru_yazi); textSize = 13 * sp }
    private val yol = Path()

    private var noktalar = emptyList<Nokta>()
    private var altlar = emptyList<Pair<Float, String>>()
    private var enAz = 0; private var enCok = 1
    private var cubuk = false
    private var bosluk = 0f
    private var secili = -1

    fun cubuklar(degerler: List<Nokta>, altlar: List<String>) {
        cubuk = true; noktalar = degerler; enAz = 0
        enCok = yuvarla(degerler.maxOfOrNull { it.deger ?: 0 } ?: 1)
        this.altlar = altlar.mapIndexed { i, s -> (i + 0.5f) / altlar.size to s }
        secili = -1; invalidate()
    }

    /** Aralarında [bosluk]tan (0..1) çok yer olan noktalar çizgiyle birleşmez: ölçülmeyen süre uydurulmaz. */
    fun noktalar(n: List<Nokta>, enAz: Int, enCok: Int, altlar: List<Pair<Float, String>>, bosluk: Float) {
        cubuk = false; noktalar = n; this.enAz = enAz; this.enCok = enCok; this.altlar = altlar; this.bosluk = bosluk
        secili = -1; invalidate()
    }

    private val sol get() = yazi.measureText(enCok.toString()) + 8 * dp
    private val ust get() = 24 * sp
    private val altta get() = height - 20 * sp
    private fun px(x: Float) = sol + x * (width - sol - 6 * dp)
    private fun py(d: Int) = altta - (d - enAz).toFloat() / (enCok - enAz) * (altta - ust)

    override fun onMeasure(en: Int, boy: Int) = setMeasuredDimension(MeasureSpec.getSize(en), resolveSize((168 * dp).toInt(), boy))

    override fun onDraw(t: Canvas) {
        for (d in listOf(enAz, (enAz + enCok) / 2, enCok)) {
            t.drawLine(sol, py(d), width.toFloat(), py(d), izgara)
            yazi.textAlign = Paint.Align.RIGHT
            t.drawText(d.toString(), sol - 6 * dp, py(d) + 4 * sp, yazi)
        }
        for ((x, s) in altlar) {
            yazi.textAlign = if (cubuk) Paint.Align.CENTER else if (x <= 0f) Paint.Align.LEFT else if (x >= 1f) Paint.Align.RIGHT else Paint.Align.CENTER
            t.drawText(s, px(x), height - 4 * sp, yazi)
        }
        if (cubuk) {
            val g = minOf(24 * dp, (width - sol) / maxOf(1, noktalar.size) - 6 * dp)
            noktalar.forEachIndexed { i, n ->
                val d = n.deger?.takeIf { it > 0 } ?: return@forEachIndexed
                dolgu.alpha = if (secili < 0 || secili == i) 255 else 110
                val x = px(n.x); val y = py(d); val r = minOf(4 * dp, (altta - y) / 2)
                yol.reset()
                yol.addRoundRect(x - g / 2, y, x + g / 2, altta, floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f), Path.Direction.CW)
                t.drawPath(yol, dolgu)
            }
        } else {
            val var_ = noktalar.filter { it.deger != null }
            yol.reset()
            var onceki: Nokta? = null
            for (n in var_) {
                if (onceki == null || n.x - onceki.x > bosluk) yol.moveTo(px(n.x), py(n.deger!!)) else yol.lineTo(px(n.x), py(n.deger!!))
                onceki = n
            }
            t.drawPath(yol, cizgi)
            dolgu.alpha = 255
            var_.forEachIndexed { i, n ->
                val yalniz = (i == 0 || n.x - var_[i - 1].x > bosluk) && (i == var_.lastIndex || var_[i + 1].x - n.x > bosluk)
                if (yalniz) t.drawCircle(px(n.x), py(n.deger!!), 3 * dp, dolgu)
            }
        }
        val s = noktalar.getOrNull(secili) ?: return
        if (!cubuk && s.deger != null) {
            t.drawLine(px(s.x), ust, px(s.x), altta, izgara)
            t.drawCircle(px(s.x), py(s.deger), 5 * dp, dolgu)
        }
        val yarim = secYazi.measureText(s.yazi) / 2
        secYazi.textAlign = Paint.Align.CENTER
        t.drawText(s.yazi, px(s.x).coerceIn(yarim, maxOf(yarim, width - yarim)), 13 * sp, secYazi)
    }

    @SuppressLint("ClickableViewAccessibility") // Aynı bilgi açıklama metninde ve kartın yazısında var
    override fun onTouchEvent(o: MotionEvent): Boolean {
        if (o.actionMasked != MotionEvent.ACTION_DOWN && o.actionMasked != MotionEvent.ACTION_MOVE) return true
        val yeni = noktalar.indices.minByOrNull { abs(px(noktalar[it].x) - o.x) } ?: -1
        if (yeni != secili) { secili = yeni; invalidate() }
        return true
    }

    companion object {
        /** Eksenin üst sınırı: 1, 2 ya da 5'in katı, ortası da tam sayı olsun. */
        fun yuvarla(enBuyuk: Int): Int {
            var b = 10
            while (true) {
                for (k in listOf(1, 2, 5)) if (b * k >= enBuyuk) return b * k
                b *= 10
            }
        }
    }
}
