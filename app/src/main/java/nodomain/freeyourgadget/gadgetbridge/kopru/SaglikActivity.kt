package nodomain.freeyourgadget.gadgetbridge.kopru

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.core.content.edit
import androidx.core.view.isVisible
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import nodomain.freeyourgadget.gadgetbridge.GBApplication
import nodomain.freeyourgadget.gadgetbridge.R
import nodomain.freeyourgadget.gadgetbridge.activities.devicesettings.DeviceSettingsPreferenceConst as Ayar
import nodomain.freeyourgadget.gadgetbridge.databinding.ActivityKopruSaglikBinding
import nodomain.freeyourgadget.gadgetbridge.devices.huawei.HuaweiConstants
import nodomain.freeyourgadget.gadgetbridge.devices.huawei.HuaweiDeviceStateManager
import nodomain.freeyourgadget.gadgetbridge.devices.huawei.ui.HuaweiStressCalibrationActivity
import nodomain.freeyourgadget.gadgetbridge.impl.GBDevice
import org.slf4j.LoggerFactory
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import java.util.concurrent.Executors

/** Haftanın özeti, stres ve oksijen grafikleri ve saatin kendi sağlık uyarıları. */
class SaglikActivity : KopruEkrani() {
    private lateinit var b: ActivityKopruSaglikBinding
    private val isci = Executors.newSingleThreadExecutor()
    private var ciziliyor = false
    private val dil by lazy { Locale.forLanguageTag(getString(R.string.kopru_dil)) }

    private val dinleyici = object : BroadcastReceiver() {
        override fun onReceive(c: Context, niyet: Intent) {
            if (niyet.action == GBApplication.ACTION_NEW_DATA) olcumler()
            ciz()
        }
    }

    override fun onCreate(d: Bundle?) {
        super.onCreate(d)
        b = ActivityKopruSaglikBinding.inflate(layoutInflater)
        yerles(b.root)
        b.saglikGeri.setOnClickListener { finish() }
        for (a in listOf(b.saglikHafta, b.saglikStres, b.saglikOksijen, b.saglikOturma)) a.isSaveEnabled = false

        dinle(b.saglikHafta) { acik -> GBApplication.getPrefs().preferences.edit { putBoolean(Kopru.AYAR_HAFTA, acik) }; Haftalik.kur(this) }
        b.saglikHaftaDene.setOnClickListener {
            isci.execute { val gitti = Haftalik.gonder(); runOnUiThread { soyle(if (gitti) R.string.kopru_deneme_gitti else R.string.kopru_hafta_yok) } }
        }
        dinle(b.saglikStres) { acik ->
            if (acik && ayar()?.getString(HuaweiConstants.PREF_HUAWEI_STRESS_LAST_DATA, null) == null) {
                // Saat, ilk ölçüm yapılmadan kendiliğinden stres ölçmez; o ekran bitince anahtarı kendisi açar
                startActivity(Intent(this, HuaweiStressCalibrationActivity::class.java).putExtra(GBDevice.EXTRA_DEVICE, saat()))
            } else yaz(HuaweiConstants.PREF_HUAWEI_STRESS_SWITCH) { putBoolean(it, acik) }
        }
        dinle(b.saglikOksijen) { acik -> yaz(Ayar.PREF_SPO_AUTOMATIC_ENABLE) { putBoolean(it, acik) } }

        b.saglikYuksek.setOnClickListener { esikSec(R.string.kopru_uyari_yuksek, HuaweiConstants.PREF_HUAWEI_HEART_RATE_HIGH_ALERT, YUKSEK, R.string.kopru_uyari_atim, Ayar.PREF_HEARTRATE_AUTOMATIC_ENABLE) }
        b.saglikDusuk.setOnClickListener { esikSec(R.string.kopru_uyari_dusuk, HuaweiConstants.PREF_HUAWEI_HEART_RATE_LOW_ALERT, DUSUK, R.string.kopru_uyari_atim, Ayar.PREF_HEARTRATE_AUTOMATIC_ENABLE) }
        b.saglikOksijenAz.setOnClickListener { esikSec(R.string.kopru_uyari_oksijen, HuaweiConstants.PREF_HUAWEI_SPO_LOW_ALERT, OKSIJEN, R.string.kopru_uyari_yuzde, Ayar.PREF_SPO_AUTOMATIC_ENABLE) }
        dinle(b.saglikOturma) { acik -> oturma(acik) }
        b.saglikOturmaSure.setOnClickListener {
            MaterialAlertDialogBuilder(this).setTitle(R.string.kopru_uyari_oturma)
                .setItems(OTURMA.map { getString(R.string.kopru_hafta_dakika, it) }.toTypedArray()) { _, i ->
                    yaz(Ayar.PREF_INACTIVITY_ENABLE) { putString(Ayar.PREF_INACTIVITY_THRESHOLD, OTURMA[i].toString()) }
                }.setNegativeButton(R.string.kopru_vazgec, null).show()
        }
    }

