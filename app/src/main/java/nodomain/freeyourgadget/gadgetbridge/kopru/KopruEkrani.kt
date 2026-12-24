package nodomain.freeyourgadget.gadgetbridge.kopru

import android.view.View
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import nodomain.freeyourgadget.gadgetbridge.R

/** Saatle kullanılan küçük uygulamaların ortak yanı: kenar boşlukları ve "saatten nasıl kullanılır" satırı. */
abstract class KopruEkrani : AppCompatActivity() {
    protected fun yerles(kok: View) {
        enableEdgeToEdge()
        setContentView(kok)
        ViewCompat.setOnApplyWindowInsetsListener(kok) { v, ic ->
            val k = ic.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.updatePadding(left = k.left, top = k.top, right = k.right, bottom = k.bottom)
            ic
        }
    }

    protected fun saatNotu(kullanim: Int): String =
        getString(if (Kopru.bagliSaat() != null) R.string.kopru_kumanda_bagli else R.string.kopru_kumanda_kopuk) + "\n" + getString(kullanim)
}
