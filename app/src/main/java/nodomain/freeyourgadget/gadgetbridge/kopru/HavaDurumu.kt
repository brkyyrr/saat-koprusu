package nodomain.freeyourgadget.gadgetbridge.kopru

import android.content.Context
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.SystemClock
import androidx.core.net.toUri
import androidx.core.os.bundleOf
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import nodomain.freeyourgadget.gadgetbridge.GBApplication
import nodomain.freeyourgadget.gadgetbridge.model.WeatherSpec
import nodomain.freeyourgadget.gadgetbridge.model.weather.Weather
import org.slf4j.LoggerFactory
import java.time.Instant
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlin.math.roundToInt

/**
 * Saatin hava durumu. Bu uygulama internete çıkamaz; veriyi, aynı anahtarla imzalanmış "Saat Köprüsü Hava" eklentisi
 * (kaynak/hava) Open-Meteo'dan getirir. Eklenti yoksa GenericWeatherReceiver üzerinden gelen veri kullanılır.
 */
object HavaDurumu {
    private val LOG = LoggerFactory.getLogger(HavaDurumu::class.java)
    const val PAKET = "com.brkyyrr.saatkoprusu.hava"
    private const val KELVIN = 273
    private const val GUN_SN = 86_400L
    /** Bundan eski veri saate gitmez */
    private const val EN_ESKI_SN = 12 * 3600L
    /** Saat sorduğunda bundan yeni veri varsa eklenti beklenmez */
    private const val TAZE_SN = 45 * 60L
    private const val TEKRAR_MS = 60 * 60_000L

    private val isci = Executors.newSingleThreadExecutor { Thread(it, "hava").apply { isDaemon = true } }
    private var sonGonderim = 0L
    private var sonGiden: WeatherSpec? = null

    data class Sehir(val ad: String, val bolge: String, val enlem: Double, val boylam: Double)

    fun acik(): Boolean = GBApplication.getPrefs().preferences.getBoolean(Kopru.AYAR_HAVA, true)

    fun eklentiVar(baglam: Context): Boolean = baglam.packageManager.checkSignatures(baglam.packageName, PAKET) == PackageManager.SIGNATURE_MATCH

    private fun yas(h: WeatherSpec) = System.currentTimeMillis() / 1000 - h.timestamp

    /** Ekranda ve saatte kullanılabilecek kadar yeni veri; yoksa null. */
    @JvmStatic
    fun guncel(): WeatherSpec? = Weather.getWeatherSpec()?.takeIf { acik() && yas(it) < EN_ESKI_SN }

    /** Saat hava durumunu sorduğunda çağrılır. Cevap gecikirse eldeki veri gider, yenisi gelince ayrıca yollanır. */
    @JvmStatic
    fun saatIcin(): WeatherSpec? {
        guncel()?.takeIf { yas(it) < TAZE_SN }?.let { return it }
        try {
            isci.submit { oku(GBApplication.getContext()) }.get(3, TimeUnit.SECONDS)
        } catch (e: TimeoutException) {
            LOG.info("Hava durumu gecikti")
            yenile()
        } catch (e: Exception) {
            LOG.warn("Hava durumu okunamadı", e)
        }
        return guncel()
    }

    /** Arka planda okur; yeni bir şey varsa ya da son gönderimin üstünden bir saat geçtiyse saate gönderir. */
    fun yenile(zorla: Boolean = false, bitince: (() -> Unit)? = null) {
        if (!acik()) return
        isci.execute {
            oku(GBApplication.getContext())
            val veri = guncel()
            val simdi = SystemClock.elapsedRealtime()
            if (veri != null && Kopru.bagliSaat() != null && (zorla || veri != sonGiden || simdi - sonGonderim > TEKRAR_MS)) {
                sonGiden = veri
                sonGonderim = simdi
                GBApplication.deviceService().onSendWeather()
            }
            bitince?.invoke()
        }
    }

    /** Arka planda arar; eklentiye ulaşılamazsa ya da internet yoksa null verir. */
    fun sehirAra(baglam: Context, ad: String, bitince: (List<Sehir>?) -> Unit) = isci.execute {
        bitince(runCatching { cagir(baglam, "ara", ad)?.getString("json")?.let(::sehirler) }.getOrNull())
    }

