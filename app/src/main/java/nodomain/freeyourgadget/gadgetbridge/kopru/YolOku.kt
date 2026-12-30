package nodomain.freeyourgadget.gadgetbridge.kopru

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import nodomain.freeyourgadget.gadgetbridge.model.NavigationInfoSpec
import java.io.File
import kotlin.math.cos
import kotlin.math.sin

/** Yol ekranı olmayan saatte bildirimle giden büyük dönüş oku. Resimlerde yer ya da yol bilgisi yoktur. */
object YolOku {
    private const val BOY = 300
    private const val RENK = 0xFFE0904F.toInt()

    /** Her yön bir kez çizilir, sonra aynı dosya kullanılır. Yön bilinmiyorsa null. */
    fun dosya(c: Context, eylem: Int): File? {
        if (eylem != UDONUS_SAG && eylem != UDONUS_SOL && aci(eylem) == null) return null
        val f = File(File(c.cacheDir, "yol").apply { mkdirs() }, "ok$eylem.png")
        if (f.length() > 0) return f
        return runCatching { f.outputStream().use { ciz(eylem).compress(Bitmap.CompressFormat.PNG, 100, it) }; f }.getOrNull()
    }

    private const val UDONUS_SOL = NavigationInfoSpec.ACTION_UTURN_LEFT
    private const val UDONUS_SAG = NavigationInfoSpec.ACTION_UTURN_RIGHT

    /** Okun yukarıya göre açısı; sağ artı, sol eksi. */
    private fun aci(eylem: Int): Int? = when (eylem) {
        NavigationInfoSpec.ACTION_CONTINUE, NavigationInfoSpec.ACTION_ROUNDABOUT_STRAIGHT, NavigationInfoSpec.ACTION_MERGE -> 0
        NavigationInfoSpec.ACTION_TURN_RIGHT, NavigationInfoSpec.ACTION_ROUNDABOUT_RIGHT -> 90
        NavigationInfoSpec.ACTION_TURN_LEFT, NavigationInfoSpec.ACTION_ROUNDABOUT_LEFT -> -90
        NavigationInfoSpec.ACTION_TURN_RIGHT_SLIGHTLY, NavigationInfoSpec.ACTION_KEEP_RIGHT -> 45
        NavigationInfoSpec.ACTION_TURN_LEFT_SLIGHTLY, NavigationInfoSpec.ACTION_KEEP_LEFT -> -45
        NavigationInfoSpec.ACTION_TURN_RIGHT_SHARPLY -> 135
        NavigationInfoSpec.ACTION_TURN_LEFT_SHARPLY -> -135
        else -> null
    }

    private fun ciz(eylem: Int): Bitmap {
        val b = Bitmap.createBitmap(BOY, BOY, Bitmap.Config.ARGB_8888)
        val t = Canvas(b).apply { drawColor(Color.BLACK) }
        val kalem = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = RENK; style = Paint.Style.STROKE; strokeWidth = 34f; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
        val yol = Path()
        val a = aci(eylem)
        if (a == null) {
            val y = if (eylem == UDONUS_SAG) 1f else -1f
            yol.moveTo(150f - 60f * y, 260f); yol.lineTo(150f - 60f * y, 120f)
            yol.arcTo(RectF(90f, 60f, 210f, 180f), if (y > 0) 180f else 0f, if (y > 0) 180f else -180f)
            yol.lineTo(150f + 60f * y, 190f)
            t.drawPath(yol, kalem)
            bas(t, 150f + 60f * y, 230f, 180)
            return b
        }
        val r = Math.toRadians(a.toDouble())
        // Kök, okla birlikte ortada dursun diye dönüş yönünün tersine kayar
        val x0 = 150f - (sin(r) * if (a == 135 || a == -135) 95 else 55).toFloat()
        val keskin = a == 135 || a == -135
        val y0 = if (a == 0) 150f else if (keskin) 60f else 140f
        val boy = if (keskin) 1.55f else 1f // ok başı gövdeye değmesin
        yol.moveTo(x0, 262f); yol.lineTo(x0, y0)
        yol.lineTo(x0 + (sin(r) * 85).toFloat() * boy, y0 - (cos(r) * 75).toFloat() * boy)
        t.drawPath(yol, kalem)
        bas(t, x0 + (sin(r) * 125).toFloat() * boy, y0 - (cos(r) * 112).toFloat() * boy, a)
        return b
    }

    /** Ucu (x, y) noktasında olan dolu ok başı */
    private fun bas(t: Canvas, x: Float, y: Float, aci: Int) {
        val p = Path().apply { moveTo(0f, -12f); lineTo(52f, 58f); lineTo(-52f, 58f); close() }
        t.save(); t.translate(x, y); t.rotate(aci.toFloat())
        t.drawPath(p, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = RENK })
        t.restore()
    }
}
