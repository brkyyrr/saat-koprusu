package nodomain.freeyourgadget.gadgetbridge.kopru

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.drawable.Animatable
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import androidx.recyclerview.widget.GridLayoutManager
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import nodomain.freeyourgadget.gadgetbridge.R
import nodomain.freeyourgadget.gadgetbridge.databinding.ActivityKopruKadranlarBinding
import nodomain.freeyourgadget.gadgetbridge.databinding.SayfaKopruKadranBinding
import nodomain.freeyourgadget.gadgetbridge.impl.GBDevice

/** Saatteki kadranlar resimleriyle: saatte göster, sil, resmini değiştir. */
class KadranlarActivity : AppCompatActivity() {
    private lateinit var b: ActivityKopruKadranlarBinding
    private val uyarlayici = KadranListesi(null, ::ayrinti)
    private var acik: BottomSheetDialog? = null
    private var resmiSecilen: String? = null

    private val resimSec = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { adres ->
        val k = Kadranlar.liste().firstOrNull { it.id == resmiSecilen }
        if (adres != null && k != null) {
            if (!Kadranlar.resimSec(this, k, adres)) Toast.makeText(this, R.string.kopru_kadran_resim_hata, Toast.LENGTH_LONG).show()
            yenile()
        }
    }

    private val dinleyici = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = yenile()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        resmiSecilen = savedInstanceState?.getString("resim")
        b = ActivityKopruKadranlarBinding.inflate(layoutInflater)
        setContentView(b.root)
        ViewCompat.setOnApplyWindowInsetsListener(b.root) { v, ic ->
            val k = ic.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.updatePadding(left = k.left, top = k.top, right = k.right)
            b.kadranIzgara.updatePadding(bottom = k.bottom + b.kadranIzgara.paddingTop)
            ic
        }
        b.kadranGeri.setOnClickListener { finish() }
        val genislik = resources.configuration.screenWidthDp / resources.configuration.fontScale
        b.kadranIzgara.layoutManager = GridLayoutManager(this, (genislik / 120).toInt().coerceIn(2, 6))
        b.kadranIzgara.adapter = uyarlayici
        LocalBroadcastManager.getInstance(this).registerReceiver(dinleyici, IntentFilter(Kadranlar.ACTION_GELDI).apply { addAction(GBDevice.ACTION_DEVICE_CHANGED) })
        intent.getStringExtra(ACILACAK)?.takeIf { savedInstanceState == null }?.let { id -> Kadranlar.liste().firstOrNull { it.id == id }?.let(::ayrinti) }
    }

    override fun onStart() {
        super.onStart()
        yenile()
        Kadranlar.iste()
    }

    override fun onSaveInstanceState(d: Bundle) {
        super.onSaveInstanceState(d)
        d.putString("resim", resmiSecilen)
    }

    override fun onDestroy() {
        LocalBroadcastManager.getInstance(this).unregisterReceiver(dinleyici)
        acik?.dismiss()
        super.onDestroy()
    }

    private fun yenile() {
        uyarlayici.yenile(b.root)
        val sayi = uyarlayici.itemCount
        b.kadranBilgi.text = when {
            Kopru.bagliSaat() == null && sayi == 0 -> getString(R.string.kopru_kadran_bekle)
            Kopru.bagliSaat() == null -> getString(R.string.kopru_kadran_kopuk)
            sayi == 0 -> getString(R.string.kopru_kadran_okunuyor)
            else -> resources.getString(R.string.kopru_kadran_sayi, sayi)
        }
    }

    private fun ayrinti(k: Kadranlar.Kadran) {
        val s = SayfaKopruKadranBinding.inflate(layoutInflater)
        val sayfa = BottomSheetDialog(this)
        val resim = Kadranlar.resim(this, k)
        val hareketli = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) Kadranlar.hareketli(this, k) else null
        when {
            hareketli != null -> { s.sayfaResim.setImageDrawable(hareketli); (hareketli as? Animatable)?.start() }
            resim != null -> s.sayfaResim.setImageBitmap(resim)
            else -> s.sayfaResim.setImageResource(R.drawable.kopru_kadran_bos)
        }
        s.sayfaAd.text = KadranListesi.ad(this, k)
        s.sayfaAciklama.setText(
            when {
                k.secili -> R.string.kopru_kadran_secili_aciklama
                resim == null -> R.string.kopru_kadran_resimsiz
                else -> R.string.kopru_kadran_sec_aciklama
            }
        )
        s.sayfaGoster.isVisible = !k.secili
        s.sayfaGoster.setOnClickListener { hazirken { Kadranlar.sec(k); sayfa.dismiss(); Toast.makeText(this, R.string.kopru_kadran_gonderildi, Toast.LENGTH_SHORT).show() } }
        s.sayfaResimSec.setOnClickListener {
            resmiSecilen = k.id
            sayfa.dismiss()
            resimSec.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
        // Saatle gelen kadranlar silinemez
        s.sayfaSil.isVisible = !k.fabrika
        s.sayfaSil.setOnClickListener {
            hazirken {
                MaterialAlertDialogBuilder(this)
                    .setTitle(getString(R.string.kopru_kadran_sil_baslik, KadranListesi.ad(this, k)))
                    .setMessage(R.string.kopru_kadran_sil_aciklama)
                    .setPositiveButton(R.string.kopru_kadran_sil) { _, _ -> Kadranlar.sil(k); sayfa.dismiss() }
                    .setNegativeButton(R.string.kopru_vazgec, null)
                    .show()
            }
        }
        sayfa.setContentView(s.root)
        sayfa.behavior.state = BottomSheetBehavior.STATE_EXPANDED
        sayfa.behavior.skipCollapsed = true
        acik = sayfa
        sayfa.show()
    }

    /** Liste bu bağlantıda okunmadıysa saat komutu anlamaz. */
    private fun hazirken(is_: () -> Unit) {
        if (Kopru.bagliSaat() != null && Kadranlar.taze) is_() else Toast.makeText(this, R.string.kopru_kadran_hazir_degil, Toast.LENGTH_SHORT).show()
    }

    companion object {
        const val ACILACAK = "kadran"
    }
}
