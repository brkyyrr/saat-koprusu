package nodomain.freeyourgadget.gadgetbridge.kopru

import nodomain.freeyourgadget.gadgetbridge.kopru.Kadranlar.Kadran
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class KadranlarTest {
    @Test
    fun listeSaklanipGeriOkunur() {
        val l = listOf(Kadran("2167569981", "", 2), Kadran("123456789", "Kokpit Gece", 1), Kadran("5", "a\tb\nc", 0x90))
        assertEquals(l.dropLast(1) + Kadran("5", "a b c", 0x90), Kadranlar.coz(Kadranlar.yaz(l)))
        assertEquals(emptyList<Kadran>(), Kadranlar.coz(""))
        assertTrue(l[1].secili && l[0].fabrika && l[2].video && l[2].kaleydoskop && !l[2].foto)
    }

    @Test
    fun kendiKadranlarimizinResmiAdindanBulunur() {
        for (ad in listOf("Amber Dijital", "Girdap", "Kâşif", "Kobalt Blok", "Kokpit", "Kokpit Gece", "Meridyen", "Nabız", "Pilot", "Poyraz", "Şafak", "Saha", "Yörünge", "Cobalt Block", "Cockpit", "Cockpit Night", "Dawn", "Explorer", "Field", "Meridian", "Northeaster", "Orbit", "Pulse", "Vortex")) {
            val yol = "src/kopru/assets/kadranlar/${Kadranlar.dosyaAdi(ad)}.webp"
            assertTrue(yol, File(yol).exists() || File("app/$yol").exists())
        }
        assertEquals("_", Kadranlar.dosyaAdi(""))
    }

    @Test
    fun seciliVeResimliOlanlarOnce() {
        val l = listOf(Kadran("1", "Glacier", 0), Kadran("2", "Pilot", 0), Kadran("3", "Galactic", 1), Kadran("4", "Saha", 0))
        assertEquals(listOf("3", "2", "4", "1"), Kadranlar.sirala(l) { it.ad in setOf("Pilot", "Saha") }.map { it.id })
    }
}
