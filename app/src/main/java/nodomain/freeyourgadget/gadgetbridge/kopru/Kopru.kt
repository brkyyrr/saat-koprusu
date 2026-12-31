package nodomain.freeyourgadget.gadgetbridge.kopru

import android.app.ActivityOptions
import android.app.Notification
import android.app.PendingIntent
import android.app.Person
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import androidx.core.content.edit
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import nodomain.freeyourgadget.gadgetbridge.BuildConfig
import nodomain.freeyourgadget.gadgetbridge.GBApplication
import nodomain.freeyourgadget.gadgetbridge.R
import nodomain.freeyourgadget.gadgetbridge.activities.devicesettings.DeviceSettingsPreferenceConst
import nodomain.freeyourgadget.gadgetbridge.devices.huawei.HuaweiConstants
import nodomain.freeyourgadget.gadgetbridge.impl.GBDevice
import nodomain.freeyourgadget.gadgetbridge.kopru.KopruKurallari.Kaynak
import nodomain.freeyourgadget.gadgetbridge.model.CallSpec
import nodomain.freeyourgadget.gadgetbridge.model.CannedMessagesSpec
import nodomain.freeyourgadget.gadgetbridge.model.NotificationSpec
import nodomain.freeyourgadget.gadgetbridge.model.NotificationType
import nodomain.freeyourgadget.gadgetbridge.model.RecordedDataTypes
import nodomain.freeyourgadget.gadgetbridge.util.GBPrefs
import org.slf4j.LoggerFactory
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicInteger

/** Saat Köprüsü sürümünün çalışma zamanı: bildirim kapısı, aramalar, sayaç ve varsayılan ayarlar. */
object Kopru {
    private val LOG = LoggerFactory.getLogger(Kopru::class.java)

    const val AYAR_WHATSAPP = "kopru_whatsapp"
    const val AYAR_SMS = "kopru_sms"
    const val AYAR_ARAMA = "kopru_arama"
    const val AYAR_KOD_GIZLE = "kopru_kod_gizle"
    const val AYAR_ENGELLI = "kopru_engelli_gondericiler"
    const val AYAR_MUZIK = "kopru_muzik"
    const val AYAR_HAVA = "kopru_hava"
    const val AYAR_SITE = "kopru_site"
    const val AYAR_YOL = "kopru_yol"
    const val AYAR_SABAH = "kopru_sabah"
    const val AYAR_SABAH_SAAT = "kopru_sabah_saat"
    const val AYAR_HAFTA = "kopru_hafta"
    const val AYAR_EKRAN_ACIKKEN = "notifications_generic_whenscreenon"
    const val AYAR_RAHATSIZ_ETME = "notification_filter"
    private const val KURULDU = "kopru_kuruldu"
    private const val SAYAC_GUN = "kopru_sayac_gun"
    private const val SAYAC_GIDEN = "kopru_sayac_giden"
    private const val SAYAC_ATLANAN = "kopru_sayac_atlanan"

    private val KAPAT_TURLERI = setOf(NotificationSpec.Action.TYPE_SYNTHETIC_DISMISS, NotificationSpec.Action.TYPE_SYNTHETIC_DISMISS_ALL)
    private const val SAYAC_YAZMA_ARALIGI_MS = 30_000L
    private const val YENIDEN_BAGLAN_ARALIGI_MS = 60_000L
    private const val HAVA_ARALIGI_MS = 30 * 60_000L
    /** Bağlantı kurulunca saatin kendi ilk işlerini bitirmesi için beklenen süre */
    private const val BAGLANTI_SONRASI_MS = 15_000L
    private const val PIL_UYARI_ESIGI = 20

    @JvmStatic
    val acik: Boolean get() = BuildConfig.KOPRU

    private val ayarlar: SharedPreferences get() = GBApplication.getPrefs().preferences

    private fun kaynakAcik(kaynak: Kaynak): Boolean = ayarlar.getBoolean(
        when (kaynak) {
            Kaynak.WHATSAPP -> AYAR_WHATSAPP
            Kaynak.SMS -> AYAR_SMS
            Kaynak.ARAMA -> AYAR_ARAMA
            Kaynak.YOL -> AYAR_YOL
        }, kaynak != Kaynak.YOL
    )

