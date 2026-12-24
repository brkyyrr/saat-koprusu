package nodomain.freeyourgadget.gadgetbridge.kopru

import nodomain.freeyourgadget.gadgetbridge.kopru.AntrenmanSayaci.Asama
import nodomain.freeyourgadget.gadgetbridge.kopru.AntrenmanSayaci.Plan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** Antrenman sayacı, ses üretici, nabız çözücü ve site kuralları. Android gerekmez. */
class UygulamalarTest {
    // ---- Antrenman ----

    @Test
    fun sureliAntrenmanAsamalariSirayla() {
        val s = AntrenmanSayaci(Plan(2, 40, 20)); s.basla(0)
        assertEquals(Asama.HAZIRLAN, s.asama); assertEquals(10_000, s.kalan(0))
        assertFalse(s.ilerle(9_999)); assertTrue(s.ilerle(10_000)); assertEquals(Asama.CALIS, s.asama)
        assertTrue(s.ilerle(50_100)); assertEquals(Asama.DINLEN, s.asama); assertEquals(19_900, s.kalan(50_100))
        assertTrue(s.ilerle(70_000)); assertEquals(Asama.CALIS to 2, s.asama to s.set)
        assertTrue(s.ilerle(110_000)); assertEquals(Asama.BITTI, s.asama); assertFalse(s.surer)
    }

    @Test
    fun telefonUyuyupGecUyanirsaDogruAsamadaOlur() {
        val s = AntrenmanSayaci(Plan(8, 20, 10)); s.basla(0)
        s.ilerle(10_000 + 30_000 * 3 + 25_000L)
        assertEquals(Asama.DINLEN to 4, s.asama to s.set)
        s.ilerle(10_000_000); assertEquals(Asama.BITTI, s.asama)
    }

    @Test
    fun duraklatmakSureyiDondurur() {
        val s = AntrenmanSayaci(Plan(1, 40, 0)); s.basla(0); s.ilerle(10_000)
        s.duraklat(20_000); assertFalse(s.ilerle(500_000)); assertEquals(30_000, s.kalan(500_000))
        s.duraklat(500_000); assertEquals(30_000, s.kalan(500_000)); assertTrue(s.ilerle(530_000)); assertEquals(Asama.BITTI, s.asama)
    }

    @Test
    fun sureDolarkenDuraklatmakSifirdaBirakmaz() {
        val s = AntrenmanSayaci(Plan(2, 5, 5)); s.basla(0); s.ilerle(10_000)
        s.duraklat(15_050); assertEquals(Asama.DINLEN, s.asama); assertEquals(4_950, s.kalan(99_000))
    }

    @Test
    fun kendiHizindaSetTusaBasincaBiter() {
        val s = AntrenmanSayaci(Plan(2, 0, 90)); s.basla(0); s.ilerle(10_000)
        assertTrue(s.kendiHizinda); assertFalse(s.ilerle(900_000))
        s.sonraki(900_000); assertEquals(Asama.DINLEN, s.asama); assertEquals(90_000, s.kalan(900_000))
        s.onceki(910_000); assertEquals(Asama.CALIS to 1, s.asama to s.set)
        s.onceki(910_500); assertEquals(1, s.set)
    }

    // ---- Ses ----

    @Test
    fun sesTemizVeTempoNabzaUyar() {
        for (v in listOf(50, 72, 140)) {
            val u = SesUretici(tohum = 1).apply { vurus = v; hareket = 1f; yukseklik = 1f }
            val t = FloatArray(44100 * 6); u.uret(t)
            assertTrue(t.all { it.isFinite() && abs(it) <= 0.86f })
            assertTrue("sessiz", t.maxOf { abs(it) } > 0.1f)
            assertTrue("$v için ${u.atis} atış", abs(u.atis - v / 10.0) <= 1.0)
        }
        assertEquals(SesUretici.EN_COK, SesUretici().apply { vurus = 999 }.vurus)
    }

    @Test
    fun nabizOlcumuCozulur() {
        assertEquals(72, NabizYayini.coz(byteArrayOf(0x00, 72)))
        assertEquals(180, NabizYayini.coz(byteArrayOf(0x16, 180.toByte(), 1, 2)))
        assertEquals(200, NabizYayini.coz(byteArrayOf(0x01, 200.toByte(), 0)))
        for (bozuk in listOf(null, byteArrayOf(), byteArrayOf(0), byteArrayOf(1, 72), byteArrayOf(0, 0), byteArrayOf(1, 0, 9))) assertNull(NabizYayini.coz(bozuk))
    }

    // ---- Site hatırlatmaları ----

    @Test
    fun siteAdresiYalniziVeTamEslesirse() {
        assertEquals("defter.ornek.com", SiteKurallari.adres(" https://Defter.ornek.com/bugun?x=1 "))
        assertEquals("klavye boşluğu", "defter.ornek.com", SiteKurallari.adres("Defter. ornek. com "))
        for (kotu in listOf(null, "", "defter", "a b.com", "javascript:x")) assertNull(SiteKurallari.adres(kotu))
        val a = "defter.ornek.com"
        for (iyi in listOf("p#https://defter.ornek.com#0task-1", "p#https://defter.ornek.com/#1x", "p#https://defter.ornek.com:443#0")) assertTrue(iyi, SiteKurallari.siteden(iyi, a))
        for (kotu in listOf(null, "", "task-1", "p#https://defter.ornek.com.kotu.net#0", "p#https://kotudefter.ornek.com#0", "p#https://kotu.net#https://defter.ornek.com",
            "p#https://defter.ornek.com@kotu.net#0", "p#http://defter.ornek.com#0", "n#https://defter.ornek.com#0")) assertFalse("$kotu", SiteKurallari.siteden(kotu, a))
        assertFalse(SiteKurallari.siteden("p#https://defter.ornek.com#0", null))
        assertTrue(SiteKurallari.paket("org.chromium.webapk.a31966d_v2")); assertFalse(SiteKurallari.paket("org.kotu.webapk")); assertFalse(SiteKurallari.paket("com.garanti.cepsubesi"))
    }

    @Test
    fun saattenYanitDogruDugmeyeGider() {
        val d = listOf("✓ Tamamla", "⏰ 1 saat ertele")
        for (y in listOf("Bitti", "tamam", "TAMAMLA", "Yapıldı", "Done")) assertEquals(y, 0, SiteKurallari.dugme(d, y))
        for (y in listOf("Ertele", "sonra", "Snooze", "sonra tamamlarım")) assertEquals(y, 1, SiteKurallari.dugme(d, y))
        for (y in listOf(null, "", "Yoldayım", "Seni arayacağım", "x")) assertEquals(-1, SiteKurallari.dugme(d, y))
        assertEquals(-1, SiteKurallari.dugme(listOf("⏰ 1 saat ertele"), "Bitti"))
        assertEquals(1, SiteKurallari.dugme(listOf("3 saat yap", "Yarın 09:00 yap"), "yarın 09:00 yap"))
    }
}