    override fun onStart() {
        super.onStart()
        LocalBroadcastManager.getInstance(this).registerReceiver(dinleyici, IntentFilter(GBDevice.ACTION_DEVICE_CHANGED).apply { addAction(GBApplication.ACTION_NEW_DATA) })
        olcumler()
        ciz()
    }

    override fun onStop() { LocalBroadcastManager.getInstance(this).unregisterReceiver(dinleyici); super.onStop() }
    override fun onDestroy() { isci.shutdown(); super.onDestroy() }

    private fun saat(): GBDevice? = Kopru.bagliSaat() ?: GBApplication.app().deviceManager.devices.firstOrNull()
    private fun ayar(): SharedPreferences? = saat()?.let { GBApplication.getDeviceSpecificSharedPrefs(it.address) }
    private fun soyle(yazi: Int) { if (!isDestroyed) Toast.makeText(this, yazi, Toast.LENGTH_SHORT).show() }

    private fun dinle(a: MaterialSwitch, is_: (Boolean) -> Unit) = a.setOnCheckedChangeListener { _, acik -> if (!ciziliyor) { is_(acik); ciz() } }

    /** Ayarı saate özel ayarlara yazar ve saate gönderir. */
    private fun yaz(ayar: String, degis: SharedPreferences.Editor.(String) -> Unit) {
        val s = Kopru.bagliSaat() ?: return soyle(R.string.kopru_once_baglan)
        GBApplication.getDeviceSpecificSharedPrefs(s.address).edit { degis(ayar) }
        GBApplication.deviceService(s).onSendConfiguration(ayar)
        ciz()
    }

    private fun oturma(acik: Boolean) = yaz(Ayar.PREF_INACTIVITY_ENABLE) {
        putBoolean(it, acik)
        val eski = ayar() ?: return@yaz
        if (GUNLER.none { g -> eski.getBoolean(g, false) }) for (g in GUNLER) putBoolean(g, true)
        if (!eski.contains(Ayar.PREF_INACTIVITY_START)) putString(Ayar.PREF_INACTIVITY_START, "09:00")
        if (!eski.contains(Ayar.PREF_INACTIVITY_END)) putString(Ayar.PREF_INACTIVITY_END, "21:00")
    }

    private fun esikSec(baslik: Int, ayar: String, degerler: List<Int>, birim: Int, olcum: String) =
        MaterialAlertDialogBuilder(this).setTitle(baslik)
            .setItems(degerler.map { if (it == 0) getString(R.string.kopru_kapali) else getString(birim, it) }.toTypedArray()) { _, i ->
                // Uyarı, sürekli ölçüm açık değilse çalışmaz
                if (degerler[i] > 0 && ayar()?.getBoolean(olcum, false) != true) yaz(olcum) { putBoolean(it, true) }
                yaz(ayar) { putString(it, degerler[i].toString()) }
            }.setNegativeButton(R.string.kopru_vazgec, null).show()

    // ---- Çizim ----

    private fun etkin(v: View, acik: Boolean) { v.isEnabled = acik; v.alpha = if (acik) 1f else 0.4f }
    private fun deger(ad: Int, d: String) = getString(R.string.kopru_hatirlat_deger, getString(ad), d)

