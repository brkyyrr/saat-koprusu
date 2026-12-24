package nodomain.freeyourgadget.gadgetbridge.kopru

import android.content.Context
import android.util.AttributeSet
import com.google.android.material.imageview.ShapeableImageView

/** Yüksekliği genişliğine eşit resim */
class KareResim @JvmOverloads constructor(c: Context, a: AttributeSet? = null) : ShapeableImageView(c, a) {
    override fun onMeasure(en: Int, boy: Int) = super.onMeasure(en, MeasureSpec.makeMeasureSpec(MeasureSpec.getSize(en), MeasureSpec.EXACTLY))
}
