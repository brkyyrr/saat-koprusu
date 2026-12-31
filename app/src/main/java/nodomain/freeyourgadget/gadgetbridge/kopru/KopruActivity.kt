package nodomain.freeyourgadget.gadgetbridge.kopru

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.text.InputType
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.timepicker.MaterialTimePicker
import com.google.android.material.timepicker.TimeFormat
import nodomain.freeyourgadget.gadgetbridge.BuildConfig
import nodomain.freeyourgadget.gadgetbridge.GBApplication
import nodomain.freeyourgadget.gadgetbridge.R
import nodomain.freeyourgadget.gadgetbridge.activities.BackupRestoreProgressActivity
import nodomain.freeyourgadget.gadgetbridge.activities.ConfigureAlarms
import nodomain.freeyourgadget.gadgetbridge.activities.ConfigureContacts
import nodomain.freeyourgadget.gadgetbridge.activities.ControlCenterv2
import nodomain.freeyourgadget.gadgetbridge.activities.charts.ActivityChartsActivity
import nodomain.freeyourgadget.gadgetbridge.activities.devicesettings.DeviceSettingsActivity
import nodomain.freeyourgadget.gadgetbridge.activities.devicesettings.DeviceSettingsPreferenceConst
import nodomain.freeyourgadget.gadgetbridge.activities.discovery.DiscoveryRequirementsActivity
import nodomain.freeyourgadget.gadgetbridge.activities.install.FileInstallerActivity
import nodomain.freeyourgadget.gadgetbridge.databinding.ActivityKopruBinding
import nodomain.freeyourgadget.gadgetbridge.databinding.ItemKopruAdimBinding
import nodomain.freeyourgadget.gadgetbridge.databinding.ItemKopruGunBinding
import nodomain.freeyourgadget.gadgetbridge.devices.DeviceManager
import nodomain.freeyourgadget.gadgetbridge.devices.huawei.HuaweiDeviceStateManager
import nodomain.freeyourgadget.gadgetbridge.externalevents.NotificationListener
import nodomain.freeyourgadget.gadgetbridge.impl.GBDevice
import nodomain.freeyourgadget.gadgetbridge.model.ActivityUser
import nodomain.freeyourgadget.gadgetbridge.model.NotificationSpec
import nodomain.freeyourgadget.gadgetbridge.model.NotificationType
import nodomain.freeyourgadget.gadgetbridge.model.weather.Weather
import nodomain.freeyourgadget.gadgetbridge.util.AutoStartUtils
import nodomain.freeyourgadget.gadgetbridge.util.PermissionsUtils
import org.slf4j.LoggerFactory
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.Executors

/** Saat Köprüsü ana ekranı. Üç sekme: günün özeti, bildirim kuralları, saatin kendisi. */
class KopruActivity : AppCompatActivity() {
    private lateinit var b: ActivityKopruBinding
    private val ayarlar: SharedPreferences get() = GBApplication.getPrefs().preferences
    private var caliyor = false
    private val isci = Executors.newSingleThreadExecutor()
    private val saatBicimi = DateTimeFormatter.ofPattern("HH:mm")

    private val izinIste = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { sonuc ->
        // İkinci redden sonra Android soruyu göstermez; o zaman ayar sayfası açılır
        if (sonuc.any { (izin, verildi) -> !verildi && !ActivityCompat.shouldShowRequestPermissionRationale(this, izin) }) {
            uygulamaBilgisi()
        }
        yenile()
    }

