package nodomain.freeyourgadget.gadgetbridge.kopru

import nodomain.freeyourgadget.gadgetbridge.R
import nodomain.freeyourgadget.gadgetbridge.model.WeatherSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime

/** Örnek cevap Open-Meteo'nun gerçek cevabından kısaltıldı (24.12.2026). */
class HavaDurumuTest {
    private val simdi = Instant.ofEpochSecond(1798107000)
    private val json = """{"latitude":41.02,"longitude":28.94,"current":{"time":1798106400,"temperature_2m":12.9,"relative_humidity_2m":71,
        "apparent_temperature":11.4,"weather_code":3,"wind_speed_10m":6.5,"wind_direction_10m":6,"pressure_msl":1016.3},
        "hourly":{"time":[1798099200,1798106400,1798110000],"temperature_2m":[12.0,12.9,-0.6],"weather_code":[3,3,61],"precipitation_probability":[0,0,58],"uv_index":[1.5,1.55,null]},
        "daily":{"time":[1798059600,1798146000,1798232400],"weather_code":[3,80,61],"temperature_2m_max":[14.1,11.2,null],"temperature_2m_min":[8.4,7.0,6.0],
        "sunrise":[1798086420,1798172850,1798259270],"sunset":[1798119600,1798206040,1798292480],"uv_index_max":[1.6,1.2,1.0],"precipitation_probability_max":[5,58,60]}}"""

    @Test
    fun cevapSaatinBicimineCevrilir() {
        val h = HavaDurumu.cevir(json, "İstanbul", simdi)!!
        assertEquals("İstanbul", h.location)
        assertEquals(listOf(13, 11, 14, 8), listOf(h.currentTemp, h.feelsLikeTemp, h.todayMaxTemp, h.todayMinTemp).map(HavaDurumu::celsius))
        assertEquals(804, h.currentConditionCode)
        assertEquals("Bulutlu", h.currentCondition)
        assertEquals(listOf(1798106400, 1798086420, 1798119600), listOf(h.timestamp, h.sunRise, h.sunSet))
        // En yüksek sıcaklığı olmayan üçüncü gün alınmaz
        assertEquals(listOf(11 to 7), h.forecasts.map { HavaDurumu.celsius(it.maxTemp) to HavaDurumu.celsius(it.minTemp) })
        assertEquals(520, h.forecasts[0].conditionCode)
        // İki saat önceki satır alınmaz
        assertEquals(listOf(1798106400 to 13, 1798110000 to -1), h.hourly.map { it.timestamp to HavaDurumu.celsius(it.temp) })
        assertEquals(58, h.hourly[1].precipProbability)
    }

    @Test
    fun bosYaDaDundenKalanVeriKullanilmaz() {
        assertNull(HavaDurumu.cevir("{}", null, simdi))
        assertNull(HavaDurumu.cevir(json, null, simdi.plusSeconds(5 * 86_400)))
        assertNull(HavaDurumu.cevir(json, null, simdi.minusSeconds(2 * 86_400)))
        // Dünkü cevabın bugüne ait satırı bugün sayılır
        assertEquals(11, HavaDurumu.celsius(HavaDurumu.cevir(json, null, simdi.plusSeconds(86_400))!!.todayMaxTemp))
    }

    @Test
    fun kodlarVeSehirler() {
        for (i in listOf(0, 1, 2, 3, 45, 48, 51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 71, 73, 75, 77, 80, 81, 82, 85, 86, 95, 96, 99)) {
            assertTrue("$i", HavaDurumu.tur(HavaDurumu.kod(i.toDouble())) != HavaDurumu.Tur.BILINMIYOR && HavaDurumu.aciklama(i.toDouble()).isNotEmpty())
        }
        assertEquals(HavaDurumu.Tur.BILINMIYOR, HavaDurumu.tur(HavaDurumu.kod(null)))
        val s = HavaDurumu.sehirler("""{"results":[{"name":"İzmir","latitude":38.41,"longitude":27.13,"country":"Türkiye","admin1":"İzmir"},{"name":"X"}]}""")
        assertEquals(listOf(HavaDurumu.Sehir("İzmir", "İzmir, Türkiye", 38.41, 27.13)), s)
        assertTrue(HavaDurumu.sehirler("""{"generationtime_ms":0.5}""").isEmpty())
    }

    @Test
    fun sabahOzetininVakti() {
        val sekiz = LocalTime.of(8, 0)
        fun t(g: Int, s: Int, d: Int) = LocalDateTime.of(2026, 12, g, s, d)
        assertEquals(t(24, 8, 0), SabahOzeti.sonraki(t(24, 7, 59), sekiz))
        assertEquals(t(25, 8, 0), SabahOzeti.sonraki(t(24, 8, 0), sekiz))
        assertFalse(SabahOzeti.vakti(t(24, 7, 59), sekiz))
        assertTrue(SabahOzeti.vakti(t(24, 8, 0), sekiz))
        assertTrue(SabahOzeti.vakti(t(24, 11, 59), sekiz))
        assertFalse(SabahOzeti.vakti(t(24, 12, 0), sekiz))
    }

    @Test
    fun sabahOzetindeYalnizBilinenlerYazar() {
        val yaz = { id: Int, a: Array<Any> -> "$id:" + a.joinToString(",") }
        assertEquals("", SabahOzeti.metin(0, null, -1, yaz))
        assertEquals("${R.string.kopru_sabah_uyku}:7,5\n${R.string.kopru_sabah_pil_az}:20", SabahOzeti.metin(425, null, 20, yaz))
        val h = WeatherSpec().apply { location = "İzmir"; currentTemp = 283; currentCondition = "Yağmurlu"; todayMaxTemp = 285; todayMinTemp = 278 }
        assertEquals("${R.string.kopru_sabah_hava}:İzmir,10,Yağmurlu,12,5\n${R.string.kopru_sabah_pil}:64", SabahOzeti.metin(0, h, 64, yaz))
    }
}
