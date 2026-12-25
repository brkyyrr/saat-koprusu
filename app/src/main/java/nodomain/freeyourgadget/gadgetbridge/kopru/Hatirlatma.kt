package nodomain.freeyourgadget.gadgetbridge.kopru

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.edit
import androidx.core.content.getSystemService
import nodomain.freeyourgadget.gadgetbridge.GBApplication
import nodomain.freeyourgadget.gadgetbridge.R
import nodomain.freeyourgadget.gadgetbridge.kopru.HatirlatmaKurallari.Doz
import nodomain.freeyourgadget.gadgetbridge.kopru.HatirlatmaKurallari.Durum
import nodomain.freeyourgadget.gadgetbridge.kopru.HatirlatmaKurallari.Ilac
import nodomain.freeyourgadget.gadgetbridge.kopru.HatirlatmaKurallari.Plan
import nodomain.freeyourgadget.gadgetbridge.kopru.HatirlatmaKurallari.SU
import nodomain.freeyourgadget.gadgetbridge.kopru.HatirlatmaKurallari.Su
import nodomain.freeyourgadget.gadgetbridge.kopru.HatirlatmaKurallari.Yanit
import nodomain.freeyourgadget.gadgetbridge.model.NotificationSpec
import nodomain.freeyourgadget.gadgetbridge.model.NotificationType
import org.json.JSONArray
import org.json.JSONObject
import org.slf4j.LoggerFactory
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** İlaç ve su hatırlatması. Liste ve kayıtlar yalnız bu telefonda, kendi dosyasında durur. */
object Hatirlatma {
    private val LOG = LoggerFactory.getLogger(Hatirlatma::class.java)
    private const val KANAL = "kopru_hatirlatma"
    private const val BILDIRIM_NO = 7310
    private const val ALARM_NO = 7302
    private const val ALDI = "kopru.ALDI"
    private const val ERTELE = "kopru.ERTELE"
    private const val DOZLAR = "dozlar"
    private const val EN_COK_YANIT = 30

    private val dosya get() = GBApplication.getContext().getSharedPreferences("kopru_hatirlatma", Context.MODE_PRIVATE)
    private var bellek: Plan? = null
    private val sayac by lazy { Handler(Looper.getMainLooper()) }
    /** Ekran açıksa liste değişince yenilenir */
    var ekran: (() -> Unit)? = null

