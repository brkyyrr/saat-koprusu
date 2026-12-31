package nodomain.freeyourgadget.gadgetbridge.kopru

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import androidx.core.content.edit
import androidx.core.content.getSystemService
import nodomain.freeyourgadget.gadgetbridge.GBApplication
import nodomain.freeyourgadget.gadgetbridge.R
import nodomain.freeyourgadget.gadgetbridge.impl.GBDevice
import nodomain.freeyourgadget.gadgetbridge.model.NotificationSpec
import nodomain.freeyourgadget.gadgetbridge.model.NotificationType
import nodomain.freeyourgadget.gadgetbridge.model.RecordedDataTypes
import nodomain.freeyourgadget.gadgetbridge.model.WeatherSpec
import org.slf4j.LoggerFactory
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlin.concurrent.thread

/** Her sabah bir kez: gece uykusu, hava ve saatin pili, bildirim olarak saate gider. */
object SabahOzeti {
    private val LOG = LoggerFactory.getLogger(SabahOzeti::class.java)
    const val VARSAYILAN_SAAT = "08:00"
    private const val GITTI = "kopru_sabah_gitti"
    /** Uyku verisinin saatten gelmesi için beklenen süre */
    private const val ESITLEME_MS = 75_000L
    /** Saat sabah bağlı değilse özet, bağlanınca gider; bu kadar gecikirse artık gitmez */
    private const val EN_GEC_SAAT = 4L
    @Volatile private var hazirlaniyor = false

    private val ayarlar get() = GBApplication.getPrefs().preferences
    fun acik() = ayarlar.getBoolean(Kopru.AYAR_SABAH, true)
    fun saat(): LocalTime = runCatching { LocalTime.parse(ayarlar.getString(Kopru.AYAR_SABAH_SAAT, VARSAYILAN_SAAT)) }.getOrDefault(LocalTime.of(8, 0))

    fun sonraki(simdi: LocalDateTime, saat: LocalTime): LocalDateTime = simdi.toLocalDate().atTime(saat).let { if (it > simdi) it else it.plusDays(1) }

    /** Özetin gideceği aralıkta mıyız? Gece yarısını aşmaz. */
    fun vakti(simdi: LocalDateTime, saat: LocalTime): Boolean = simdi.toLocalDate().atTime(saat).let { simdi >= it && simdi < it.plusHours(EN_GEC_SAAT) }

    fun kur(baglam: Context) {
        val yonetici = baglam.getSystemService<AlarmManager>() ?: return
        val niyet = PendingIntent.getBroadcast(
            baglam, 7301, Intent(baglam, Alici::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        yonetici.cancel(niyet)
        if (!acik()) return
        val an = sonraki(LocalDateTime.now(), saat()).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        // Kesin alarm izni istenmez: birkaç dakikalık kayma bu iş için önemsiz
        yonetici.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, an, niyet)
    }

    class Alici : BroadcastReceiver() {
        override fun onReceive(baglam: Context, niyet: Intent) {
            if (!Kopru.acik) return
            kur(baglam)
            gerekirseGonder()
        }
    }

    /** Vakti geldiyse, bugün gitmediyse ve saat bağlıysa gönderir. Alarmda ve her bağlantıda çağrılır. */
    fun gerekirseGonder() {
        if (!acik() || hazirlaniyor || !vakti(LocalDateTime.now(), saat())) return
        if (ayarlar.getString(GITTI, null) == LocalDate.now().toString() || Kopru.bagliSaat() == null) return
        hazirlaniyor = true
        esitleyip("sabah-ozeti", { hazirlaniyor = false }) {
            HavaDurumu.saatIcin()
            if (gonder()) ayarlar.edit { putString(GITTI, LocalDate.now().toString()) }
        }
    }

    /** Saatteki kayıtları alır, bekler, sonra işi yapar. Bu sürede telefon uyumaz. Haftalık özet de kullanır. */
    internal fun esitleyip(ad: String, bitince: () -> Unit, yap: () -> Unit) {
        val kilit = GBApplication.getContext().getSystemService<PowerManager>()
            ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "saatkoprusu:$ad")?.apply { acquire(ESITLEME_MS + 30_000) }
        thread(name = ad, isDaemon = true) {
            try {
                Kopru.esitle()
                Thread.sleep(ESITLEME_MS)
                yap()
            } catch (e: Exception) {
                LOG.warn("{} gönderilemedi", ad, e)
            } finally {
                bitince()
                if (kilit?.isHeld == true) kilit.release()
            }
        }
    }

    /** Eldeki veriyle hemen gönderir. Saat bağlı değilse false. */
    fun gonder(): Boolean {
        val s = Kopru.bagliSaat() ?: return false
        val c = GBApplication.getContext()
        val ozet = Saglik.oku(s)
        val satirlar = metin(ozet?.uykuDk ?: 0, HavaDurumu.guncel(), s.getBatteryLevel(0), { id, a -> c.getString(id, *a) }, ozet?.enerji?.puan ?: 0)
        bildir(s, c.getString(R.string.kopru_sabah_baslik), satirlar)
        return true
    }

    internal fun bildir(s: GBDevice, baslik: String, govde: String) {
        val c = GBApplication.getContext()
        GBApplication.deviceService(s).onNotification(NotificationSpec().apply {
            type = NotificationType.GENERIC_SMS
            sourceAppId = c.packageName
            sourceName = c.getString(R.string.app_name)
            title = baslik
            body = govde
        })
    }

    fun metin(uykuDk: Int, hava: WeatherSpec?, pil: Int, yazi: (Int, Array<Any>) -> String, enerji: Int = 0): String = buildList {
        if (enerji > 0) add(yazi(R.string.kopru_sabah_enerji, arrayOf(enerji)))
        if (uykuDk > 0) add(yazi(R.string.kopru_sabah_uyku, arrayOf(uykuDk / 60, uykuDk % 60)))
        if (hava != null) {
            add(yazi(R.string.kopru_sabah_hava, arrayOf(hava.location.orEmpty(), HavaDurumu.celsius(hava.currentTemp), hava.currentCondition.orEmpty(),
                HavaDurumu.celsius(hava.todayMaxTemp), HavaDurumu.celsius(hava.todayMinTemp))))
        }
        if (pil in 0..100) add(yazi(if (pil <= 20) R.string.kopru_sabah_pil_az else R.string.kopru_sabah_pil, arrayOf(pil)))
    }.joinToString("\n")
}