    /** Şehri kaydeder, havasını getirip saate gönderir. */
    fun sehirSec(baglam: Context, s: Sehir, bitince: () -> Unit) {
        isci.execute {
            if (cagir(baglam, "sec", null, bundleOf("ad" to s.ad, "enlem" to s.enlem, "boylam" to s.boylam)) != null) Weather.setWeatherSpec(emptyList())
        }
        yenile(zorla = true, bitince)
    }

    private fun cagir(baglam: Context, ne: String, arg: String? = null, ek: Bundle? = null): Bundle? {
        if (!eklentiVar(baglam)) return null
        return try {
            baglam.contentResolver.call("content://$PAKET".toUri(), ne, arg, ek)
        } catch (e: RuntimeException) {
            LOG.warn("Hava eklentisi cevap vermedi", e)
            null
        }
    }

    private fun oku(baglam: Context) {
        if (!acik()) return
        val yeni = try {
            cagir(baglam, "veri")?.let { b -> b.getString("json")?.let { cevir(it, b.getString("ad"), Instant.now()) } }
        } catch (e: RuntimeException) {
            LOG.warn("Hava durumu çözülemedi", e)
            null
        } ?: return
        if (Weather.getWeatherSpec() != yeni) Weather.setWeatherSpec(listOf(yeni))
    }

    // ---- Çeviri: Android'e bağlı değil, tek başına sınanır ----

    private fun JsonObject.liste(ad: String): JsonArray = getAsJsonArray(ad) ?: JsonArray()
    private fun JsonArray.sayi(i: Int): Double? = if (i in 0 until size()) get(i).sayi() else null
    private fun JsonElement?.sayi(): Double? = this?.takeIf { it.isJsonPrimitive }?.asDouble
    private fun kelvin(c: Double) = c.roundToInt() + KELVIN

    fun sehirler(json: String): List<Sehir> =
        JsonParser.parseString(json).asJsonObject.liste("results").map { it.asJsonObject }.mapNotNull { s ->
            fun yazi(a: String) = s.get(a)?.takeIf { it.isJsonPrimitive }?.asString
            Sehir(
                yazi("name") ?: return@mapNotNull null, listOfNotNull(yazi("admin2"), yazi("admin1"), yazi("country")).distinct().joinToString(", "),
                s.get("latitude").sayi() ?: return@mapNotNull null, s.get("longitude").sayi() ?: return@mapNotNull null
            )
        }

