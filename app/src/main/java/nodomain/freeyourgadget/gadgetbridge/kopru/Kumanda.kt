package nodomain.freeyourgadget.gadgetbridge.kopru

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import nodomain.freeyourgadget.gadgetbridge.GBApplication
import nodomain.freeyourgadget.gadgetbridge.deviceevents.GBDeviceEventMusicControl.Event
import nodomain.freeyourgadget.gadgetbridge.model.MusicSpec
import nodomain.freeyourgadget.gadgetbridge.model.MusicStateSpec

/**
 * Saatin müzik ekranını kumandaya çevirir: iki satır yazı gösterir, önceki / oynat / sonraki tuşlarını buradaki oturuma verir.
 * Saate uygulama kurmak gerekmez. Oturum yokken müzik kumandası eskisi gibi çalışır; ses tuşları her zaman telefonun sesidir.
 */
object Kumanda {
    enum class Tus { ONCEKI, OYNAT, SONRAKI }
    fun interface Oturum { fun bas(tus: Tus) }

    /** Saate art arda yazı gönderilirken bırakılan en az aralık */
    private const val ARALIK_MS = 700L

    private val ana = Handler(Looper.getMainLooper())
    @Volatile private var oturum: Oturum? = null
    @Volatile private var baslik = ""
    @Volatile private var alt = ""
    @Volatile private var calisiyor = false
    private var sonGonderim = -ARALIK_MS
    private var bekliyor = false

    @JvmStatic
    val acik: Boolean get() = oturum != null

    fun basla(yeni: Oturum) { oturum = yeni }

    /** Yalnız oturumun sahibi kapatabilir: geç kapanan eski ekran yeni açılanın oturumunu düşürmesin. */
    fun bitir(eski: Oturum) {
        if (oturum !== eski) return
        oturum = null
        baslik = ""; alt = ""; calisiyor = false
        gonder()
    }

    fun yaz(sahip: Oturum, baslik: String, alt: String, calisiyor: Boolean) {
        if (oturum !== sahip || (this.baslik == baslik && this.alt == alt && this.calisiyor == calisiyor)) return
        this.baslik = baslik; this.alt = alt; this.calisiyor = calisiyor
        gonder()
    }

    /** Sık değişen yazıda aradakiler atlanır, son hali mutlaka gider. */
    private fun gonder() {
        ana.post {
            if (bekliyor) return@post
            val kalan = sonGonderim + ARALIK_MS - SystemClock.elapsedRealtime()
            bekliyor = true
            ana.postDelayed({
                bekliyor = false
                sonGonderim = SystemClock.elapsedRealtime()
                Kopru.bagliSaat()?.let { GBApplication.deviceService(it).onSetPhoneVolume(0f) }
            }, kalan.coerceAtLeast(0))
        }
    }

    /** Saatten gelen tuş. true dönerse tuş kullanıldı, müzik uygulamasına gitmez. */
    @JvmStatic
    fun tus(olay: Event?): Boolean {
        val hedef = oturum ?: return false
        val tus = when (olay) {
            Event.PREVIOUS -> Tus.ONCEKI
            Event.NEXT -> Tus.SONRAKI
            Event.PLAY, Event.PAUSE, Event.PLAYPAUSE -> Tus.OYNAT
            else -> return false
        }
        ana.post { if (oturum === hedef) hedef.bas(tus) }
        return true
    }

    @JvmStatic
    fun parca(): MusicSpec = MusicSpec(artist = alt, track = baslik)

    @JvmStatic
    fun durum(): MusicStateSpec = MusicStateSpec((if (calisiyor) MusicStateSpec.STATE_PLAYING else MusicStateSpec.STATE_PAUSED).toByte())
}