    /** Hatırlatmaları saate giden site; yazılmadıysa null ve tarayıcı bildirimleri hiç geçmez. */
    fun site(): String? = SiteKurallari.adres(ayarlar.getString(AYAR_SITE, null))

    /** Yalnız paket adına, tarayıcıda bir de sitenin adresini taşıyan etikete bakar; bildirimin içeriğine dokunmaz. */
    @JvmStatic
    @JvmOverloads
    fun izinli(paket: String?, etiket: String? = null): Boolean = KopruKurallari.kaynak(paket)?.let(::kaynakAcik)
        ?: (SiteKurallari.paket(paket) && SiteKurallari.siteden(etiket, site()))

    /** Kapı: false dönerse bildirim hiçbir alanı okunmadan bırakılır. */
    @JvmStatic
    @JvmOverloads
    fun kapi(paket: String?, etiket: String? = null): Boolean {
        val gecer = izinli(paket, etiket)
        if (!gecer) say(atlanan)
        return gecer
    }

    @JvmStatic
    fun muzikAcik(): Boolean = !acik || ayarlar.getBoolean(AYAR_MUZIK, false)

    /** İçerik kuralları. false dönerse bildirim saate gitmez. Kod gizleme metni yerinde değiştirir. */
    @JvmStatic
    fun icerik(spec: NotificationSpec): Boolean {
        if (SiteKurallari.paket(spec.sourceAppId)) return siteIcerigi(spec)
        val kaynak = KopruKurallari.kaynak(spec.sourceAppId) ?: return false
        if (kaynak == Kaynak.YOL) return false
        if (kaynak == Kaynak.SMS) {
            // Sohbet türü seçilir: "SMS" türünde saat, cevabı telefon numarasıyla ister; bizde numara yok
            spec.type = NotificationType.GOOGLE_MESSENGER
            val engelliler = KopruKurallari.gondericiListesi(ayarlar.getString(AYAR_ENGELLI, ""))
            if (KopruKurallari.gondericiEngelli(spec.title, engelliler)) {
                say(atlanan)
                return false
            }
            if (ayarlar.getBoolean(AYAR_KOD_GIZLE, true) &&
                (KopruKurallari.kodIceriyor(spec.body) || KopruKurallari.kodIceriyor(spec.title))
            ) {
                spec.body = GBApplication.getContext().getString(R.string.kopru_kod_gizlendi)
                // "Kodu kopyala: 123456" gibi düğme yazıları da kodu taşıyabilir
                spec.attachedActions?.clear()
                spec.picturePath = null
            }
        }
        // Android 15 ve üstü, kod içeren bildirimleri dinleyicilere başlıksız ve metinsiz verir
        if (spec.title.isNullOrBlank()) spec.title = if (kaynak == Kaynak.WHATSAPP) "WhatsApp" else "SMS"
        // Saatte yalnız yanıtla ve kapat kalır; "telefonda aç" ve "uygulamayı sustur" burada yanlışlıkla basmaya açık
        spec.attachedActions?.removeAll { it == null || !(it.isReply || it.type in KAPAT_TURLERI) || it.title.isNullOrBlank() }
        say(giden)
        return true
    }

    // ---- Yol tarifi ----

    /** Haritalar'ın bildirimiyse işler ve true döner. Yol tarifi olmayan Haritalar bildirimi de burada biter, saate gitmez. */
    @JvmStatic
    fun yol(sbn: StatusBarNotification): Boolean {
        if (KopruKurallari.kaynak(sbn.packageName) != Kaynak.YOL) return false
        if (YolTarifi.geldi(sbn)) say(giden)
        return true
    }

    // ---- Site hatırlatmaları (örneğin Defter) ----

    private const val EN_COK_SITE = 30
    /** Saate giden hatırlatmanın yanıt düğmesi -> bildirimdeki gerçek düğmeler */
    private val siteDugmeleri = object : LinkedHashMap<Int, List<NotificationSpec.Action>>() {
        override fun removeEldestEntry(eski: Map.Entry<Int, List<NotificationSpec.Action>>) = size > EN_COK_SITE
    }

