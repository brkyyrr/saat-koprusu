package nodomain.freeyourgadget.gadgetbridge.kopru

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.content.getSystemService
import nodomain.freeyourgadget.gadgetbridge.GBApplication
import nodomain.freeyourgadget.gadgetbridge.R
import nodomain.freeyourgadget.gadgetbridge.kopru.AntrenmanSayaci.Asama
import org.slf4j.LoggerFactory

/** Çalışan antrenman. Ekran kapansa da sürer; her aşama değişince saat titrer, müzik ekranı kalan süreyi gösterir. */
object Antrenman : Kumanda.Oturum {
    private val LOG = LoggerFactory.getLogger(Antrenman::class.java)
    const val AYAR_SES = "kopru_antrenman_ses"
    private const val EN_UZUN_MS = 3 * 60 * 60_000L
    private const val ADIM_MS = 200L

    private val ana = Handler(Looper.getMainLooper())
    var sayac: AntrenmanSayaci? = null; private set
    var ekran: (() -> Unit)? = null
    private var kilit: PowerManager.WakeLock? = null
    private var ton: ToneGenerator? = null
    private var sonBildirim: Int? = null
    private var sonBip = 0L

    private val simdi get() = SystemClock.elapsedRealtime()
    private val c: Context get() = GBApplication.getContext()
    val surer: Boolean get() = sayac?.surer == true

    fun basla(plan: AntrenmanSayaci.Plan) {
        bitir()
        sayac = AntrenmanSayaci(plan).also { it.basla(simdi) }
        kilit = c.getSystemService<PowerManager>()?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "saatkoprusu:antrenman")?.apply { acquire(EN_UZUN_MS) }
        // Ses çıkarılamaması antrenmanı durdurmamalı
        ton = try { ToneGenerator(AudioManager.STREAM_MUSIC, 70) } catch (e: RuntimeException) { LOG.warn("Ses açılamadı", e); null }
        Kumanda.basla(this)
        duyur()
        ana.post(tik)
    }

    fun bitir() {
        ana.removeCallbacks(tik)
        sayac?.bitir()
        kapat()
        ekran?.invoke()
    }

    private fun kapat() {
        kilit?.let { if (it.isHeld) it.release() }
        kilit = null
        ton?.release()
        ton = null
        Kumanda.bitir(this)
    }

    override fun bas(tus: Kumanda.Tus) {
        val s = sayac ?: return
        if (!s.surer) return
        val once = s.asama to s.set
        when (tus) {
            Kumanda.Tus.ONCEKI -> s.onceki(simdi)
            Kumanda.Tus.SONRAKI -> s.sonraki(simdi)
            Kumanda.Tus.OYNAT -> if (s.kendiHizinda) s.sonraki(simdi) else s.duraklat(simdi)
        }
        if (once != s.asama to s.set) duyur()
        yaz()
    }

    private val tik = object : Runnable {
        override fun run() {
            val s = sayac ?: return
            if (s.ilerle(simdi)) duyur()
            val kalan = (s.kalan(simdi) + 999) / 1000
            if (s.surer && !s.duraklatildi && !s.kendiHizinda && kalan in 1..3 && kalan != sonBip) bip(ToneGenerator.TONE_PROP_BEEP, 90)
            sonBip = kalan
            yaz()
            if (s.surer) ana.postDelayed(this, ADIM_MS)
        }
    }

    private fun bip(tur: Int, ms: Int) { if (GBApplication.getPrefs().getBoolean(AYAR_SES, true)) ton?.startTone(tur, ms) }

    /** Yeni aşamayı saate titreşimle bildirir; önceki aşamanın bildirimi saatten kalkar, yığılmaz. */
    private fun duyur() {
        val s = sayac ?: return
        bip(ToneGenerator.TONE_PROP_BEEP2, 250)
        val saat = Kopru.bagliSaat()
        if (saat != null) sonBildirim?.let { GBApplication.deviceService(saat).onDeleteNotification(it) }
        sonBildirim = Kopru.saateYaz(baslik(s), altYazi(s))
        if (s.asama == Asama.BITTI) { yaz(); ana.postDelayed({ if (sayac === s && !s.surer) kapat() }, 4000) }
    }

    private fun yaz() {
        val s = sayac ?: return
        if (!Kumanda.acik && s.surer) Kumanda.basla(this)
        Kumanda.yaz(this, baslik(s) + saatSuresi(s), altYazi(s), s.surer && !s.duraklatildi)
        ekran?.invoke()
    }

    /** Saate her saniye yazı göndermemek için süre beşer beşer, son on saniyede birer birer iner. */
    private fun saatSuresi(s: AntrenmanSayaci): String {
        if (!s.surer || s.kendiHizinda) return ""
        val sn = (s.kalan(simdi) + 999) / 1000
        return "  " + sure(if (sn > 10) (sn + 4) / 5 * 5 else sn)
    }

    fun sure(sn: Long): String = "%d:%02d".format(sn / 60, sn % 60)

    fun baslik(s: AntrenmanSayaci): String = c.getString(
        when (s.asama) {
            Asama.HAZIR -> R.string.kopru_antrenman
            Asama.HAZIRLAN -> R.string.kopru_antrenman_hazirlan
            Asama.CALIS -> R.string.kopru_antrenman_calis
            Asama.DINLEN -> R.string.kopru_antrenman_dinlen
            Asama.BITTI -> R.string.kopru_antrenman_bitti
        }
    )

    fun altYazi(s: AntrenmanSayaci): String = when {
        s.asama == Asama.BITTI -> c.getString(R.string.kopru_antrenman_bitti_alt, s.plan.set)
        s.duraklatildi -> c.getString(R.string.kopru_antrenman_durdu, s.set, s.plan.set)
        s.asama == Asama.DINLEN -> c.getString(R.string.kopru_antrenman_siradaki, s.set + 1, s.plan.set)
        s.kendiHizinda -> c.getString(R.string.kopru_antrenman_kendi, s.set, s.plan.set)
        else -> c.getString(R.string.kopru_antrenman_set, s.set, s.plan.set)
    }
}
