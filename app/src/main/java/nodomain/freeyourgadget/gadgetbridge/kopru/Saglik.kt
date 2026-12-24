package nodomain.freeyourgadget.gadgetbridge.kopru

import nodomain.freeyourgadget.gadgetbridge.GBApplication
import nodomain.freeyourgadget.gadgetbridge.impl.GBDevice
import nodomain.freeyourgadget.gadgetbridge.model.ActivityUser
import nodomain.freeyourgadget.gadgetbridge.model.DailyTotals
import org.slf4j.LoggerFactory
import java.util.Calendar

/** Saatten gelen kayıtlardan bugünün özeti. Veritabanı okur, ana iş parçacığında çağrılmaz. */
object Saglik {
    private val LOG = LoggerFactory.getLogger(Saglik::class.java)

    /** Ölçüm yoksa değer 0'dır ve ekranda "–" görünür. */
    class Ozet(val adim: Int, val hedef: Int, val uykuDk: Int, val nabiz: Int, val nabizAni: Long, val kalori: Int, val sonKayit: Long)

    fun oku(saat: GBDevice): Ozet? = try {
        GBApplication.acquireDB().use { db ->
            val toplam = DailyTotals.getDailyTotalsForDevice(saat, Calendar.getInstance(), db)
            val simdi = (System.currentTimeMillis() / 1000).toInt()
            val gun = saat.deviceCoordinator.getSampleProvider(saat, db.daoSession)?.getAllActivitySamples(simdi - 86_400, simdi).orEmpty()
            val nabiz = gun.lastOrNull { it.heartRate in 30..230 }
            Ozet(
                toplam.steps.toInt(), ActivityUser().stepsGoal, toplam.sleep.toInt(), nabiz?.heartRate ?: 0, (nabiz?.timestamp ?: 0) * 1000L,
                (toplam.activeCalories / 1000).toInt(), (gun.lastOrNull { it.heartRate in 30..230 || it.steps > 0 }?.timestamp ?: 0) * 1000L
            )
        }
    } catch (e: Exception) {
        LOG.warn("Sağlık özeti okunamadı", e)
        null
    }
}