    /** Saat düğme göstermez, yalnız yanıt verebilir. Bu yüzden "Bitti" ve "Ertele" hazır yanıtları düğmelere çevrilir. */
    private fun siteIcerigi(spec: NotificationSpec): Boolean {
        if (site() == null) return false
        spec.type = NotificationType.GOOGLE_MESSENGER
        if (spec.title.isNullOrBlank()) spec.title = site()
        val hepsi = spec.attachedActions.orEmpty().filterNotNull()
        val dugmeler = hepsi.filter { it.type == NotificationSpec.Action.TYPE_CUSTOM_SIMPLE || it.type == NotificationSpec.Action.TYPE_WEARABLE_SIMPLE }
        val yeni = ArrayList(hepsi.filter { it.type == NotificationSpec.Action.TYPE_SYNTHETIC_DISMISS })
        if (dugmeler.isNotEmpty()) {
            synchronized(siteDugmeleri) { siteDugmeleri[dugmeler[0].handle.toInt()] = dugmeler }
            yeni.add(NotificationSpec.Action(NotificationSpec.Action.TYPE_CUSTOM_REPLY, dugmeler[0].handle, GBApplication.getContext().getString(R.string.kopru_site_yanitla)))
        }
        spec.attachedActions = yeni
        say(giden)
        return true
    }

    /** Saatten gelen yanıtın basacağı düğme. Yanıt hiçbir düğmeye uymuyorsa -1 döner, saate kısa bir açıklama gider. */
    @JvmStatic
    fun siteDugmesi(tutamak: Int, cevap: String?): Int {
        val dugmeler = synchronized(siteDugmeleri) { siteDugmeleri[tutamak] } ?: return tutamak
        val sira = SiteKurallari.dugme(dugmeler.map { it.title.orEmpty() }, cevap)
        if (sira >= 0) return dugmeler[sira].handle.toInt()
        val c = GBApplication.getContext()
        saateYaz(c.getString(R.string.kopru_site_anlasilmadi), c.getString(R.string.kopru_site_anlasilmadi_alt))
        return -1
    }

    /** Uygulamanın kendi kısa bildirimi; saat titrer. Saat bağlı değilse bir şey yapmaz. */
    fun saateYaz(baslik: String, metin: String): Int? {
        val saat = bagliSaat() ?: return null
        val c = GBApplication.getContext()
        val spec = NotificationSpec().apply {
            type = NotificationType.GENERIC_SMS
            sourceAppId = c.packageName
            sourceName = c.getString(R.string.app_name)
            title = baslik
            body = metin
        }
        GBApplication.deviceService(saat).onNotification(spec)
        return spec.id
    }

    // ---- Aramalar ----

    private val izleyici = AramaIzleyici()
    @Volatile private var cevapla: PendingIntent? = null
    @Volatile private var kapat: PendingIntent? = null