    private fun ciz() {
        if (isDestroyed) return
        ciziliyor = true
        val s = saat()
        val bagli = s?.isInitialized == true
        val a = ayar()
        // Saatin neleri desteklediği yalnız bağlıyken bilinir; bağlı değilken hiçbir satır gizlenmez
        val d = if (bagli) HuaweiDeviceStateManager.get(s!!) else null
        val yok = mutableListOf<Int>()
        fun bak(var_: Boolean?, ad: Int, vararg gorunum: View) {
            if (var_ == false) yok += ad
            for (g in gorunum) { g.isVisible = var_ != false; etkin(g, bagli) }
        }
        b.saglikBagla.isVisible = !bagli
        b.saglikHafta.isChecked = Haftalik.acik()
        etkin(b.saglikHaftaDene, bagli)

        bak(d?.supportsAutoStress(), R.string.kopru_stres, b.saglikStres)
        b.saglikStres.isChecked = a?.getBoolean(HuaweiConstants.PREF_HUAWEI_STRESS_SWITCH, false) == true
        bak(s?.takeIf { bagli }?.let { d!!.supportsSPo2(it) }, R.string.kopru_oksijen, b.saglikOksijen)
        b.saglikOksijen.isChecked = a?.getBoolean(Ayar.PREF_SPO_AUTOMATIC_ENABLE, false) == true

        fun esik(ayar: String, birim: Int) = a?.getString(ayar, "0")?.toIntOrNull()?.takeIf { it > 0 }?.let { getString(birim, it) } ?: getString(R.string.kopru_kapali)
        bak(d?.supportsHighHeartRateAlert(), R.string.kopru_uyari_yuksek, b.saglikYuksek)
        b.saglikYuksek.text = deger(R.string.kopru_uyari_yuksek, esik(HuaweiConstants.PREF_HUAWEI_HEART_RATE_HIGH_ALERT, R.string.kopru_uyari_atim))
        bak(d?.supportsLowHeartRateAlert(), R.string.kopru_uyari_dusuk, b.saglikDusuk)
        b.saglikDusuk.text = deger(R.string.kopru_uyari_dusuk, esik(HuaweiConstants.PREF_HUAWEI_HEART_RATE_LOW_ALERT, R.string.kopru_uyari_atim))
        bak(d?.supportsLowSPo2Alert(), R.string.kopru_uyari_oksijen, b.saglikOksijenAz)
        b.saglikOksijenAz.text = deger(R.string.kopru_uyari_oksijen, esik(HuaweiConstants.PREF_HUAWEI_SPO_LOW_ALERT, R.string.kopru_uyari_yuzde))
        bak(d?.supportsActivityReminder(), R.string.kopru_uyari_oturma, b.saglikOturma)
        b.saglikOturma.isChecked = a?.getBoolean(Ayar.PREF_INACTIVITY_ENABLE, false) == true
        b.saglikOturmaSure.isVisible = b.saglikOturma.isVisible && b.saglikOturma.isChecked
        etkin(b.saglikOturmaSure, bagli)
        b.saglikOturmaSure.text = deger(R.string.kopru_uyari_sure, getString(R.string.kopru_hafta_dakika, a?.getString(Ayar.PREF_INACTIVITY_THRESHOLD, "60")?.toIntOrNull() ?: 60))

        b.saglikYok.isVisible = yok.isNotEmpty()
        b.saglikYok.text = getString(R.string.kopru_desteksiz, yok.distinct().joinToString(", ") { getString(it) })
        ciziliyor = false
    }

    private class Olcum(val an: Long, val deger: Int)

