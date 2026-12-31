package nodomain.freeyourgadget.gadgetbridge.kopru

import nodomain.freeyourgadget.gadgetbridge.R
import nodomain.freeyourgadget.gadgetbridge.kopru.Haftalik.Gun
import nodomain.freeyourgadget.gadgetbridge.kopru.Haftalik.Olcu
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Locale

/** Haftalık özetin ortalamaları, vakti ve yazısı. Android gerekmez. */
class HaftalikTest {
    private val pazar = LocalDate.of(2026, 3, 8)
    private fun gunler(adim: (Long) -> Int) = (0L..13L).map { Gun(pazar.minusDays(it), adim(it), 420, 58, 70) }

    @Test
    fun oncekiHaftaylaKarsilastirilir() {
        val o = Haftalik.ozetle(gunler { if (it < 7) 9000 else 8000 }, pazar)
        assertEquals(Olcu(9000, 1000), o.adim); assertEquals(Olcu(420, 0), o.uyku)
        assertEquals(7, o.gunler.size); assertEquals(pazar.minusDays(6), o.gunler.first().gun); assertEquals(pazar, o.gunler.last().gun)
    }

    @Test
    fun olculmeyenGunOrtalamayiDusurmezAzGundeFarkYazilmaz() {
        assertEquals(Olcu(9000, null), Haftalik.ozetle(gunler { if (it < 2) 9000 else 0 }, pazar).adim)
        assertEquals(Olcu(9000, null), Haftalik.ozetle(gunler { if (it < 9) 9000 else 0 }, pazar).adim)
        assertTrue(Haftalik.ozetle(emptyList(), pazar).bos)
    }

    @Test
    fun yarimGunHaftayaGirmez() {
        assertEquals(pazar.minusDays(1), Haftalik.sonGun(pazar.atTime(19, 59)))
        assertEquals(pazar, Haftalik.sonGun(pazar.atTime(20, 0)))
    }

    @Test
    fun yalnizPazarAksamiGider() {
        val an: (Int, Int) -> LocalDateTime = { gun, saat -> pazar.plusDays(gun.toLong()).atTime(saat, 0) }
        assertEquals(an(0, 20), Haftalik.sonraki(an(-3, 21))); assertEquals(an(0, 20), Haftalik.sonraki(an(0, 19)))
        assertEquals(an(7, 20), Haftalik.sonraki(an(0, 20)))
        assertTrue(Haftalik.vakti(an(0, 23))); assertFalse(Haftalik.vakti(an(0, 19))); assertFalse(Haftalik.vakti(an(1, 0)))
    }

    @Test
    fun yaziFarkiIsaretiyleGosterir() {
        val yazi: (Int, Array<Any>) -> String = { id, a ->
            val b = when (id) {
                R.string.kopru_hafta_adim -> "Adım %s"; R.string.kopru_hafta_uyku -> "Uyku %s"; R.string.kopru_hafta_nabiz -> "Nabız %d"
                R.string.kopru_hafta_enerji -> "Enerji %d"; R.string.kopru_hafta_sure -> "%d sa %d dk"; else -> "%d dk"
            }
            b.format(*a)
        }
        val gunler = (0L..13L).map { if (it < 7) Gun(pazar.minusDays(it), 9000, 400, 58, 70) else Gun(pazar.minusDays(it), 8000, 475, 58, 0) }
        assertEquals("Adım 9.000 (+1.000)\nUyku 6 sa 40 dk (−1 sa 15 dk)\nNabız 58 (=)\nEnerji 70",
            Haftalik.metin(Haftalik.ozetle(gunler, pazar), Locale.forLanguageTag("tr"), yazi))
    }

    @Test
    fun grafikEkseniYuvarlanir() {
        assertEquals(10, GrafikGorunumu.yuvarla(0)); assertEquals(10_000, GrafikGorunumu.yuvarla(9000))
        assertEquals(20_000, GrafikGorunumu.yuvarla(10_001)); assertEquals(50, GrafikGorunumu.yuvarla(21))
    }
}