    fun simdi(): LocalDateTime = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS)

    // ---- Kayıt ----

    @Synchronized
    fun plan(): Plan = bellek ?: coz(dosya.getString("plan", null)).also { bellek = it }

    @Synchronized
    private fun kaydet(p: Plan) {
        bellek = p
        dosya.edit { putString("plan", yaz(p)) }
    }

    fun yaz(p: Plan): String = JSONObject().apply {
        put("ilaclar", JSONArray(p.ilaclar.map { JSONObject().put("no", it.no).put("ad", it.ad).put("saatler", JSONArray(it.saatler.map(LocalTime::toString))).put("eklendi", "${it.eklendi}") }))
        put("su", p.su.let { JSONObject().put("acik", it.acik).put("bas", "${it.bas}").put("bit", "${it.bit}").put("aralik", it.aralikDk).put("acildi", "${it.acildi}") })
        put("durumlar", JSONArray(p.durumlar.map { (doz, d) ->
            JSONObject().put("no", doz.no).put("an", "${doz.an}").put("ad", d.ad).put("kez", d.gonderim).putOpt("sonraki", d.sonraki?.toString()).putOpt("alindi", d.alindi?.toString())
        }))
    }.toString()

    fun coz(yazi: String?): Plan {
        val bos = Plan(emptyList(), Su(false, LocalTime.of(9, 0), LocalTime.of(21, 0), 120, LocalDateTime.of(2000, 1, 1, 0, 0)), emptyMap())
        if (yazi == null) return bos
        fun nesneler(d: JSONArray) = (0 until d.length()).map(d::getJSONObject)
        fun an(o: JSONObject, ad: String) = if (o.has(ad)) LocalDateTime.parse(o.getString(ad)) else null
        return try {
            val o = JSONObject(yazi)
            val su = o.getJSONObject("su")
            Plan(
                nesneler(o.getJSONArray("ilaclar")).map { i ->
                    val s = i.getJSONArray("saatler")
                    Ilac(i.getInt("no"), i.getString("ad"), (0 until s.length()).map { LocalTime.parse(s.getString(it)) }, LocalDateTime.parse(i.getString("eklendi")))
                },
                Su(su.getBoolean("acik"), LocalTime.parse(su.getString("bas")), LocalTime.parse(su.getString("bit")), su.getInt("aralik"), LocalDateTime.parse(su.getString("acildi"))),
                nesneler(o.getJSONArray("durumlar")).associate { Doz(it.getInt("no"), LocalDateTime.parse(it.getString("an"))) to Durum(it.getString("ad"), it.getInt("kez"), an(it, "sonraki"), an(it, "alindi")) }
            )
        } catch (e: Exception) {
            LOG.error("Hatırlatma kaydı okunamadı", e)
            bos
        }
    }

    // ---- Ekrandan yapılan değişiklikler ----

    fun ilacYaz(baglam: Context, no: Int?, ad: String, saatler: List<LocalTime>) {
        val p = plan()
        val eski = p.ilaclar.firstOrNull { it.no == no }
        val yeni = Ilac(no ?: ((p.ilaclar.map { it.no } + p.durumlar.keys.map { it.no }).maxOrNull() ?: 0) + 1, ad, saatler.distinct().sorted(),
            if (eski != null && eski.saatler == saatler.distinct().sorted()) eski.eklendi else simdi())
        val temiz = if (eski != null && eski.saatler != yeni.saatler) HatirlatmaKurallari.beklemeyiSil(p, yeni.no) else p
        degisti(baglam, temiz.copy(ilaclar = if (eski == null) p.ilaclar + yeni else p.ilaclar.map { if (it.no == no) yeni else it }))
    }

    fun ilacSil(baglam: Context, no: Int) = plan().let { p -> degisti(baglam, HatirlatmaKurallari.beklemeyiSil(p, no).copy(ilaclar = p.ilaclar.filter { it.no != no })) }

    fun suYaz(baglam: Context, su: Su) = degisti(baglam, HatirlatmaKurallari.beklemeyiSil(plan(), SU).copy(su = su.copy(acildi = simdi())))

    private fun degisti(baglam: Context, p: Plan) {
        kaydet(p)
        kontrol(baglam)
        Kopru.cevaplariGonder()
    }

    /** Saatin hazır yanıt listesinde bulunması gerekenler. */
    fun cevaplar(): List<String> {
        val p = plan()
        if (!p.acik) return emptyList()
        val c = GBApplication.getContext()
        return listOfNotNull(
            c.getString(R.string.kopru_hatirlat_aldim).takeIf { p.ilaclar.isNotEmpty() }, c.getString(R.string.kopru_hatirlat_ictim).takeIf { p.su.acik }, c.getString(R.string.kopru_hatirlat_ertele)
        )
    }

    // ---- Alarm ----

    /** Vakti gelenleri gönderir ve bir sonraki alarmı kurar. Alarmda, uygulama başlarken ve her değişiklikte çağrılır. */
    @Synchronized
    fun kontrol(baglam: Context) {
        val an = simdi()
        val p = HatirlatmaKurallari.eskileriSil(plan(), an.toLocalDate())
        val vadesi = HatirlatmaKurallari.vadesi(p, an)
        if (vadesi.isNotEmpty()) {
            val yeni = HatirlatmaKurallari.gonderildi(p, vadesi, an)
            kaydet(yeni)
            // Birlikte içilen ilaçlar tek bildirimdir, bir yanıt hepsini işaretler
            vadesi.partition { it.no == SU }.toList().filter { it.isNotEmpty() }.forEach { gonder(baglam, yeni, it) }
            ekran?.invoke()
        }
        kur(baglam, HatirlatmaKurallari.sonraki(plan(), an))
    }

    @SuppressLint("MissingPermission")
    private fun kur(baglam: Context, an: LocalDateTime?) {
        val yonetici = baglam.getSystemService<AlarmManager>() ?: return
        val niyet = PendingIntent.getBroadcast(baglam, ALARM_NO, Intent(baglam, Alici::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        yonetici.cancel(niyet)
        sayac.removeCallbacksAndMessages(null)
        if (an == null) return
        val ms = an.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        // Xiaomi, arka plandaki alarmları 5 dakikalık aralıklara kaydırıyor. Telefon uyanıksa bu sayaç vaktinde çalışır, uykudaysa alarm yetişir.
        sayac.postDelayed({ kontrol(baglam) }, (ms - System.currentTimeMillis()).coerceAtLeast(0) + 200)
        // Pil kısıtlaması kaldırılan uygulama, ek izin istemeden dakikasında alarm kurabilir; kaldırılmadıysa birkaç dakika kayabilir
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || yonetici.canScheduleExactAlarms()) {
            try {
                yonetici.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, niyet)
                return
            } catch (e: SecurityException) {
                LOG.warn("Kesin alarm kurulamadı", e)
            }
        }
        yonetici.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, niyet)
    }

    /** Alarm, telefon bildirimindeki düğmeler ve saat ya da saat dilimi değişikliği. */
    class Alici : BroadcastReceiver() {
        override fun onReceive(baglam: Context, niyet: Intent) {
            if (!Kopru.acik) return
            // Bluetooth gönderimi bitene kadar telefon uyumasın
            baglam.getSystemService<PowerManager>()?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "saatkoprusu:hatirlatma")?.acquire(10_000)
            when (niyet.action) {
                ALDI -> yanitla(baglam, HatirlatmaKurallari.oku(niyet.getStringExtra(DOZLAR)), Yanit.ALDI)
                ERTELE -> yanitla(baglam, HatirlatmaKurallari.oku(niyet.getStringExtra(DOZLAR)), Yanit.ERTELE)
                else -> kontrol(baglam)
            }
        }
    }

    // ---- Bildirim ve yanıt ----

    /** Saate giden hatırlatmanın yanıt tutamağı -> dozlar ve saatteki bildirimin numarası */
    private val saattekiler = object : LinkedHashMap<Int, Pair<List<Doz>, Int>>() {
        override fun removeEldestEntry(eski: Map.Entry<Int, Pair<List<Doz>, Int>>) = size > EN_COK_YANIT
    }

    private fun gonder(c: Context, p: Plan, dozlar: List<Doz>) {
        val su = dozlar[0].no == SU
        val baslik = c.getString(if (su) R.string.kopru_hatirlat_su_vakti else R.string.kopru_hatirlat_ilac_vakti)
        val metin = if (su) HatirlatmaKurallari.sayi(p, dozlar[0].an.toLocalDate(), true, simdi()).let { (alinan, _) -> c.getString(R.string.kopru_hatirlat_su_metin, alinan, HatirlatmaKurallari.suSaatleri(p.su).size) }
        else dozlar.joinToString("\n") { "${it.an.toLocalTime()} ${HatirlatmaKurallari.ad(p, it)}" }
        saateGonder(c, dozlar, baslik, metin)
        telefondaGoster(c, dozlar, baslik, metin, su)
    }

    /** Ekrandaki "Saatte dene": kayda dokunmaz, boş doz listesi gönderir. */
    fun ornek(c: Context) = saateGonder(c, emptyList(), c.getString(R.string.kopru_hatirlat_ilac_vakti), c.getString(R.string.kopru_hatirlat_ornek))

    private fun saateGonder(c: Context, dozlar: List<Doz>, baslik: String, metin: String) {
        val saat = Kopru.bagliSaat() ?: return
        val servis = GBApplication.deviceService(saat)
        // Yinelenen hatırlatma öncekinin yerine geçer
        synchronized(saattekiler) { saattekiler.values.filter { (d, _) -> d.isNotEmpty() && d == dozlar }.map { it.second } }.forEach(servis::onDeleteNotification)
        val spec = NotificationSpec().apply {
            // Sohbet türünde saat yanıt düğmesi gösterir
            type = NotificationType.GOOGLE_MESSENGER
            sourceAppId = c.packageName
            sourceName = c.getString(R.string.kopru_hatirlat)
            title = baslik
            body = metin
        }
        val tutamak = (spec.id.toLong() shl 4) + 15
        spec.attachedActions = arrayListOf(NotificationSpec.Action(NotificationSpec.Action.TYPE_CUSTOM_REPLY, tutamak, c.getString(R.string.kopru_site_yanitla)))
        synchronized(saattekiler) { saattekiler[tutamak.toInt()] = dozlar to spec.id }
        servis.onNotification(spec)
    }

    private fun telefondaGoster(c: Context, dozlar: List<Doz>, baslik: String, metin: String, su: Boolean) {
        val yonetici = c.getSystemService<NotificationManager>() ?: return
        yonetici.createNotificationChannel(NotificationChannel(KANAL, c.getString(R.string.kopru_hatirlat), NotificationManager.IMPORTANCE_HIGH))
        val etiket = HatirlatmaKurallari.yaz(dozlar)
        fun dugme(eylem: String) = PendingIntent.getBroadcast(
            c, 0, Intent(c, Alici::class.java).setAction(eylem).setData(Uri.fromParts("doz", etiket, null)).putExtra(DOZLAR, etiket), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val b = NotificationCompat.Builder(c, KANAL).setSmallIcon(if (su) R.drawable.kopru_su else R.drawable.kopru_ilac).setContentTitle(baslik).setContentText(metin)
            .setStyle(NotificationCompat.BigTextStyle().bigText(metin)).setPriority(NotificationCompat.PRIORITY_HIGH).setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setAutoCancel(true).setGroup(KANAL)
            .setContentIntent(PendingIntent.getActivity(c, 0, Intent(c, HatirlatmaActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
            .addAction(0, c.getString(if (su) R.string.kopru_hatirlat_ictim else R.string.kopru_hatirlat_aldim), dugme(ALDI))
            .addAction(0, c.getString(R.string.kopru_hatirlat_ertele), dugme(ERTELE))
        try {
            yonetici.notify(etiket, BILDIRIM_NO, b.build())
        } catch (e: SecurityException) {
            LOG.warn("Bildirim izni yok", e)
        }
    }

    /** Saatten gelen yanıt bu uygulamanın hatırlatmasınaysa işler ve true döner. */
    @JvmStatic
    fun yanit(tutamak: Int, yazi: String?): Boolean {
        val (dozlar, _) = synchronized(saattekiler) { saattekiler[tutamak] } ?: return false
        val c = GBApplication.getContext()
        val y = HatirlatmaKurallari.yanit(yazi)
        when {
            y == null -> Kopru.saateYaz(c.getString(R.string.kopru_site_anlasilmadi), c.getString(R.string.kopru_hatirlat_anlasilmadi))
            dozlar.isEmpty() -> Kopru.saateYaz(c.getString(R.string.kopru_hatirlat_ornek_tamam), c.getString(R.string.kopru_hatirlat_ornek_tamam_alt, yazi.orEmpty()))
            else -> yanitla(c, dozlar, y)
        }
        return true
    }

    @Synchronized
    fun yanitla(baglam: Context, dozlar: List<Doz>, y: Yanit?) {
        if (dozlar.isEmpty()) return
        val an = simdi()
        val p = plan()
        kaydet(
            when (y) {
                Yanit.ALDI -> HatirlatmaKurallari.alindi(p, dozlar, an)
                Yanit.ERTELE -> HatirlatmaKurallari.ertele(p, dozlar, an)
                null -> HatirlatmaKurallari.alindi(p, dozlar, null)
            }
        )
        kaldir(baglam, dozlar)
        kur(baglam, HatirlatmaKurallari.sonraki(plan(), an))
        ekran?.invoke()
    }

    /** Yanıtlanan hatırlatma öbür yerde de kapanır: saatten yanıtlanınca telefondan, telefondan yanıtlanınca saatten. */
    private fun kaldir(c: Context, dozlar: List<Doz>) {
        val yonetici = c.getSystemService<NotificationManager>()
        yonetici?.activeNotifications?.filter { it.id == BILDIRIM_NO && HatirlatmaKurallari.oku(it.tag).all(dozlar::contains) }?.forEach { yonetici.cancel(it.tag, it.id) }
        val nolar = synchronized(saattekiler) { saattekiler.values.filter { (d, _) -> d.isNotEmpty() && dozlar.containsAll(d) }.map { it.second } }
        val servis = GBApplication.deviceService(Kopru.bagliSaat() ?: return)
        nolar.forEach(servis::onDeleteNotification)
    }
}
