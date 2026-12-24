package nodomain.freeyourgadget.gadgetbridge.kopru

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import androidx.core.content.res.ResourcesCompat
import nodomain.freeyourgadget.gadgetbridge.R
import kotlin.math.min

/** Saat kadranı biçiminde halka: ortada büyük değer, üstünde ve altında kısa yazı. Antrenman ve bilek müziği kullanır. */
class HalkaGorunumu @JvmOverloads constructor(c: Context, a: AttributeSet? = null) : View(c, a) {
    private val dp = resources.displayMetrics.density
    private val yaziTipi = ResourcesCompat.getFont(c, R.font.roboto_flex)
    private val zemin = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c.getColor(R.color.kopru_kadran) }
    private val cizgi = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND; style = Paint.Style.STROKE }
    private val buyuk = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = yaziTipi; textAlign = Paint.Align.CENTER; color = c.getColor(R.color.kopru_kadran_yazi); fontVariationSettings = "'wght' 640, 'wdth' 112"
    }
    private val kucuk = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = yaziTipi; textAlign = Paint.Align.CENTER }
    private val alan = RectF()
    private var ust = ""; private var orta = ""; private var alt = ""
    private var oran = 0f; private var renk = 0; private var vurgu = 0f

    /** vurgu: 0..1, kalp atışında halkanın büyümesi */
    fun ayarla(ust: String, orta: String, alt: String, oran: Float, renk: Int, vurgu: Float = 0f) {
        if (this.ust == ust && this.orta == orta && this.alt == alt && this.oran == oran && this.renk == renk && this.vurgu == vurgu) return
        this.ust = ust; this.orta = orta; this.alt = alt; this.oran = oran.coerceIn(0f, 1f); this.renk = renk; this.vurgu = vurgu
        "$ust, $orta, $alt".let { if (contentDescription != it) contentDescription = it }
        invalidate()
    }

    override fun onMeasure(en: Int, boy: Int) {
        val k = min(MeasureSpec.getSize(en), (290 * dp).toInt())
        setMeasuredDimension(resolveSize(k, en), k)
    }

    private fun yaz(t: Canvas, p: Paint, yazi: String, y: Float, boyut: Float, enCok: Float) {
        p.textSize = boyut
        val g = p.measureText(yazi)
        if (g > enCok) p.textSize = boyut * enCok / g
        t.drawText(yazi, width / 2f, y, p)
    }

    override fun onDraw(t: Canvas) {
        val ox = width / 2f; val oy = height / 2f; val r = min(ox, oy) - dp
        t.drawCircle(ox, oy, r, zemin)
        val kal = (12 + 7 * vurgu) * dp
        val h = r - 16 * dp
        alan.set(ox - h, oy - h, ox + h, oy + h)
        cizgi.strokeWidth = 12 * dp; cizgi.color = context.getColor(R.color.kopru_kadran_iz)
        t.drawCircle(ox, oy, h, cizgi)
        if (oran > 0f && renk != 0) { cizgi.strokeWidth = kal; cizgi.color = context.getColor(renk); t.drawArc(alan, -90f, 360f * oran, false, cizgi) }
        kucuk.color = if (renk != 0) context.getColor(renk) else context.getColor(R.color.kopru_kadran_yazi)
        yaz(t, kucuk, ust, oy - r * 0.36f, r * 0.17f, r * 1.2f)
        yaz(t, buyuk, orta, oy + r * 0.17f, r * 0.52f, r * 1.4f)
        kucuk.color = context.getColor(R.color.kopru_kadran_soluk)
        yaz(t, kucuk, alt, oy + r * 0.46f, r * 0.13f, r * 1.15f)
    }
}
