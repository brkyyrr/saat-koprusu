package nodomain.freeyourgadget.gadgetbridge.kopru

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import androidx.core.content.res.ResourcesCompat
import nodomain.freeyourgadget.gadgetbridge.R
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Ana ekrandaki saat: dış halka günün adımı, alttaki kısa yay saatin pili. */
class SaatKadrani @JvmOverloads constructor(c: Context, a: AttributeSet? = null) : View(c, a) {
    private val dp = resources.displayMetrics.density
    private val yaziOlcegi = resources.configuration.fontScale.coerceAtMost(1.2f)
    private val zemin = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c.getColor(R.color.kopru_kadran) }
    private val cizgi = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND; style = Paint.Style.STROKE }
    private val yaziTipi = ResourcesCompat.getFont(c, R.font.roboto_flex)
    private val buyuk = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = yaziTipi; textAlign = Paint.Align.CENTER; color = c.getColor(R.color.kopru_kadran_yazi)
        fontVariationSettings = "'wght' 640, 'wdth' 112"
    }
    private val kucuk = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; color = c.getColor(R.color.kopru_kadran_soluk) }
    private val iz = c.getColor(R.color.kopru_kadran_iz)
    private val adimRengi = c.getColor(R.color.kopru_kadran_adim)
    private val pilRengi = c.getColor(R.color.kopru_kadran_pil)
    private val alan = RectF()

    private var adim = 0
    private var hedef = 1
    private var pil = -1
    private var bagli = false

    fun ayarla(adim: Int, hedef: Int, pil: Int, bagli: Boolean) {
        this.adim = adim; this.hedef = hedef.coerceAtLeast(1); this.pil = pil; this.bagli = bagli
        contentDescription = resources.getString(R.string.kopru_kadran_okuma, adim, hedef) + if (pil in 0..100) " " + resources.getString(R.string.kopru_pil, pil) else ""
        invalidate()
    }

    override fun onMeasure(en: Int, boy: Int) {
        val k = min(MeasureSpec.getSize(en), (260 * dp).toInt())
        setMeasuredDimension(resolveSize(k, en), k)
    }

    override fun onDraw(t: Canvas) {
        val ox = width / 2f; val oy = height / 2f; val r = min(ox, oy) - dp
        t.drawCircle(ox, oy, r, zemin)

        // Dakika çizgileri, saatin çerçevesindeki gibi
        for (i in 0 until 60) {
            val a = Math.toRadians(i * 6.0); val s = sin(a).toFloat(); val k = cos(a).toFloat(); val uzun = i % 5 == 0
            cizgi.strokeWidth = (if (uzun) 2f else 1f) * dp; cizgi.color = iz
            val ic = r - (if (uzun) 12 else 9) * dp; val dis = r - 5 * dp
            t.drawLine(ox + s * ic, oy - k * ic, ox + s * dis, oy - k * dis, cizgi)
        }

        val y = r - 26 * dp
        alan.set(ox - y, oy - y, ox + y, oy + y)
        cizgi.strokeWidth = 11 * dp
        yay(t, ADIM_BAS, ADIM_BOY, 1f, iz)
        if (adim > 0) yay(t, ADIM_BAS, ADIM_BOY, (adim.toFloat() / hedef).coerceIn(0.01f, 1f), adimRengi)
        yay(t, PIL_BAS, -PIL_BOY, 1f, iz)
        if (bagli && pil in 0..100) yay(t, PIL_BAS, -PIL_BOY, (pil / 100f).coerceAtLeast(0.02f), if (pil <= 20) adimRengi else pilRengi)

        val sayi = NumberFormat.getIntegerInstance(Locale.forLanguageTag(resources.getString(R.string.kopru_dil)))
        buyuk.textSize = r * 0.44f
        t.drawText(if (adim > 0) sayi.format(adim) else "–", ox, oy + r * 0.08f, buyuk)
        kucuk.textSize = 13 * dp * yaziOlcegi
        t.drawText(resources.getString(R.string.kopru_kadran_hedef, sayi.format(hedef)), ox, oy + r * 0.28f, kucuk)
        if (bagli && pil in 0..100) t.drawText(resources.getString(R.string.kopru_pil, pil), ox, oy + r * 0.56f, kucuk)
    }

    private fun yay(t: Canvas, bas: Float, boy: Float, oran: Float, renk: Int) {
        cizgi.color = renk
        t.drawArc(alan, bas, boy * oran, false, cizgi)
    }

    private companion object {
        // Açılar saat 3 yönünden, saat yönünde. Adım halkası sol alttan sağ alta, pil yayı kalan boşlukta.
        const val ADIM_BAS = 140f
        const val ADIM_BOY = 260f
        const val PIL_BAS = 124f
        const val PIL_BOY = 68f
    }
}
