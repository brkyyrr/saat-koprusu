package nodomain.freeyourgadget.gadgetbridge.kopru

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import nodomain.freeyourgadget.gadgetbridge.GBApplication
import nodomain.freeyourgadget.gadgetbridge.R
import nodomain.freeyourgadget.gadgetbridge.devices.huawei.HuaweiDeviceStateManager
import nodomain.freeyourgadget.gadgetbridge.externalevents.notifications.GoogleMapsNotificationHandler
import nodomain.freeyourgadget.gadgetbridge.impl.GBDevice
import nodomain.freeyourgadget.gadgetbridge.model.NavigationInfoSpec
import nodomain.freeyourgadget.gadgetbridge.model.NotificationSpec
import nodomain.freeyourgadget.gadgetbridge.model.NotificationType

/**
 * Google Haritalar'ın süren yol tarifini saate iletir. Haritalar'ın diğer bildirimleri hiç gönderilmez.
 * Saatte Petal Haritalar varsa dönüşler onun yol ekranında okla görünür; yoksa her dönüş oklu bir bildirim olur.
 */
object YolTarifi {
    private const val BILDIRIM_NO = 0x4E415649
    /** Saatteki ekran yeni bilgi gelmezse kapanır; trafikte beklerken aynı bilgi bu aralıkla yinelenir. */
    private const val YINELE_MS = 10_000L
    private const val EN_COK_SESSIZ_MS = 15 * 60_000L
    /** Saatteki uygulamanın açılması için ilk adım daha uzun durur. */
    private const val ORNEK_ACILIS_MS = 8_000L
    private const val ORNEK_ADIM_MS = 4_000L
    private val takip = YolKurallari.Takip()
    private val simgeler by lazy { GoogleMapsNotificationHandler() }
    private val sayac by lazy { Handler(Looper.getMainLooper()) }
    private var saatte = false
    private var ekranda: Triple<String, String, Int>? = null
    private var sonYazi = 0L
    private var sonHaber = 0L

    /** Saatte yol ekranı var mı? Saat bağlanınca kendisine sorulur. */
    fun ekranVar(saat: GBDevice): Boolean = HuaweiDeviceStateManager.get(saat).supportsNavigation()

    /** Saat titrediyse true. */
    fun geldi(sbn: StatusBarNotification): Boolean {
        val b = sbn.notification
        if (!sbn.isOngoing) return false
        val c = GBApplication.getContext()
        fun yazi(ad: String) = b.extras.getCharSequence(ad)?.toString()
        // Önce ucuz çözüm: yol tarifi değilse simgeye hiç bakılmaz
        val ham = YolKurallari.coz(yazi(NotificationCompat.EXTRA_TITLE), yazi(NotificationCompat.EXTRA_TEXT), yazi(NotificationCompat.EXTRA_SUB_TEXT), -1,
            yazi("android.shortCriticalText"), b.extras.getInt(NotificationCompat.EXTRA_PROGRESS_MAX) - b.extras.getInt(NotificationCompat.EXTRA_PROGRESS)) ?: return false
        val saat = Kopru.bagliSaat() ?: return false
        val simge = simgeler.matchIcon(c, b.getLargeIcon())
        val okunan = ham.copy(eylem = if (simge >= 0) simge else YolKurallari.yazidanEylem(ham.talimat))
        val simdi = SystemClock.elapsedRealtime()
        val titret = takip.gonderilsin(okunan, simdi)
        val yol = okunan.copy(eylem = takip.eylem)
        sonHaber = simdi
        if (!ekranVar(saat)) {
            if (titret) gonder(c, yol)
            return titret
        }
        ekranaYaz(c, saat, yol)
        // Yeni dönüş ekranda zaten görünür; bildirim yalnız dönüşe az kalınca titretmek için gider
        if (titret && takip.yakin) gonder(c, yol)
        return titret
    }

    fun bitti() {
        takip.sifirla()
        sayac.removeCallbacksAndMessages(null)
        val saat = Kopru.bagliSaat()
        if (ekranda != null) {
            ekranda = null
            saat?.let { GBApplication.deviceService(it).onSetNavigationInfo(NavigationInfoSpec().apply { nextAction = NavigationInfoSpec.ACTION_FINISH }) }
        }
        if (!saatte) return
        saatte = false
        saat?.let { GBApplication.deviceService(it).onDeleteNotification(BILDIRIM_NO) }
    }