    private val kadranSec = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            startActivity(
                Intent(this, FileInstallerActivity::class.java).setData(uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            )
        }
    }

    private val takvimIzni = registerForActivityResult(ActivityResultContracts.RequestPermission()) { verildi ->
        if (verildi) takvimYaz(true)
        else if (!ActivityCompat.shouldShowRequestPermissionRationale(this, Manifest.permission.READ_CALENDAR)) uygulamaBilgisi()
        yenile()
    }

    private val yedekAl = registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri: Uri? -> if (uri != null) yedekEkrani(uri, "export") }

    private val yedekDon = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) MaterialAlertDialogBuilder(this).setTitle(R.string.kopru_yedek_don).setMessage(R.string.kopru_yedek_uyari)
            .setPositiveButton(R.string.kopru_yedek_devam) { _, _ ->
                GBApplication.deviceService().disconnect()
                yedekEkrani(uri, "import")
            }.setNegativeButton(R.string.kopru_vazgec, null).show()
    }

    private val kadranSerit = KadranListesi(104) { startActivity(Intent(this, KadranlarActivity::class.java).putExtra(KadranlarActivity.ACILACAK, it.id)) }

    private val dinleyici = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            yenile()
            if (intent.action == GBApplication.ACTION_NEW_DATA) saglikYenile()
            if (intent.action == Kadranlar.ACTION_GELDI) seritYenile()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        b = ActivityKopruBinding.inflate(layoutInflater)
        setContentView(b.root)
        ViewCompat.setOnApplyWindowInsetsListener(b.root) { v, ic ->
            val k = ic.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            // Alt boşluğu sekme çubuğu kendisi ekler
            v.updatePadding(left = k.left, top = k.top, right = k.right)
            ic
        }
        b.kopruSekmeler.setOnItemSelectedListener { sekme(it.itemId); true }
        sekme(b.kopruSekmeler.selectedItemId)

        b.kopruBaglan.setOnClickListener { baglanDugmesi() }
        b.kopruCaldir.setOnClickListener {
            caliyor = !caliyor
            saat()?.let { s -> GBApplication.deviceService(s).onFindDevice(caliyor) }
            yenile()
        }

        anahtar(b.kopruWhatsapp, Kopru.AYAR_WHATSAPP, true)
        anahtar(b.kopruSms, Kopru.AYAR_SMS, true)
        anahtar(b.kopruArama, Kopru.AYAR_ARAMA, true)
        anahtar(b.kopruKodGizle, Kopru.AYAR_KOD_GIZLE, true)
        anahtar(b.kopruEkran, Kopru.AYAR_EKRAN_ACIKKEN, false)
        anahtar(b.kopruSessiz, Kopru.AYAR_RAHATSIZ_ETME, true)
        anahtar(b.kopruMuzik, Kopru.AYAR_MUZIK, false)
        anahtar(b.kopruYol, Kopru.AYAR_YOL, false) { if (!b.kopruYol.isChecked) YolTarifi.bitti(); yenile() }
        b.kopruYolDene.setOnClickListener { bagliyken { YolTarifi.ornek(this); Toast.makeText(this, R.string.kopru_deneme_gitti, Toast.LENGTH_SHORT).show() } }
        anahtar(b.kopruHava, Kopru.AYAR_HAVA, true) { HavaDurumu.yenile(zorla = true) { runOnUiThread { havaYenile() } }; havaYenile() }
        anahtar(b.kopruSabah, Kopru.AYAR_SABAH, true) { SabahOzeti.kur(this) }
        b.kopruEsitle.setOnClickListener { bagliyken { Kopru.esitle(); yenile() } }
        b.kopruHavaAc.setOnClickListener { sehirSor() }
        b.kopruHavaVar.setOnClickListener { sehirSor() }
        b.kopruSabahSaat.setOnClickListener { sabahSaatiSec() }
        b.kopruSabahDene.setOnClickListener {
            bagliyken { isci.execute { SabahOzeti.gonder() }; Toast.makeText(this, R.string.kopru_deneme_gitti, Toast.LENGTH_SHORT).show() }
        }
        b.kopruCevaplar.setOnClickListener { bagliyken { cevaplariDuzenle() } }
        b.kopruEngelli.setOnClickListener { engelliDuzenle() }
        b.kopruSite.setOnClickListener { siteDuzenle() }
        b.kopruUygulamaSite.setOnClickListener { siteDuzenle() }
        b.kopruUygulamaHatirlat.setOnClickListener { startActivity(Intent(this, HatirlatmaActivity::class.java)) }
        b.kopruUygulamaAntrenman.setOnClickListener { startActivity(Intent(this, AntrenmanActivity::class.java)) }
        b.kopruUygulamaMuzik.setOnClickListener { startActivity(Intent(this, BilekMuzikActivity::class.java)) }

        b.kopruSaglikUyku.setOnClickListener { startActivity(Intent(this, SaglikActivity::class.java)) }
        // Rota da kadran gibi aynı kurulum ekranından gider
        b.kopruRota.setOnClickListener {
            bagliyken {
                if (HuaweiDeviceStateManager.get(saat()!!).supportsRouteUpload()) kadranSec.launch(arrayOf("*/*"))
                else Toast.makeText(this, R.string.kopru_rota_yok, Toast.LENGTH_LONG).show()
            }
        }
        b.kopruYedekAl.setOnClickListener { yedekAl.launch("saat-koprusu-${LocalDate.now()}.zip") }
        b.kopruYedekDon.setOnClickListener { yedekDon.launch(arrayOf("application/zip", "application/octet-stream")) }

        b.kopruDeneme.setOnClickListener { denemeGonder() }
        b.kopruKadran.setOnClickListener { bagliyken { kadranSec.launch(arrayOf("*/*")) } }
        b.kopruKadranlar.setOnClickListener { startActivity(Intent(this, KadranlarActivity::class.java)) }
        b.kopruKadranSerit.adapter = kadranSerit
        b.kopruAlarm.setOnClickListener { saat()?.let { ekranAc(ConfigureAlarms::class.java, it) } }
        b.kopruKisiler.setOnClickListener { saat()?.let { ekranAc(ConfigureContacts::class.java, it) } }
        b.kopruSaglik.setOnClickListener {
            saat()?.let { ekranAc(ActivityChartsActivity::class.java, it) }
        }
        b.kopruSaatAyar.setOnClickListener { saat()?.let { DeviceSettingsActivity.start(this, it) } }
        b.kopruHepsi.setOnClickListener { startActivity(Intent(this, ControlCenterv2::class.java)) }
        b.kopruAltBilgi.text = getString(R.string.kopru_alt_bilgi, BuildConfig.VERSION_NAME)
    }

    override fun onStart() {
        super.onStart()
        val suzgec = IntentFilter().apply {
            addAction(GBDevice.ACTION_DEVICE_CHANGED)
            addAction(DeviceManager.ACTION_DEVICES_CHANGED)
            addAction(GBApplication.ACTION_NEW_DATA)
            addAction(Kadranlar.ACTION_GELDI)
        }
        LocalBroadcastManager.getInstance(this).registerReceiver(dinleyici, suzgec)
    }

    override fun onResume() {
        super.onResume()
        yenile()
        saglikYenile()
        seritYenile()
        if (!Kadranlar.taze) Kadranlar.iste()
        HavaDurumu.yenile { runOnUiThread { if (!isDestroyed) havaYenile() } }
        havaYenile()
        val simdi = SystemClock.elapsedRealtime()
        if (saat()?.isInitialized == true && simdi - sonEsitleme > ESITLEME_ARALIGI_MS) {
            sonEsitleme = simdi
            Kopru.esitle()
        }
    }

    override fun onStop() {
        LocalBroadcastManager.getInstance(this).unregisterReceiver(dinleyici)
        super.onStop()
    }

    override fun onDestroy() {
        isci.shutdown()
        super.onDestroy()
    }

    override fun onRestoreInstanceState(eski: Bundle) {
        super.onRestoreInstanceState(eski)
        sekme(b.kopruSekmeler.selectedItemId)
    }

    private fun seritYenile() {
        kadranSerit.yenile(b.root)
        b.kopruKadranSerit.isVisible = kadranSerit.itemCount > 0
    }

    private fun sekme(id: Int) {
        b.kopruSayfaBugun.isVisible = id == R.id.kopruSekmeBugun
        b.kopruSayfaBildirim.isVisible = id == R.id.kopruSekmeBildirim
        b.kopruSayfaUygulama.isVisible = id == R.id.kopruSekmeUygulama
        b.kopruSayfaSaat.isVisible = id == R.id.kopruSekmeSaat
    }

    private fun ekranAc(ekran: Class<*>?, s: GBDevice) {
        if (ekran != null) startActivity(Intent(this, ekran).putExtra(GBDevice.EXTRA_DEVICE, s))
    }

    private fun saat(): GBDevice? {
        val hepsi = GBApplication.app().deviceManager.devices
        return hepsi.firstOrNull { it.isInitialized } ?: hepsi.firstOrNull()
    }

    private fun baglanDugmesi() {
        val s = saat()
        when {
            s == null -> saatEkle()
            s.isConnected || s.isConnecting -> GBApplication.deviceService(s).disconnect()
            !PermissionsUtils.checkPermission(this, Manifest.permission.BLUETOOTH_CONNECT) -> btIste()
            @Suppress("DEPRECATION") BluetoothAdapter.getDefaultAdapter()?.isEnabled != true ->
                ac(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
            else -> GBApplication.deviceService(s).connect()
        }
    }

    private fun saatEkle() = startActivity(Intent(this, DiscoveryRequirementsActivity::class.java))

    private fun btIste() = izinIste.launch(arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT))

    private fun bagliyken(is_: () -> Unit) {
        if (saat()?.isInitialized == true) is_() else Toast.makeText(this, R.string.kopru_once_baglan, Toast.LENGTH_SHORT).show()
    }

    private fun yenile() {
        if (isDestroyed) return
        val s = saat()
        val hazir = s?.isInitialized == true
        val ugrasiyor = s != null && !hazir && (s.isConnecting || s.isInitializing || s.isConnected)
        if (!hazir) caliyor = false

        b.kopruSaatAdi.text = s?.aliasOrName ?: getString(R.string.kopru_adim_saat_alt)
        b.kopruDurum.setText(
            when {
                s == null -> R.string.kopru_saat_yok
                hazir -> R.string.kopru_bagli
                ugrasiyor -> R.string.kopru_baglaniyor
                else -> R.string.kopru_bagli_degil
            }
        )
        kadranCiz()
        b.kopruEsitle.isVisible = hazir
        b.kopruEsitle.isEnabled = s?.isBusy != true
        sonKayitYaz()
        b.kopruBaglan.setText(
            when {
                s == null -> R.string.kopru_adim_saat
                hazir || ugrasiyor -> R.string.kopru_kes
                else -> R.string.kopru_baglan
            }
        )
        b.kopruCaldir.isVisible = hazir
        b.kopruCaldir.setText(if (caliyor) R.string.kopru_caldir_dur else R.string.kopru_caldir)

        for (d in listOf(b.kopruSaglik, b.kopruSaatAyar)) etkin(d, s != null)
        b.kopruSabahSaatAlt.text = SabahOzeti.saat().format(saatBicimi)
        etkin(b.kopruSabahSaat, b.kopruSabah.isChecked)
        for (d in listOf(b.kopruDeneme, b.kopruKadran, b.kopruAlarm, b.kopruKisiler, b.kopruSabahDene, b.kopruCevaplar, b.kopruYolDene, b.kopruRota)) etkin(d, hazir)
        b.kopruYolEkran.isVisible = hazir && b.kopruYol.isChecked
        if (s != null) b.kopruYolEkran.setText(if (YolTarifi.ekranVar(s)) R.string.kopru_yol_ekran_var else R.string.kopru_yol_ekran_yok)
        pilUyarisi(s)
        takvimYenile(s)
        b.kopruCevaplarAlt.text = s?.let { Kopru.hazirCevaplar(it).joinToString(" · ") }.orEmpty()

        etkin(b.kopruKodGizle, b.kopruSms.isChecked)
        b.kopruEngelliListe.text = ayarlar.getString(Kopru.AYAR_ENGELLI, "").orEmpty().ifBlank { getString(R.string.kopru_engelli_bos) }
        b.kopruSiteAlt.text = Kopru.site() ?: getString(R.string.kopru_site_bos)
        val (giden, atlanan) = Kopru.sayac()
        b.kopruSayac.text = getString(R.string.kopru_sayac, giden, atlanan)
        adimlariYenile()
    }

    // ---- Günün özeti ----

    private var ozet: Saglik.Ozet? = null

    private fun saglikYenile() {
        val s = saat() ?: return
        if (isci.isShutdown) return
        isci.execute {
            val yeni = Saglik.oku(s) ?: return@execute
            runOnUiThread { if (!isDestroyed) { ozet = yeni; ozetYaz(yeni) } }
        }
    }

    private fun kadranCiz() {
        val s = saat()
        b.kopruKadranGorunumu.ayarla(ozet?.adim ?: 0, ozet?.hedef ?: ActivityUser().stepsGoal, s?.getBatteryLevel(0) ?: -1, s?.isInitialized == true)
    }

    private fun ozetYaz(o: Saglik.Ozet) {
        kadranCiz()
        b.kopruNabiz.text = if (o.nabiz > 0) o.nabiz.toString() else YOK
        b.kopruNabizAlt.text = if (o.nabiz > 0) getString(R.string.kopru_nabiz_an, saatYaz(o.nabizAni)) else getString(R.string.kopru_nabiz)
        b.kopruUyku.text = if (o.uykuDk > 0) getString(R.string.kopru_uyku_deger, o.uykuDk / 60, o.uykuDk % 60) else YOK
        b.kopruKalori.text = if (o.kalori > 0) o.kalori.toString() else YOK
        enerjiYaz(o.enerji)
        sonKayitYaz()
    }

    private fun enerjiYaz(e: Enerji.Sonuc?) {
        b.kopruEnerjiPuan.text = e?.puan?.toString() ?: YOK
        b.kopruEnerjiCubuk.isVisible = e != null
        b.kopruEnerjiDuzey.isVisible = e != null
        if (e == null) {
            b.kopruEnerjiNeden.setText(R.string.kopru_enerji_yok)
            return
        }
        b.kopruEnerjiCubuk.progress = e.puan
        b.kopruEnerjiDuzey.setText(
            when { e.puan >= 75 -> R.string.kopru_enerji_yuksek; e.puan >= 50 -> R.string.kopru_enerji_iyi; e.puan >= 25 -> R.string.kopru_enerji_azaliyor; else -> R.string.kopru_enerji_dusuk }
        )
        val g = e.girdi
        b.kopruEnerjiNeden.text = listOfNotNull(
            getString(R.string.kopru_enerji_sabah, e.baslangic),
            getString(R.string.kopru_enerji_uyku, g.uykuDk / 60, g.uykuDk % 60),
            when {
                g.geceNabzi <= 0 -> null
                g.olaganNabiz > 0 -> getString(R.string.kopru_enerji_nabiz, g.geceNabzi, g.olaganNabiz)
                else -> getString(R.string.kopru_enerji_nabiz_ilk, g.geceNabzi)
            },
            getString(R.string.kopru_enerji_adim, g.adim),
            g.yogunDk.takeIf { it > 0 }?.let { getString(R.string.kopru_enerji_yogun, it) }
        ).joinToString("\n")
    }

    private fun sonKayitYaz() {
        val kayit = ozet?.sonKayit ?: 0L
        b.kopruSonKayit.text = when {
            saat()?.isBusy == true -> getString(R.string.kopru_esitleniyor)
            kayit > 0 -> getString(R.string.kopru_son_kayit, saatYaz(kayit))
            else -> getString(R.string.kopru_kayit_yok)
        }
    }

    private fun saatYaz(ms: Long): String = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(saatBicimi)

    // ---- Hava durumu ----

    private fun havaYenile() {
        b.kopruHavaKart.isVisible = HavaDurumu.acik()
        val h = HavaDurumu.guncel()
        b.kopruHavaVar.isVisible = h != null
        b.kopruHavaNot.isVisible = h != null
        b.kopruHavaYok.isVisible = h == null
        val eklentiVar = HavaDurumu.eklentiVar(this)
        b.kopruHavaVar.isClickable = eklentiVar
        if (h == null) {
            b.kopruHavaYokMetin.setText(
                when {
                    !eklentiVar -> R.string.kopru_hava_yok_uygulama
                    Weather.getWeatherSpec() != null -> R.string.kopru_hava_eski
                    else -> R.string.kopru_hava_yok
                }
            )
            b.kopruHavaAc.isVisible = eklentiVar
            return
        }
        b.kopruHavaSimge.setImageResource(simge(h.currentConditionCode))
        b.kopruHavaDerece.text = getString(R.string.kopru_derece, HavaDurumu.celsius(h.currentTemp))
        b.kopruHavaDurum.text = h.currentCondition
        b.kopruHavaSehir.text =
            getString(R.string.kopru_hava_sehir, h.location.orEmpty(), HavaDurumu.celsius(h.todayMaxTemp), HavaDurumu.celsius(h.todayMinTemp))
        b.kopruHavaNot.text = getString(R.string.kopru_hava_not, saatYaz(h.timestamp * 1000L))
        b.kopruHavaGunler.removeAllViews()
        val gunAdi = DateTimeFormatter.ofPattern("EEE", Locale.forLanguageTag(getString(R.string.kopru_dil)))
        h.forecasts.filterNotNull().take(4).forEachIndexed { i, g ->
            val satir = ItemKopruGunBinding.inflate(layoutInflater, b.kopruHavaGunler, true)
            satir.gunAdi.text = LocalDate.now().plusDays(i + 1L).format(gunAdi)
            satir.gunSimge.setImageResource(simge(g.conditionCode))
            satir.gunDerece.text = getString(R.string.kopru_gun_derece, HavaDurumu.celsius(g.maxTemp), HavaDurumu.celsius(g.minTemp))
        }
    }

    private fun simge(kod: Int): Int = when (HavaDurumu.tur(kod)) {
        HavaDurumu.Tur.GUNES -> R.drawable.kopru_hava_gunes
        HavaDurumu.Tur.PARCALI -> R.drawable.kopru_hava_parcali
        HavaDurumu.Tur.SIS -> R.drawable.kopru_hava_sis
        HavaDurumu.Tur.YAGMUR -> R.drawable.kopru_hava_yagmur
        HavaDurumu.Tur.KAR -> R.drawable.kopru_hava_kar
        HavaDurumu.Tur.FIRTINA -> R.drawable.kopru_hava_firtina
        HavaDurumu.Tur.BULUT, HavaDurumu.Tur.BILINMIYOR -> R.drawable.kopru_hava_bulut
    }

    private fun sehirSor() =
        yaziSor(R.string.kopru_sehir, "", getString(R.string.kopru_sehir_ipucu), R.string.kopru_sehir_ara) { yazi ->
            if (yazi.isBlank()) return@yaziSor
            HavaDurumu.sehirAra(this, yazi.trim()) { bulunan -> runOnUiThread { if (!isFinishing && !isDestroyed) sehirSectir(bulunan) } }
        }

    private fun sehirSectir(bulunan: List<HavaDurumu.Sehir>?) {
        if (bulunan.isNullOrEmpty()) {
            Toast.makeText(this, if (bulunan == null) R.string.kopru_sehir_hata else R.string.kopru_sehir_yok, Toast.LENGTH_LONG).show()
            return
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.kopru_sehir)
            .setItems(bulunan.map { getString(R.string.kopru_sehir_satir, it.ad, it.bolge) }.toTypedArray()) { _, i ->
                HavaDurumu.sehirSec(this, bulunan[i]) { runOnUiThread { if (!isDestroyed) havaYenile() } }
            }
            .setNegativeButton(R.string.kopru_vazgec, null)
            .show()
    }

    // ---- Sabah özeti, pil uyarısı, hazır cevaplar ----

    private fun sabahSaatiSec() {
        val secili = SabahOzeti.saat()
        val secici = MaterialTimePicker.Builder().setTimeFormat(TimeFormat.CLOCK_24H).setHour(secili.hour).setMinute(secili.minute)
            .setTitleText(R.string.kopru_sabah_saat).setPositiveButtonText(R.string.kopru_kaydet).setNegativeButtonText(R.string.kopru_vazgec).build()
        secici.addOnPositiveButtonClickListener {
            ayarlar.edit { putString(Kopru.AYAR_SABAH_SAAT, LocalTime.of(secici.hour, secici.minute).toString()) }
            SabahOzeti.kur(this)
            yenile()
        }
        secici.show(supportFragmentManager, "sabah")
    }

    private fun saatAyari(s: GBDevice): SharedPreferences = GBApplication.getDeviceSpecificSharedPrefs(s.address)

    private fun pilUyarisi(s: GBDevice?) {
        etkin(b.kopruPilUyari, s != null)
        b.kopruPilUyari.setOnCheckedChangeListener(null)
        b.kopruPilUyari.isChecked = s == null || saatAyari(s).getBoolean(PIL_UYARI, true)
        b.kopruPilUyari.setOnCheckedChangeListener { _, acik -> s?.let { saatAyari(it).edit { putBoolean(PIL_UYARI, acik) } } }
    }

    private fun takvimYenile(s: GBDevice?) {
        val izin = PermissionsUtils.checkPermission(this, Manifest.permission.READ_CALENDAR)
        etkin(b.kopruTakvim, s?.isInitialized == true)
        b.kopruTakvim.isSaveEnabled = false
        b.kopruTakvim.setOnCheckedChangeListener(null)
        b.kopruTakvim.isChecked = s != null && izin && saatAyari(s).getBoolean(DeviceSettingsPreferenceConst.PREF_SYNC_CALENDAR, false)
        b.kopruTakvim.setOnCheckedChangeListener { _, acik ->
            if (acik && !HuaweiDeviceStateManager.get(s!!).supportsCalendarEvents()) Toast.makeText(this, R.string.kopru_takvim_desteksiz, Toast.LENGTH_LONG).show()
            else if (acik && !izin) takvimIzni.launch(Manifest.permission.READ_CALENDAR)
            else takvimYaz(acik)
            yenile()
        }
    }

    private fun takvimYaz(acik: Boolean) {
        val s = saat()?.takeIf { it.isInitialized } ?: return
        saatAyari(s).edit { putBoolean(DeviceSettingsPreferenceConst.PREF_SYNC_CALENDAR, acik) }
        GBApplication.deviceService(s).onSendConfiguration(DeviceSettingsPreferenceConst.PREF_SYNC_CALENDAR)
        // Servis, takvimdeki değişiklikleri izlemeye izin gelince başlasın
        s.sendDeviceUpdateIntent(this)
    }

    private fun yedekEkrani(uri: Uri, is_: String) = startActivity(
        Intent(this, BackupRestoreProgressActivity::class.java).putExtra(BackupRestoreProgressActivity.EXTRA_URI, uri).putExtra(BackupRestoreProgressActivity.EXTRA_ACTION, is_)
    )

    private fun cevaplariDuzenle() {
        val s = saat() ?: return
        val enCok = s.deviceCoordinator.getCannedRepliesSlotCount(s).takeIf { it > 0 } ?: Kopru.EN_COK_CEVAP
        yaziSor(R.string.kopru_cevaplar, Kopru.hazirCevaplar(s).joinToString("\n"), getString(R.string.kopru_cevaplar_ipucu, enCok)) { yazi ->
            val yeni = yazi.lines().map(String::trim).filter(String::isNotEmpty).take(enCok)
            if (yeni.isEmpty()) {
                Toast.makeText(this, R.string.kopru_cevaplar_en_az, Toast.LENGTH_SHORT).show()
                return@yaziSor
            }
            saatAyari(s).edit { for (i in 1..Kopru.EN_COK_CEVAP) putString("canned_reply_$i", yeni.getOrNull(i - 1)) }
            Kopru.cevaplariGonder()
            Toast.makeText(this, R.string.kopru_cevaplar_gitti, Toast.LENGTH_SHORT).show()
            yenile()
        }
    }

    private fun etkin(v: View, acik: Boolean) {
        v.isEnabled = acik
        v.alpha = if (acik) 1f else 0.4f
    }

    // ---- Kurulum adımları: tamamlanan adım listeden düşer ----

    private fun adimlariYenile() {
        b.kopruAdimlar.removeAllViews()
        fun var_(izin: String) = PermissionsUtils.checkPermission(this, izin)

        if (!var_(Manifest.permission.BLUETOOTH_CONNECT) || !var_(Manifest.permission.BLUETOOTH_SCAN)) {
            adim(R.string.kopru_adim_bt, R.string.kopru_adim_bt_alt) { btIste() }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !var_(Manifest.permission.POST_NOTIFICATIONS)) {
            adim(R.string.kopru_adim_durum, R.string.kopru_adim_durum_alt) { izinIste.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS)) }
        }
        if (!var_(PermissionsUtils.CUSTOM_PERM_NOTIFICATION_LISTENER)) {
            adim(R.string.kopru_adim_bildirim, R.string.kopru_adim_bildirim_alt, bilgi = true) { bildirimErisimi() }
        }
        if (!var_(PermissionsUtils.CUSTOM_PERM_IGNORE_BATT_OPTIM)) {
            adim(R.string.kopru_adim_pil, R.string.kopru_adim_pil_alt) {
                PermissionsUtils.requestPermission(this, PermissionsUtils.CUSTOM_PERM_IGNORE_BATT_OPTIM)
            }
        }
        if (!AutoStartUtils.isAllowed(this)) {
            adim(R.string.kopru_adim_baslat, R.string.kopru_adim_baslat_alt) { AutoStartUtils.showRequestDialog(this) }
        }
        b.kopruKurulum.isVisible = b.kopruAdimlar.childCount > 0
    }

    private fun adim(baslik: Int, alt: Int, bilgi: Boolean = false, tikla: () -> Unit) {
        val satir = ItemKopruAdimBinding.inflate(layoutInflater, b.kopruAdimlar, true)
        satir.adimBaslik.setText(baslik)
        satir.adimAlt.setText(alt)
        satir.adimDugme.contentDescription = getString(baslik)
        satir.adimDugme.setOnClickListener { tikla() }
        satir.adimEk.isVisible = bilgi
        satir.adimEk.setOnClickListener { uygulamaBilgisi() }
    }

    private fun bildirimErisimi() {
        val bilesen = ComponentName(packageName, NotificationListener::class.java.name).flattenToString()
        if (!ac(Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, bilesen))) {
            ac(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
    }

    private fun uygulamaBilgisi() {
        ac(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:$packageName".toUri()))
    }

    private fun ac(niyet: Intent): Boolean = try {
        startActivity(niyet)
        true
    } catch (e: RuntimeException) {
        LOG.warn("{} açılamadı", niyet.action, e)
        false
    }

    // ---- Ayarlar ----

    private fun anahtar(d: MaterialSwitch, ayar: String, varsayilan: Boolean, sonra: (() -> Unit)? = null) {
        // Görünüm kimliği kullanılmadan önce değer ayardan okunur; Android'in eski durumu geri yüklemesi istenmez
        d.isSaveEnabled = false
        d.isChecked = ayarlar.getBoolean(ayar, varsayilan)
        d.setOnCheckedChangeListener { _, acik ->
            ayarlar.edit { putBoolean(ayar, acik) }
            sonra?.invoke()
            yenile()
        }
    }

    private fun engelliDuzenle() =
        yaziSor(R.string.kopru_engelli, ayarlar.getString(Kopru.AYAR_ENGELLI, "").orEmpty(), getString(R.string.kopru_engelli_ipucu)) { yazi ->
            ayarlar.edit { putString(Kopru.AYAR_ENGELLI, yazi.trim()) }
            yenile()
        }

    private fun siteDuzenle() =
        yaziSor(R.string.kopru_site, Kopru.site().orEmpty(), getString(R.string.kopru_site_ipucu), tur = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI) { yazi ->
            val adres = SiteKurallari.adres(yazi)
            if (yazi.isNotBlank() && adres == null) {
                Toast.makeText(this, R.string.kopru_site_hatali, Toast.LENGTH_LONG).show()
                return@yaziSor
            }
            ayarlar.edit { putString(Kopru.AYAR_SITE, adres) }
            // "Bitti" ve "Ertele" yanıtları saatin listesine eklensin ya da listeden çıksın
            Kopru.cevaplariGonder()
            yenile()
        }

    private fun yaziSor(baslik: Int, eski: String, aciklama: String, dugme: Int = R.string.kopru_kaydet, tur: Int? = null, kaydet: (String) -> Unit) {
        val kutu = EditText(this).apply {
            tur?.let { inputType = it }
            setText(eski)
            setSelection(text.length)
        }
        val bosluk = (24 * resources.displayMetrics.density).toInt()
        val cerceve = FrameLayout(this).apply {
            setPadding(bosluk, bosluk / 3, bosluk, 0)
            addView(kutu, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(baslik)
            .setMessage(aciklama)
            .setView(cerceve)
            .setPositiveButton(dugme) { _, _ -> kaydet(kutu.text.toString()) }
            .setNegativeButton(R.string.kopru_vazgec, null)
            .show()
    }

    private fun denemeGonder() = bagliyken {
        val spec = NotificationSpec().apply {
            type = NotificationType.GENERIC_SMS
            sourceAppId = packageName
            sourceName = getString(R.string.app_name)
            title = getString(R.string.kopru_deneme_baslik)
            body = getString(R.string.kopru_deneme_metin)
        }
        GBApplication.deviceService(saat()!!).onNotification(spec)
        Toast.makeText(this, R.string.kopru_deneme_gitti, Toast.LENGTH_SHORT).show()
    }

    companion object {
        private val LOG = LoggerFactory.getLogger(KopruActivity::class.java)
        private const val YOK = "–"
        private const val ESITLEME_ARALIGI_MS = 15 * 60_000L
        private const val PIL_UYARI = DeviceSettingsPreferenceConst.PREF_BATTERY_NOTIFY_LOW_ENABLED + "0"
        private var sonEsitleme = -ESITLEME_ARALIGI_MS
    }
}