    /** Bugünün satırı yoksa null döner: dünkü tahmin bugünmüş gibi gösterilmez. */
    fun cevir(json: String, ad: String?, simdi: Instant): WeatherSpec? {
        val kok = JsonParser.parseString(json).asJsonObject
        val an = kok.getAsJsonObject("current") ?: return null
        val gun = kok.getAsJsonObject("daily") ?: return null
        val saat = kok.getAsJsonObject("hourly") ?: JsonObject()
        val sicaklik = an.get("temperature_2m").sayi() ?: return null
        val gunler = gun.liste("time").map { it.asLong }
        val bugun = gunler.indexOfLast { it <= simdi.epochSecond }
        if (bugun < 0 || simdi.epochSecond - gunler[bugun] >= GUN_SN) return null
        fun g(sutun: String, i: Int) = gun.liste(sutun).sayi(i)

        val h = WeatherSpec()
        h.timestamp = an.get("time")?.asInt ?: return null
        h.location = ad
        h.latitude = kok.get("latitude").sayi()?.toFloat() ?: 0f
        h.longitude = kok.get("longitude").sayi()?.toFloat() ?: 0f
        h.currentTemp = kelvin(sicaklik)
        h.feelsLikeTemp = kelvin(an.get("apparent_temperature").sayi() ?: sicaklik)
        h.todayMaxTemp = kelvin(g("temperature_2m_max", bugun) ?: sicaklik)
        h.todayMinTemp = kelvin(g("temperature_2m_min", bugun) ?: sicaklik)
        h.currentConditionCode = kod(an.get("weather_code").sayi())
        h.currentCondition = aciklama(an.get("weather_code").sayi())
        h.currentHumidity = an.get("relative_humidity_2m").sayi()?.roundToInt() ?: 0
        h.pressure = an.get("pressure_msl").sayi()?.toFloat() ?: 0f
        h.windSpeed = an.get("wind_speed_10m").sayi()?.toFloat() ?: 0f
        h.windDirection = an.get("wind_direction_10m").sayi()?.roundToInt() ?: 0
        h.uvIndex = g("uv_index_max", bugun)?.toFloat() ?: 0f
        h.precipProbability = g("precipitation_probability_max", bugun)?.roundToInt() ?: 0
        h.sunRise = g("sunrise", bugun)?.toInt() ?: 0
        h.sunSet = g("sunset", bugun)?.toInt() ?: 0
        for (i in bugun + 1 until gunler.size) {
            val d = WeatherSpec.Daily()
            d.maxTemp = kelvin(g("temperature_2m_max", i) ?: continue)
            d.minTemp = kelvin(g("temperature_2m_min", i) ?: continue)
            d.conditionCode = kod(g("weather_code", i))
            d.uvIndex = g("uv_index_max", i)?.toFloat() ?: 0f
            d.precipProbability = g("precipitation_probability_max", i)?.roundToInt() ?: 0
            d.sunRise = g("sunrise", i)?.toInt() ?: 0
            d.sunSet = g("sunset", i)?.toInt() ?: 0
            h.forecasts.add(d)
        }
        saat.liste("time").forEachIndexed { i, t ->
            if (t.asLong > simdi.epochSecond - 3600) {
                val s = WeatherSpec.Hourly()
                s.timestamp = t.asInt
                s.temp = kelvin(saat.liste("temperature_2m").sayi(i) ?: return@forEachIndexed)
                s.conditionCode = kod(saat.liste("weather_code").sayi(i))
                s.precipProbability = saat.liste("precipitation_probability").sayi(i)?.roundToInt() ?: 0
                s.uvIndex = saat.liste("uv_index").sayi(i)?.toFloat() ?: 0f
                h.hourly.add(s)
            }
        }
        return h
    }

    /** Dünya Meteoroloji Örgütü kodu → OpenWeatherMap kodu ve ekranda görünen adı */
    private val KODLAR = mapOf(
        0 to (800 to "Açık"), 1 to (801 to "Az bulutlu"), 2 to (802 to "Parçalı bulutlu"), 3 to (804 to "Bulutlu"), 45 to (741 to "Sisli"),
        48 to (741 to "Kırağılı sis"), 51 to (300 to "Hafif çisenti"), 53 to (301 to "Çisenti"), 55 to (302 to "Yoğun çisenti"),
        56 to (511 to "Donan çisenti"), 57 to (511 to "Donan çisenti"), 61 to (500 to "Hafif yağmurlu"), 63 to (501 to "Yağmurlu"),
        65 to (502 to "Kuvvetli yağmurlu"), 66 to (511 to "Donan yağmur"), 67 to (511 to "Donan yağmur"), 71 to (600 to "Hafif karlı"),
        73 to (601 to "Karlı"), 75 to (602 to "Yoğun karlı"), 77 to (600 to "Kar taneli"), 80 to (520 to "Hafif sağanak"), 81 to (521 to "Sağanak"),
        82 to (522 to "Kuvvetli sağanak"), 85 to (620 to "Kar sağanağı"), 86 to (622 to "Yoğun kar sağanağı"), 95 to (211 to "Gök gürültülü"),
        96 to (202 to "Dolulu fırtına"), 99 to (202 to "Dolulu fırtına")
    )

    fun kod(wmo: Double?): Int = KODLAR[wmo?.toInt()]?.first ?: 3200
    fun aciklama(wmo: Double?): String = KODLAR[wmo?.toInt()]?.second.orEmpty()

    fun celsius(kelvin: Int): Int = kelvin - KELVIN

    enum class Tur { GUNES, PARCALI, BULUT, SIS, YAGMUR, KAR, FIRTINA, BILINMIYOR }

    fun tur(owm: Int): Tur = when (owm) {
        800 -> Tur.GUNES
        801, 802 -> Tur.PARCALI
        803, 804 -> Tur.BULUT
        in 200..299 -> Tur.FIRTINA
        in 300..599 -> Tur.YAGMUR
        in 600..699 -> Tur.KAR
        in 700..799 -> Tur.SIS
        else -> Tur.BILINMIYOR
    }
}
