package nodomain.freeyourgadget.gadgetbridge.kopru

import android.content.Context
import android.os.SystemClock
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import nodomain.freeyourgadget.gadgetbridge.GBApplication
import nodomain.freeyourgadget.gadgetbridge.R
import nodomain.freeyourgadget.gadgetbridge.externalevents.notifications.GoogleMapsNotificationHandler
import nodomain.freeyourgadget.gadgetbridge.model.NavigationInfoSpec
import nodomain.freeyourgadget.gadgetbridge.model.NotificationSpec
import nodomain.freeyourgadget.gadgetbridge.model.NotificationType

/** Google Haritalar'ın süren yol tarifini saate iletir. Haritalar'ın diğer bildirimleri hiç gönderilmez. */
object YolTarifi {
    private const val BILDIRIM_NO = 0x4E415649
    private val takip = YolKurallari.Takip()
    private val simgeler by lazy { GoogleMapsNotificationHandler() }
    private var saatte = false

    /** Saate bir şey gittiyse true. */
    fun geldi(sbn: StatusBarNotification): Boolean {
        val b = sbn.notification
        if (!sbn.isOngoing) return false
        val c = GBApplication.getContext()
        fun yazi(ad: String) = b.extras.getCharSequence(ad)?.toString()
        // Önce ucuz çözüm: yol tarifi değilse simgeye hiç bakılmaz
        val ham = YolKurallari.coz(yazi(NotificationCompat.EXTRA_TITLE), yazi(NotificationCompat.EXTRA_TEXT), yazi(NotificationCompat.EXTRA_SUB_TEXT), -1) ?: return false
        if (Kopru.bagliSaat() == null) return false
        val yol = ham.copy(eylem = simgeler.matchIcon(c, b.getLargeIcon()))
        if (!takip.gonderilsin(yol, SystemClock.elapsedRealtime())) return false
        gonder(c, yol)
        return true
    }

    fun bitti() {
        takip.sifirla()
        if (!saatte) return
        saatte = false
        Kopru.bagliSaat()?.let { GBApplication.deviceService(it).onDeleteNotification(BILDIRIM_NO) }
    }

    /** Ekrandaki "Saatte dene" düğmesi. */
    fun ornek(c: Context) = gonder(
        c, YolKurallari.Yol(250, "250 m", c.getString(R.string.kopru_yol_ornek), NavigationInfoSpec.ACTION_TURN_RIGHT, "18:40", "4,6 km")
    )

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