    /** Bildirim bir arama bildirimiyse işler ve true döner; o zaman ayrıca bildirim olarak gönderilmez. */
    @JvmStatic
    fun arama(sbn: StatusBarNotification, rahatsizEtme: Boolean): Boolean {
        val bildirim = sbn.notification
        val kaynak = KopruKurallari.kaynak(sbn.packageName) ?: return false
        val cagriTuru = bildirim.extras.getInt("android.callType", 0)
        val aramaMi = bildirim.category == Notification.CATEGORY_CALL
        if (cagriTuru == 0 && !aramaMi) return false
        if (!kaynakAcik(Kaynak.ARAMA)) return true

        val dugmeler = bildirim.actions.orEmpty()
        val hal = AramaIzleyici.halBul(cagriTuru, aramaMi, dugmeler.map { it.title })
        if (hal == AramaIzleyici.Hal.DIGER) return true

        // Düğmeler her yenilemede tazelenir: arama açılınca "reddet" yerini "kapat"a bırakır.
        cevapla = niyet(bildirim, "android.answerIntent") ?: dugmeler.firstOrNull { AramaIzleyici.cevapDugmesi(it.title) }?.actionIntent
        kapat = niyet(bildirim, if (hal == AramaIzleyici.Hal.CALIYOR) "android.declineIntent" else "android.hangUpIntent")
            ?: dugmeler.firstOrNull { AramaIzleyici.kapatDugmesi(it.title) }?.actionIntent

        when (izleyici.bildirim(sbn.key, hal)) {
            AramaIzleyici.Olay.GELEN -> {
                if (rahatsizEtme && ayarlar.getBoolean(AYAR_RAHATSIZ_ETME, true)) {
                    izleyici.sifirla()
                    return true
                }
                val ad = arayan(bildirim)
                gonder(CallSpec().apply {
                    command = CallSpec.CALL_INCOMING
                    name = ad
                    number = ad
                    if (kaynak == Kaynak.WHATSAPP) {
                        isVoip = true
                        sourceAppId = sbn.packageName
                        sourceName = "WhatsApp"
                        key = sbn.key
                        channelId = bildirim.channelId
                        category = bildirim.category
                    }
                })
                say(giden)
            }

            AramaIzleyici.Olay.BASLADI -> gonder(CallSpec().apply { command = CallSpec.CALL_START })
            else -> Unit
        }
        return true
    }

    @JvmStatic
    fun kalkti(sbn: StatusBarNotification) {
        if (KopruKurallari.kaynak(sbn.packageName) == Kaynak.YOL && sbn.isOngoing) YolTarifi.bitti()
        if (izleyici.kalkti(sbn.key) == AramaIzleyici.Olay.BITTI) {
            cevapla = null
            kapat = null
            gonder(CallSpec().apply { command = CallSpec.CALL_END })
        }
    }

