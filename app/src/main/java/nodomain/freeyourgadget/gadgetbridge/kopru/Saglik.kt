package nodomain.freeyourgadget.gadgetbridge.kopru

import nodomain.freeyourgadget.gadgetbridge.GBApplication
import nodomain.freeyourgadget.gadgetbridge.impl.GBDevice
import nodomain.freeyourgadget.gadgetbridge.model.ActivityKind
import nodomain.freeyourgadget.gadgetbridge.model.ActivitySample
import nodomain.freeyourgadget.gadgetbridge.model.ActivityUser
import nodomain.freeyourgadget.gadgetbridge.model.DailyTotals
import org.slf4j.LoggerFactory
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Calendar

/** Saatten gelen kayıtlardan bugünün özeti. Veritabanı okur, ana iş parçacığında çağrılmaz. */
object Saglik {
    private val LOG = LoggerFactory.getLogger(Saglik::class.java)

    /** Ölçüm yoksa değer 0'dır ve ekranda "–" görünür. */
    class Ozet(val adim: Int, val hedef: Int, val uykuDk: Int, val nabiz: Int, val nabizAni: Long, val kalori: Int, val sonKayit: Long, val enerji: Enerji.Sonuc? = null)

    fun oku(saat: GBDevice): Ozet? = try {
        GBApplication.acquireDB().use { db ->
            val toplam = DailyTotals.getDailyTotalsForDevice(saat, Calendar.getInstance(), db)
            val simdi = (System.currentTimeMillis() / 1000).toInt()
            val gun = saat.deviceCoordinator.getSampleProvider(saat, db.daoSession)?.getAllActivitySamples(simdi - 86_400, simdi).orEmpty()
            val nabiz = gun.lastOrNull { it.heartRate in 30..230 }
            Ozet(
                toplam.steps.toInt(), ActivityUser().stepsGoal, toplam.sleep.toInt(), nabiz?.heartRate ?: 0, (nabiz?.timestamp ?: 0) * 1000L,
                (toplam.activeCalories / 1000).toInt(), (gun.lastOrNull { it.heartRate in 30..230 || it.steps > 0 }?.timestamp ?: 0) * 1000L,
                enerji(toplam, gun, simdi) { saat.deviceCoordinator.getSampleProvider(saat, db.daoSession)?.getAllActivitySamples(simdi - GECMIS_SN, simdi - 86_400).orEmpty() }
            )
        }
    } catch (e: Exception) {
        LOG.warn("Sağlık özeti okunamadı", e)
        null
    }

    private const val GECMIS_SN = 15 * 86_400
    private const val GECE_KAYMASI_SN = 6 * 3600L
    /** Önceki gecelerin nabzı gün içinde değişmez; iki haftalık kayıt günde bir kez okunur. */
    @Volatile private var olagan: Pair<LocalDate, Int>? = null

    private fun uykuda(o: ActivitySample) = ActivityKind.isSleep(o.kind)
    private fun olculen(o: ActivitySample) = o.heartRate in 30..230

    internal fun enerji(toplam: DailyTotals, gun: List<ActivitySample>, simdi: Int, gecmis: () -> List<ActivitySample>): Enerji.Sonuc? {
        if (toplam.sleep < Enerji.EN_AZ_UYKU_DK) return null
        val uyku = gun.filter(::uykuda)
        val uyanma = uyku.lastOrNull()?.timestamp ?: return null
        val gece = Enerji.geceNabzi(uyku.filter(::olculen).map { it.heartRate })
        val bugun = LocalDate.now()
        val normal = olagan?.takeIf { it.first == bugun }?.second ?: Enerji.olagan(
            // Akşam yatan da gece yarısından sonra yatan da aynı geceye düşsün
            gecmis().filter { uykuda(it) && olculen(it) }
                .groupBy { Instant.ofEpochSecond(it.timestamp + GECE_KAYMASI_SN).atZone(ZoneId.systemDefault()).toLocalDate() }
                .values.map { g -> Enerji.geceNabzi(g.map { it.heartRate }) }
        ).also { olagan = bugun to it }
        val sinir = Enerji.yogunSiniri(gece, ActivityUser().age)
        val yogun = gun.filter { it.timestamp > uyanma && olculen(it) && it.heartRate >= sinir }.map { it.timestamp / 60 }.distinct().size
        val evre = toplam.sleepStages
        return Enerji.hesapla(Enerji.Girdi(toplam.sleep.toInt(), (evre[1] + evre[2]).toInt(), gece, normal, (simdi - uyanma) / 60, yogun, toplam.steps.toInt()))
    }
}
