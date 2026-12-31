package nodomain.freeyourgadget.gadgetbridge.kopru

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.edit
import androidx.core.content.getSystemService
import nodomain.freeyourgadget.gadgetbridge.GBApplication
import nodomain.freeyourgadget.gadgetbridge.R
import nodomain.freeyourgadget.gadgetbridge.impl.GBDevice
import nodomain.freeyourgadget.gadgetbridge.model.ActivityKind
import nodomain.freeyourgadget.gadgetbridge.model.DailyTotals
import org.slf4j.LoggerFactory
import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** Son yedi günün ortalamaları, önceki yediyle yan yana. İstenirse pazar akşamı saate de gider. */
object Haftalik {
    private val LOG = LoggerFactory.getLogger(Haftalik::class.java)
    private const val GITTI = "kopru_hafta_gitti"
    /** Bu saatten sonra bugün de haftaya girer; öncesinde yarım gün ortalamayı düşürürdü */
    const val AKSAM = 20
    /** İki haftada da bu kadar gün ölçülmediyse fark yazılmaz */
    private const val EN_AZ_GUN = 3
    @Volatile private var hazirlaniyor = false

    /** Ölçülmeyen değer 0'dır ve ortalamaya girmez. */
    data class Gun(val gun: LocalDate, val adim: Int = 0, val uykuDk: Int = 0, val nabiz: Int = 0, val enerji: Int = 0)
    data class Olcu(val deger: Int, val fark: Int?)
    class Ozet(val gunler: List<Gun>, val adim: Olcu?, val uyku: Olcu?, val nabiz: Olcu?, val enerji: Olcu?) {
        val bos get() = adim == null && uyku == null && nabiz == null && enerji == null
    }

    fun sonGun(an: LocalDateTime): LocalDate = if (an.hour >= AKSAM) an.toLocalDate() else an.toLocalDate().minusDays(1)

    fun ozetle(hepsi: List<Gun>, son: LocalDate): Ozet {
        val harita = hepsi.associateBy { it.gun }
        fun hafta(bitis: LocalDate) = (6L downTo 0L).map { bitis.minusDays(it).let { g -> harita[g] ?: Gun(g) } }
        val bu = hafta(son)
        val onceki = hafta(son.minusDays(7))
        fun olc(sec: (Gun) -> Int): Olcu? {
            val a = bu.map(sec).filter { it > 0 }
            val o = onceki.map(sec).filter { it > 0 }
            if (a.isEmpty()) return null
            val ort = a.average().roundToInt()
            return Olcu(ort, if (a.size >= EN_AZ_GUN && o.size >= EN_AZ_GUN) ort - o.average().roundToInt() else null)
        }
        return Ozet(bu, olc { it.adim }, olc { it.uykuDk }, olc { it.nabiz }, olc { it.enerji })
    }

    fun metin(o: Ozet, dil: Locale, yazi: (Int, Array<Any>) -> String): String {
        val sayi = NumberFormat.getIntegerInstance(dil)
        fun ekle(satir: String, fark: Int?, bicim: (Int) -> String = sayi::format) = when {
            fark == null -> satir
            fark == 0 -> "$satir (=)"
            else -> "$satir (${if (fark > 0) "+" else "−"}${bicim(abs(fark))})"
        }
        fun sure(dk: Int) = if (dk >= 60) yazi(R.string.kopru_hafta_sure, arrayOf(dk / 60, dk % 60)) else yazi(R.string.kopru_hafta_dakika, arrayOf(dk))
        return listOfNotNull(
            o.adim?.let { ekle(yazi(R.string.kopru_hafta_adim, arrayOf(sayi.format(it.deger))), it.fark) },
            o.uyku?.let { ekle(yazi(R.string.kopru_hafta_uyku, arrayOf(sure(it.deger))), it.fark, ::sure) },
            o.nabiz?.let { ekle(yazi(R.string.kopru_hafta_nabiz, arrayOf(it.deger)), it.fark) },
            o.enerji?.let { ekle(yazi(R.string.kopru_hafta_enerji, arrayOf(it.deger)), it.fark) }
        ).joinToString("\n")
    }