    /** Saatteki cevapla / reddet düğmesi. Arama izni istemez, telefondaki bildirimin düğmesine basar. */
    @JvmStatic
    fun aramaDugmesi(cevap: Boolean) {
        val niyet = if (cevap) cevapla else kapat
        if (niyet == null) {
            LOG.warn("Arama düğmesi bulunamadı (cevap={})", cevap)
            return
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                @Suppress("DEPRECATION")
                val secenek = ActivityOptions.makeBasic()
                    .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
                niyet.send(secenek.toBundle())
            } else {
                niyet.send()
            }
        } catch (e: PendingIntent.CanceledException) {
            LOG.warn("Arama düğmesi artık geçerli değil", e)
        }
    }

    private fun gonder(spec: CallSpec) = GBApplication.deviceService().onSetCallState(spec)

    @Suppress("DEPRECATION")
    private fun niyet(bildirim: Notification, ad: String): PendingIntent? = bildirim.extras.getParcelable(ad) as? PendingIntent

    @Suppress("DEPRECATION")
    private fun arayan(bildirim: Notification): String {
        val kisi = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            (bildirim.extras.getParcelable("android.callPerson") as? Person)?.name
        } else null
        val ad = kisi ?: bildirim.extras.getCharSequence(NotificationCompat.EXTRA_TITLE)
        return ad?.toString()?.replace(Regex("[\\p{C}&&\\S]"), "")?.trim()?.takeIf { it.isNotEmpty() }
            ?: GBApplication.getContext().getString(R.string.kopru_bilinmeyen_arayan)
    }

    // ---- Sayaç: yalnız adet tutulur, hangi uygulama olduğu yazılmaz ----

    private val giden = AtomicInteger()
    private val atlanan = AtomicInteger()
    private var gun: String? = null
    private var sonYazma = 0L

    private fun say(sayac: AtomicInteger) = synchronized(this) {
        gunuHazirla()
        sayac.incrementAndGet()
        val simdi = SystemClock.elapsedRealtime()
        if (simdi - sonYazma > SAYAC_YAZMA_ARALIGI_MS) {
            sonYazma = simdi
            sayaciYaz()
        }
    }

    private fun gunuHazirla() {
        val bugun = LocalDate.now().toString()
        if (gun == bugun) return
        val kayitli = gun == null && ayarlar.getString(SAYAC_GUN, null) == bugun
        giden.set(if (kayitli) ayarlar.getInt(SAYAC_GIDEN, 0) else 0)
        atlanan.set(if (kayitli) ayarlar.getInt(SAYAC_ATLANAN, 0) else 0)
        gun = bugun
    }

    private fun sayaciYaz() = ayarlar.edit {
        putString(SAYAC_GUN, gun)
        putInt(SAYAC_GIDEN, giden.get())
        putInt(SAYAC_ATLANAN, atlanan.get())
    }

    /** Bugün (saate giden, okunmadan atlanan) */
    fun sayac(): Pair<Int, Int> = synchronized(this) {
        gunuHazirla()
        sayaciYaz()
        giden.get() to atlanan.get()
    }

    // ---- Bağlantı ve ilk kurulum ----

    @JvmStatic
    fun bagliSaat(): GBDevice? = GBApplication.app().deviceManager?.devices?.firstOrNull { it.isInitialized }

    /** Google takvimlerinin adı çoğunlukla e-posta adresidir; adres saate gönderilmez. */
    @JvmStatic
    fun takvimAdi(ad: String?): String = if (!acik) ad.orEmpty() else ad?.takeUnless { '@' in it } ?: GBApplication.getContext().getString(R.string.kopru_takvim)

    /** Saatteki uyku, nabız ve adım kayıtlarını telefona alır. */
    fun esitle() {
        bagliSaat()?.let { GBApplication.deviceService(it).onFetchRecordedData(RecordedDataTypes.TYPE_SYNC) }
    }

    private val sira = Handler(Looper.getMainLooper())
    private var bagliydi = false

    /** Uygulama süreci başlarken bir kez: hava durumunu ve sabah özetini bağlantıya bağlar. */
    @JvmStatic
    fun baslat(baglam: Context) {
        if (!acik) return
        LocalBroadcastManager.getInstance(baglam).registerReceiver(object : BroadcastReceiver() {
            override fun onReceive(c: Context, niyet: Intent) {
                val bagli = bagliSaat() != null
                if (bagli && !bagliydi) sira.postDelayed({ HavaDurumu.yenile(zorla = true); SabahOzeti.gerekirseGonder(); Haftalik.gerekirseGonder() }, BAGLANTI_SONRASI_MS)
                if (!bagli) Kadranlar.taze = false
                bagliydi = bagli
            }
        }, IntentFilter(GBDevice.ACTION_DEVICE_CHANGED))
        sira.postDelayed(object : Runnable {
            override fun run() {
                HavaDurumu.yenile()
                sira.postDelayed(this, HAVA_ARALIGI_MS)
            }
        }, HAVA_ARALIGI_MS)
        SabahOzeti.kur(baglam)
        Haftalik.kur(baglam)
        Hatirlatma.kontrol(baglam)
    }

    private var sonBaglanma = -YENIDEN_BAGLAN_ARALIGI_MS

    /** Sistem arka plan servisini kapattıysa, izinli bir bildirim gelince saate yeniden bağlanmayı dener. */
    @JvmStatic
    fun servisiUyandir() {
        val simdi = SystemClock.elapsedRealtime()
        synchronized(this) {
            if (simdi - sonBaglanma < YENIDEN_BAGLAN_ARALIGI_MS) return
            sonBaglanma = simdi
        }
        val yonetici = GBApplication.app().deviceManager ?: return
        for (saat in yonetici.devices) {
            if (GBApplication.getPrefs().getAutoReconnect(saat)) {
                LOG.info("Servis kapalı, saate yeniden bağlanılıyor")
                GBApplication.deviceService(saat).connect()
            }
        }
    }

    const val EN_COK_CEVAP = 10
    private val ESKI_CEVAPLAR = listOf("OK", "Yes", "No")

    /** WhatsApp ve SMS'e saatten verilecek kısa cevaplar. Hiç yazılmadıysa ya da eski sürümün İngilizceleri duruyorsa Türkçe örnekler. */
    @JvmStatic
    fun hazirCevaplar(saat: GBDevice): List<String> {
        val yazili = yaziliCevaplar(saat).let { if (it.isEmpty() || it == ESKI_CEVAPLAR) GBApplication.getContext().getString(R.string.kopru_cevaplar_ornek).lines() else it }
        // Hatırlatmayı saatten bitirmek ve ertelemek için gereken yanıtlar listede hep bulunur
        val gerekli = (Hatirlatma.cevaplar() + if (site() == null) emptyList() else GBApplication.getContext().getString(R.string.kopru_site_cevaplar).lines()).distinct()
        if (gerekli.isEmpty()) return yazili
        return gerekli + yazili.filterNot { y -> gerekli.any { it.equals(y, ignoreCase = true) } }.take(EN_COK_CEVAP - gerekli.size)
    }

    /** Gerekli yanıtlar değişince saatteki liste de yenilenir; bağlı değilse sonraki bağlantıda gider. */
    fun cevaplariGonder() {
        val saat = bagliSaat() ?: return
        GBApplication.deviceService(saat).onSetCannedMessages(CannedMessagesSpec(CannedMessagesSpec.TYPE_GENERIC, hazirCevaplar(saat).toTypedArray()))
    }

    @JvmStatic
    fun eskiCevaplarDuruyor(saat: GBDevice): Boolean = yaziliCevaplar(saat) == ESKI_CEVAPLAR

    private fun yaziliCevaplar(saat: GBDevice): List<String> {
        val ayar = GBApplication.getDeviceSpecificSharedPrefs(saat.address)
        return (1..EN_COK_CEVAP).mapNotNull { ayar.getString("canned_reply_$it", null)?.takeIf(String::isNotBlank) }
    }

    /**
     * Saate özel ayarlar, bağlantı kurulurken uygulanır. Gadgetbridge'de hepsi kapalı gelir.
     * Bildirim her bağlantıda açılır, çünkü seçim ana ekrandaki anahtarlarla yapılır. Ölçümler yalnız ilk eşleşmede
     * açılır, kullanıcı sonradan kapatırsa kapalı kalır.
     */
    @JvmStatic
    fun saatVarsayilanlari(ayar: SharedPreferences) {
        if (!acik) return
        ayar.edit {
            putBoolean(DeviceSettingsPreferenceConst.PREF_NOTIFICATION_ENABLE, true)
            for (olcum in listOf(DeviceSettingsPreferenceConst.PREF_HEARTRATE_AUTOMATIC_ENABLE, HuaweiConstants.PREF_HUAWEI_TRUSLEEP)) {
                if (!ayar.contains(olcum)) putBoolean(olcum, true)
            }
            val esik = DeviceSettingsPreferenceConst.PREF_BATTERY_NOTIFY_LOW_THRESHOLD + 0
            if (!ayar.contains(esik)) putString(esik, PIL_UYARI_ESIGI.toString())
        }
    }

    @JvmStatic
    fun ilkAyarlar(ayar: SharedPreferences) {
        if (!acik) return
        // Eski telefondan taşınan yedek, burada olmayan bir dosyaya kayıt yapmaya çalışıp her gün hata bildirimi çıkarıyor
        for (ek in listOf("", "zip_")) {
            if (ayar.getBoolean(ek + GBPrefs.AUTO_EXPORT_ENABLED, false)) ayar.edit { putBoolean(ek + GBPrefs.AUTO_EXPORT_ENABLED, false) }
        }
        if (ayar.getBoolean(KURULDU, false)) return
        ayar.edit {
            putBoolean(KURULDU, true)
            putBoolean("first_run", false)
            putBoolean("permission_pestering", false)
            putBoolean("show_changelog", false)
            putBoolean("general_autoconnectonbluetooth", true)
            putBoolean("general_autostartonboot", true)
            putBoolean("log_to_file", false)
            putBoolean(AYAR_WHATSAPP, true)
            putBoolean(AYAR_SMS, true)
            putBoolean(AYAR_ARAMA, true)
            putBoolean(AYAR_KOD_GIZLE, true)
            putBoolean(AYAR_MUZIK, false)
            putBoolean(AYAR_EKRAN_ACIKKEN, false)
            putBoolean(AYAR_RAHATSIZ_ETME, true)
        }
    }
}
