package nodomain.freeyourgadget.gadgetbridge.kopru

import android.Manifest
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Bundle
import android.view.Choreographer
import android.view.WindowManager
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.getSystemService
import nodomain.freeyourgadget.gadgetbridge.R
import nodomain.freeyourgadget.gadgetbridge.databinding.ActivityKopruMuzikBinding
import nodomain.freeyourgadget.gadgetbridge.util.PermissionsUtils
import org.slf4j.LoggerFactory
import kotlin.concurrent.thread
import kotlin.math.abs
import kotlin.math.sqrt

/** Bilekten müzik: tempo saatin yaydığı nabızdan, ezgi telefonun hareketinden, sahne saatin tuşlarından gelir. */
class BilekMuzikActivity : KopruEkrani(), Kumanda.Oturum, SensorEventListener {
    private lateinit var b: ActivityKopruMuzikBinding
    private val uretici = SesUretici()
    @Volatile private var caliyor = false
    private var is_: Thread? = null
    private var nabizdan = false
    private var durum = NabizYayini.Durum.KAPALI
    private var sonAtis = 0L
    private var vurgu = 0f
    private val yayin by lazy { NabizYayini(applicationContext, ::durumGeldi) { nabizGeldi(it) } }
    private val algilayici by lazy { getSystemService<SensorManager>() }

    private val izinIste = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { if (it.values.all { v -> v }) yayin.basla() }

    override fun onCreate(d: Bundle?) {
        super.onCreate(d)
        b = ActivityKopruMuzikBinding.inflate(layoutInflater)
        yerles(b.root)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        b.muzikGeri.setOnClickListener { finish() }
        b.muzikCal.setOnClickListener { calDur() }
        b.muzikOnceki.setOnClickListener { sahne(-1) }
        b.muzikSonraki.setOnClickListener { sahne(1) }
        b.muzikNabiz.setOnClickListener { nabizDugmesi() }
        b.muzikTempo.addOnChangeListener { _, v, kullanici -> if (kullanici) { uretici.vurus = v.toInt(); yaz() } }
    }

    override fun onStart() {
        super.onStart()
        Kumanda.basla(this)
        algilayici?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let { algilayici?.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
        Choreographer.getInstance().postFrameCallback(kare)
        yaz()
    }

    override fun onStop() {
        durdur()
        yayin.dur()
        nabizdan = false
        durum = NabizYayini.Durum.KAPALI
        algilayici?.unregisterListener(this)
        Choreographer.getInstance().removeFrameCallback(kare)
        Kumanda.bitir(this)
        super.onStop()
    }

    override fun bas(tus: Kumanda.Tus) = when (tus) {
        Kumanda.Tus.ONCEKI -> sahne(-1)
        Kumanda.Tus.SONRAKI -> sahne(1)
        Kumanda.Tus.OYNAT -> calDur()
    }

    private fun sahne(yon: Int) {
        val hepsi = SesUretici.Sahne.entries
        uretici.sahne = hepsi[(uretici.sahne.ordinal + yon + hepsi.size) % hepsi.size]
        yaz()
    }

    // ---- Ses ----

    private fun calDur() { if (caliyor) durdur() else cal(); yaz() }

    private fun cal() {
        val enAz = AudioTrack.getMinBufferSize(HIZ, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_FLOAT)
        val iz = try {
            AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_FLOAT).setSampleRate(HIZ).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setBufferSizeInBytes(maxOf(enAz, PARCA * 8)).build().also { it.play() }
        } catch (e: RuntimeException) {
            LOG.warn("Ses açılamadı", e)
            return
        }
        caliyor = true
        is_ = thread(name = "bilek-muzik", priority = Thread.MAX_PRIORITY) {
            val parca = FloatArray(PARCA)
            var ses = 0f
            try {
                // Kapanırken ses bir anda kesilmez, kısa sürede kısılır
                while (caliyor || ses > 0.01f) {
                    uretici.uret(parca)
                    val hedef = if (caliyor) 1f else 0f
                    for (i in parca.indices) { ses += (hedef - ses) * 0.0008f; parca[i] *= ses }
                    if (iz.write(parca, 0, PARCA, AudioTrack.WRITE_BLOCKING) < 0) break
                }
                iz.stop()
            } catch (e: IllegalStateException) { LOG.warn("Ses kesildi", e) } finally { iz.release() }
        }
    }

    private fun durdur() {
        caliyor = false
        is_?.join(1500)
        is_ = null
    }