    private fun olcumler() {
        val s = saat() ?: return
        if (isci.isShutdown) return
        isci.execute {
            val hafta = Haftalik.oku(s)
            val simdi = System.currentTimeMillis()
            var stres = emptyList<Olcum>()
            var oksijen = emptyList<Olcum>()
            try {
                GBApplication.acquireDB().use { db ->
                    stres = s.deviceCoordinator.getStressSampleProvider(s, db.daoSession)?.getAllSamples(simdi - GUN_MS, simdi).orEmpty().filter { it.stress in 1..100 }.map { Olcum(it.timestamp, it.stress) }
                    oksijen = s.deviceCoordinator.getSpo2SampleProvider(s, db.daoSession)?.getAllSamples(simdi - GUN_MS, simdi).orEmpty().filter { it.spo2 in 50..100 }.map { Olcum(it.timestamp, it.spo2) }
                }
            } catch (e: Exception) { LOG.warn("Stres ve oksijen okunamadı", e) }
            runOnUiThread { if (!isDestroyed) { haftaCiz(hafta); gunCiz(stres, b.saglikStresGrafik, b.saglikStresMetin, 0, true, simdi); gunCiz(oksijen, b.saglikOksijenGrafik, b.saglikOksijenMetin, 80, false, simdi) } }
        }
    }

    private fun haftaCiz(o: Haftalik.Ozet?) {
        val dolu = o != null && !o.bos
        b.saglikHaftaGrafik.isVisible = dolu
        b.saglikHaftaAlt.isVisible = dolu
        if (!dolu) return b.saglikHaftaMetin.setText(R.string.kopru_hafta_yok)
        b.saglikHaftaMetin.text = Haftalik.metin(this, o!!)
        val sayi = NumberFormat.getIntegerInstance(dil)
        val bicim = DateTimeFormatter.ofPattern("d MMMM EEEE", dil)
        b.saglikHaftaGrafik.cubuklar(
            o.gunler.mapIndexed { i, g -> GrafikGorunumu.Nokta((i + 0.5f) / 7, g.adim, "${g.gun.format(bicim)}: ${getString(R.string.kopru_grafik_adim, sayi.format(g.adim))}") },
            o.gunler.map { it.gun.dayOfWeek.getDisplayName(TextStyle.SHORT, dil) }
        )
        b.saglikHaftaGrafik.contentDescription = o.gunler.joinToString("\n") { "${it.gun.format(bicim)}: ${sayi.format(it.adim)}" }
    }

    private fun gunCiz(o: List<Olcum>, g: GrafikGorunumu, m: android.widget.TextView, taban: Int, cizgili: Boolean, simdi: Long) {
        g.isVisible = o.isNotEmpty()
        if (o.isEmpty()) return m.setText(R.string.kopru_grafik_yok)
        val bas = simdi - GUN_MS
        val bicim = DateTimeFormatter.ofPattern("HH:mm")
        fun saatYaz(ms: Long) = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(bicim)
        fun x(ms: Long) = ((ms - bas).toFloat() / GUN_MS).coerceIn(0f, 1f)
        val son = o.last()
        val ozet = getString(R.string.kopru_grafik_ozet, son.deger, saatYaz(son.an), o.map { it.deger }.average().toInt(), o.minOf { it.deger }, o.maxOf { it.deger })
        m.text = ozet
        g.contentDescription = ozet
        g.noktalar(o.map { GrafikGorunumu.Nokta(x(it.an), it.deger, "${saatYaz(it.an)}: ${it.deger}") }, minOf(taban, o.minOf { it.deger } / 10 * 10), 100,
            listOf(0f to saatYaz(bas), 0.5f to saatYaz(bas + GUN_MS / 2), 1f to getString(R.string.kopru_grafik_simdi)), if (cizgili) 90 / 1440f else 0f)
    }

    private companion object {
        val LOG = LoggerFactory.getLogger(SaglikActivity::class.java)!!
        const val GUN_MS = 86_400_000L
        val YUKSEK = listOf(0, 100, 110, 120, 130, 140, 150)
        val DUSUK = listOf(0, 40, 45, 50)
        val OKSIJEN = listOf(0, 75, 80, 85, 90)
        val OTURMA = listOf(60, 90, 120)
        val GUNLER = listOf(Ayar.PREF_INACTIVITY_MO, Ayar.PREF_INACTIVITY_TU, Ayar.PREF_INACTIVITY_WE, Ayar.PREF_INACTIVITY_TH, Ayar.PREF_INACTIVITY_FR, Ayar.PREF_INACTIVITY_SA, Ayar.PREF_INACTIVITY_SU)
    }
}