    fun metin(c: Context, o: Ozet): String = metin(o, Locale.forLanguageTag(c.getString(R.string.kopru_dil))) { id, a -> c.getString(id, *a) }

    /** Veritabanı okur, ana iş parçacığında çağrılmaz. */
    fun oku(saat: GBDevice, an: LocalDateTime = LocalDateTime.now()): Ozet? = try {
        val son = sonGun(an)
        val bolge = ZoneId.systemDefault()
        GBApplication.acquireDB().use { db ->
            val bas = son.minusDays(14).atStartOfDay(bolge).toEpochSecond().toInt()
            val bit = son.plusDays(1).atStartOfDay(bolge).toEpochSecond().toInt()
            val geceler = saat.deviceCoordinator.getSampleProvider(saat, db.daoSession)?.getAllActivitySamples(bas, bit).orEmpty()
                .filter { ActivityKind.isSleep(it.kind) && it.heartRate in 30..230 }
                // Akşam yatan da gece yarısından sonra yatan da aynı geceye düşsün
                .groupBy({ Instant.ofEpochSecond(it.timestamp + 6 * 3600L).atZone(bolge).toLocalDate() }, { it.heartRate })
                .mapValues { Enerji.geceNabzi(it.value) }
            val olagan = Enerji.olagan(geceler.values.toList())
            ozetle((0L..13L).map { g ->
                val gun = son.minusDays(g)
                val t = DailyTotals.getDailyTotalsForDevice(saat, Calendar.getInstance().apply { timeInMillis = gun.atTime(12, 0).atZone(bolge).toInstant().toEpochMilli() }, db)
                val nabiz = geceler[gun] ?: 0
                val evre = t.sleepStages
                Gun(gun, t.steps.toInt(), t.sleep.toInt(), nabiz,
                    Enerji.hesapla(Enerji.Girdi(t.sleep.toInt(), (evre[1] + evre[2]).toInt(), nabiz, olagan))?.baslangic ?: 0)
            }, son)
        }
    } catch (e: Exception) {
        LOG.warn("Haftalık özet okunamadı", e)
        null
    }

    // ---- Pazar akşamı saate gönderme ----

    private val ayarlar get() = GBApplication.getPrefs().preferences
    fun acik() = ayarlar.getBoolean(Kopru.AYAR_HAFTA, false)

    fun sonraki(an: LocalDateTime): LocalDateTime =
        an.toLocalDate().with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY)).atTime(AKSAM, 0).let { if (it > an) it else it.plusWeeks(1) }

    fun vakti(an: LocalDateTime) = an.dayOfWeek == DayOfWeek.SUNDAY && an.hour >= AKSAM

    fun kur(baglam: Context) {
        val yonetici = baglam.getSystemService<AlarmManager>() ?: return
        val niyet = PendingIntent.getBroadcast(baglam, 7302, Intent(baglam, Alici::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        yonetici.cancel(niyet)
        if (acik()) yonetici.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, sonraki(LocalDateTime.now()).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), niyet)
    }

    class Alici : BroadcastReceiver() {
        override fun onReceive(baglam: Context, niyet: Intent) {
            if (!Kopru.acik) return
            kur(baglam)
            gerekirseGonder()
        }
    }

    /** Alarmda ve her bağlantıda çağrılır; saat o an bağlı değilse gece yarısına kadar bağlanınca gider. */
    fun gerekirseGonder() {
        val an = LocalDateTime.now()
        if (!acik() || hazirlaniyor || !vakti(an) || ayarlar.getString(GITTI, null) == an.toLocalDate().toString() || Kopru.bagliSaat() == null) return
        hazirlaniyor = true
        SabahOzeti.esitleyip("haftalik-ozet", { hazirlaniyor = false }) {
            if (gonder()) ayarlar.edit { putString(GITTI, an.toLocalDate().toString()) }
        }
    }

    /** Eldeki veriyle hemen gönderir. Saat bağlı değilse ya da hiç kayıt yoksa false. */
    fun gonder(): Boolean {
        val s = Kopru.bagliSaat() ?: return false
        val o = oku(s)?.takeUnless { it.bos } ?: return false
        val c = GBApplication.getContext()
        SabahOzeti.bildir(s, c.getString(R.string.kopru_hafta), metin(c, o))
        return true
    }
}