    // ---- Telefonun hareketi: eğim notanın yüksekliği, sallama notaların sıklığı ----

    private val yercekimi = FloatArray(3)

    override fun onSensorChanged(o: SensorEvent) {
        var fark = 0f
        for (i in 0..2) { yercekimi[i] += (o.values[i] - yercekimi[i]) * 0.12f; fark += abs(o.values[i] - yercekimi[i]) }
        val boy = sqrt(yercekimi[0] * yercekimi[0] + yercekimi[1] * yercekimi[1] + yercekimi[2] * yercekimi[2])
        if (boy > 1f) uretici.yukseklik = 0.5f + 0.5f * yercekimi[1] / boy
        uretici.hareket += ((fark / 9f).coerceAtMost(1f) - uretici.hareket) * 0.06f
    }

    override fun onAccuracyChanged(s: Sensor?, d: Int) = Unit

    // ---- Nabız ----

    private fun nabizDugmesi() {
        if (durum == NabizYayini.Durum.ARANIYOR || durum == NabizYayini.Durum.BAGLI) {
            yayin.dur(); nabizdan = false; durumGeldi(NabizYayini.Durum.KAPALI)
            return
        }
        val izinler = arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        if (izinler.all { PermissionsUtils.checkPermission(this, it) }) yayin.basla() else izinIste.launch(izinler)
    }

    private fun durumGeldi(d: NabizYayini.Durum) {
        durum = d
        if (d != NabizYayini.Durum.BAGLI) nabizdan = false
        yaz()
    }

    private fun nabizGeldi(deger: Int) {
        nabizdan = true
        uretici.vurus = deger
        yaz()
    }

    // ---- Görünüm ----

    private val kare = object : Choreographer.FrameCallback {
        override fun doFrame(an: Long) {
            if (uretici.atis != sonAtis) { sonAtis = uretici.atis; vurgu = 1f } else if (vurgu > 0f) vurgu = (vurgu - 0.06f).coerceAtLeast(0f)
            halka()
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    private fun sahneAdi() = getString(when (uretici.sahne) { SesUretici.Sahne.AKSAM -> R.string.kopru_muzik_aksam; SesUretici.Sahne.SABAH -> R.string.kopru_muzik_sabah; SesUretici.Sahne.DENIZ -> R.string.kopru_muzik_deniz })

    private fun halka() = b.muzikHalka.ayarla(
        sahneAdi(), uretici.vurus.toString(), getString(if (nabizdan) R.string.kopru_muzik_nabizdan else R.string.kopru_muzik_elle),
        0.08f + 0.92f * uretici.yukseklik, if (nabizdan) R.color.kopru_kadran_adim else R.color.kopru_kadran_pil, if (caliyor) vurgu else 0f
    )

    private fun yaz() {
        b.muzikCal.setText(if (caliyor) R.string.kopru_muzik_dur else R.string.kopru_muzik_cal)
        b.muzikTempo.isEnabled = !nabizdan
        b.muzikTempo.value = uretici.vurus.toFloat().coerceIn(b.muzikTempo.valueFrom, b.muzikTempo.valueTo)
        b.muzikNabiz.setText(if (durum == NabizYayini.Durum.ARANIYOR || durum == NabizYayini.Durum.BAGLI) R.string.kopru_muzik_nabiz_birak else R.string.kopru_muzik_nabiz_bagla)
        b.muzikNabizDurum.setText(
            when (durum) {
                NabizYayini.Durum.KAPALI -> R.string.kopru_muzik_nabiz_alt
                NabizYayini.Durum.ARANIYOR -> R.string.kopru_muzik_araniyor
                NabizYayini.Durum.BULUNAMADI -> R.string.kopru_muzik_bulunamadi
                NabizYayini.Durum.BAGLI -> R.string.kopru_muzik_bagli
                NabizYayini.Durum.KOPTU -> R.string.kopru_muzik_koptu
                NabizYayini.Durum.BLUETOOTH_KAPALI -> R.string.kopru_muzik_bt
            }
        )
        b.muzikNot.text = saatNotu(R.string.kopru_muzik_kullanim)
        Kumanda.yaz(this, sahneAdi(), getString(if (nabizdan) R.string.kopru_muzik_saat_nabiz else R.string.kopru_muzik_saat_tempo, uretici.vurus), caliyor)
    }

    private companion object {
        val LOG = LoggerFactory.getLogger(BilekMuzikActivity::class.java)
        const val HIZ = 44100
        const val PARCA = 1024
    }
}