    /** Ekrandaki "Saatte dene" düğmesi. Yol ekranı varsa kısa bir yolculuk oynatır. */
    fun ornek(c: Context) {
        val saat = Kopru.bagliSaat() ?: return
        fun yol(m: Int, eylem: Int) = YolKurallari.Yol(m, "$m m", c.getString(R.string.kopru_yol_ornek), eylem, "18:40", "4,6 km")
        bitti()
        if (!ekranVar(saat)) {
            gonder(c, yol(250, NavigationInfoSpec.ACTION_TURN_RIGHT))
            return
        }
        val sag = NavigationInfoSpec.ACTION_TURN_RIGHT
        val sol = NavigationInfoSpec.ACTION_TURN_LEFT
        val adimlar = listOf(250 to sag, 180 to sag, 100 to sag, 40 to sag, 300 to sol, 120 to sol, 30 to sol)
        adimlar.forEachIndexed { i, (m, e) ->
            sayac.postDelayed({
                sonHaber = SystemClock.elapsedRealtime()
                ekranaYaz(c, saat, yol(m, e), yinele = false)
                if (m == 40) gonder(c, yol(m, e))
            }, if (i == 0) 0 else ORNEK_ACILIS_MS + i * ORNEK_ADIM_MS)
        }
        sayac.postDelayed(::bitti, ORNEK_ACILIS_MS + (adimlar.size + 1) * ORNEK_ADIM_MS)
    }

    private fun ekranaYaz(c: Context, saat: GBDevice, yol: YolKurallari.Yol, yinele: Boolean = true) {
        val yon = yon(yol.eylem)?.let(c::getString).orEmpty()
        val yeni = Triple(yol.mesafeYazi, yol.talimat.replace('\n', ' ').ifEmpty { yon }, yol.eylem)
        val simdi = SystemClock.elapsedRealtime()
        // Haritalar her saniye yazar; değişmeyen bilgi saate boşuna gitmez
        if (yeni == ekranda && simdi - sonYazi < YINELE_MS / 2) return
        ekranda = yeni
        sonYazi = simdi
        GBApplication.deviceService(saat).onSetNavigationInfo(NavigationInfoSpec().apply {
            distanceToTurn = yeni.first
            instruction = yeni.second
            nextAction = yeni.third
        })
        if (!yinele) return
        sayac.removeCallbacksAndMessages(null)
        sayac.postDelayed({
            val s = Kopru.bagliSaat()
            if (SystemClock.elapsedRealtime() - sonHaber > EN_COK_SESSIZ_MS) bitti()
            else if (s != null && ekranVar(s)) ekranaYaz(c, s, yol)
        }, YINELE_MS)
    }

    private fun gonder(c: Context, yol: YolKurallari.Yol) {
        val saat = Kopru.bagliSaat() ?: return
        val (baslik, metin) = YolKurallari.yazi(yol, yon(yol.eylem)?.let(c::getString).orEmpty(), c.getString(R.string.kopru_yol_varis))
        val servis = GBApplication.deviceService(saat)
        // Aynı satır yenilenir, saatte dönüş sayısı kadar bildirim birikmez
        if (saatte) servis.onDeleteNotification(BILDIRIM_NO)
        servis.onNotification(NotificationSpec(BILDIRIM_NO).apply {
            type = NotificationType.GENERIC_SMS
            sourceAppId = c.packageName
            sourceName = c.getString(R.string.kopru_yol)
            title = baslik
            body = metin
            // Yalnız ok; mesafe ve yol adı yazıda kalır. Resim göstermeyen saatte yazı yeter.
            if (!ekranVar(saat)) picturePath = YolOku.dosya(c, yol.eylem)?.path
        })
        saatte = true
    }

    private fun yon(eylem: Int): Int? = when (eylem) {
        NavigationInfoSpec.ACTION_CONTINUE, NavigationInfoSpec.ACTION_ROUNDABOUT_STRAIGHT -> R.string.kopru_yol_duz
        NavigationInfoSpec.ACTION_TURN_LEFT -> R.string.kopru_yol_sol
        NavigationInfoSpec.ACTION_TURN_LEFT_SLIGHTLY, NavigationInfoSpec.ACTION_KEEP_LEFT -> R.string.kopru_yol_hafif_sol
        NavigationInfoSpec.ACTION_TURN_LEFT_SHARPLY -> R.string.kopru_yol_keskin_sol
        NavigationInfoSpec.ACTION_TURN_RIGHT -> R.string.kopru_yol_sag
        NavigationInfoSpec.ACTION_TURN_RIGHT_SLIGHTLY, NavigationInfoSpec.ACTION_KEEP_RIGHT -> R.string.kopru_yol_hafif_sag
        NavigationInfoSpec.ACTION_TURN_RIGHT_SHARPLY -> R.string.kopru_yol_keskin_sag
        NavigationInfoSpec.ACTION_UTURN_LEFT, NavigationInfoSpec.ACTION_UTURN_RIGHT, NavigationInfoSpec.ACTION_ROUNDABOUT_UTURN -> R.string.kopru_yol_u
        NavigationInfoSpec.ACTION_ROUNDABOUT_LEFT, NavigationInfoSpec.ACTION_ROUNDABOUT_RIGHT -> R.string.kopru_yol_donel
        else -> null
    }
}
