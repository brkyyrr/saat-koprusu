package nodomain.freeyourgadget.gadgetbridge.kopru

import nodomain.freeyourgadget.gadgetbridge.kopru.HatirlatmaKurallari.Doz
import nodomain.freeyourgadget.gadgetbridge.kopru.HatirlatmaKurallari.Ilac
import nodomain.freeyourgadget.gadgetbridge.kopru.HatirlatmaKurallari.Plan
import nodomain.freeyourgadget.gadgetbridge.kopru.HatirlatmaKurallari.Su
import nodomain.freeyourgadget.gadgetbridge.kopru.HatirlatmaKurallari.Yanit
import nodomain.freeyourgadget.gadgetbridge.model.NavigationInfoSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Yol tarifi, enerji puanı, ilaç ve su kuralları. Android gerekmez. */
class GunlukTest {
    // ---- Yol tarifi ----

    private fun yol(b: String?, m: String?, a: String?, e: Int = -1) = YolKurallari.coz(b, m, a, e)

    @Test
    fun turkceVeIngilizceYolTarifiCozulur() {
        val t = yol("250\u00A0m", "Atatürk Blv.", "13\u00A0dk. · 4,6\u00A0km · 18:40 varış")!!
        assertEquals(250, t.mesafe); assertEquals("Atatürk Blv.", t.talimat); assertEquals("18:40", t.varis); assertEquals("4,6 km", t.kalan)
        val i = yol("0.2 mi", "High St towards Blah", "13 min · 4.6 mi · 11:55 AM ETA")!!
        assertEquals(321, i.mesafe); assertEquals("11:55 AM", i.varis); assertEquals("4.6 mi", i.kalan)
        assertEquals(1200, yol("1,2 km", "x", null)!!.mesafe)
        // Başlıkta mesafeyle talimat birlikte de gelebilir
        yol("300 m - Sağa dönün", "Gazi Cd.", "5 dk. · 2 km · 9:05")!!.let { assertEquals("Sağa dönün\nGazi Cd.", it.talimat); assertEquals("9:05", it.varis) }
        yol("Kuzeye ilerleyin", "Gazi Cd.", "5 dk. · 2 km · 9:05")!!.let { assertNull(it.mesafe); assertEquals("Kuzeye ilerleyin\nGazi Cd.", it.talimat) }
    }

    @Test
    fun simgeTaninmazsaYonYazidanBulunur() {
        val beklenen = mapOf("Sağa dönün\nGazi Cd." to NavigationInfoSpec.ACTION_TURN_RIGHT, "Turn left onto High St" to NavigationInfoSpec.ACTION_TURN_LEFT,
            "Hafif sağa dönün" to NavigationInfoSpec.ACTION_TURN_RIGHT_SLIGHTLY, "Keskin sola dönün" to NavigationInfoSpec.ACTION_TURN_LEFT_SHARPLY,
            "U dönüşü yapın" to NavigationInfoSpec.ACTION_UTURN_LEFT, "Düz devam edin" to NavigationInfoSpec.ACTION_CONTINUE, "Keep right" to NavigationInfoSpec.ACTION_KEEP_RIGHT,
            "Sol Sokak" to -1, "Sağlık Cd." to -1, "Wright Turner Rd" to -1, "" to -1)
        for ((y, e) in beklenen) assertEquals(y, e, YolKurallari.yazidanEylem(y))
        val t = YolKurallari.Takip()
        fun y(m: Int, s: String, e: Int) = YolKurallari.Yol(m, "$m m", s, e, null, null)
        assertTrue(t.gonderilsin(y(400, "A", 5), 0)); assertFalse(t.yakin); assertEquals(5, t.eylem)
        assertFalse(t.gonderilsin(y(300, "A", -1), 10_000)); assertEquals(5, t.eylem)
        assertTrue(t.gonderilsin(y(50, "A", -1), 35_000)); assertTrue(t.yakin)
        // Yeni yolda eski yön gösterilmez
        assertTrue(t.gonderilsin(y(500, "B", -1), 40_000)); assertFalse(t.yakin); assertEquals(-1, t.eylem)
    }

    /** Haritalar 26.50'nin Android 16'daki bildirimi: metin alanı boş, bütün cümle başlıkta */
    @Test
    fun android16BildirimiCozulur() {
        val b = YolKurallari.coz("Çınar Sk. yönünde ilerleyin", null, "Varış: ÖS 10:15", -1, "", 12400)!!
        assertNull(b.mesafe); assertEquals("", b.mesafeYazi); assertEquals("Çınar Sk. yönünde ilerleyin", b.talimat); assertEquals("10:15", b.varis)
        assertTrue(b.kalan!!.matches(Regex("12[.,]4 km")))
        assertEquals(NavigationInfoSpec.ACTION_CONTINUE, YolKurallari.yazidanEylem(b.talimat))
        val k = YolKurallari.coz("Gazi Cd. yönünde sağa dönün", null, "Varış: 11:42", -1, "250 m", 900)!!
        assertEquals(250, k.mesafe); assertEquals("900 m", k.kalan); assertEquals(NavigationInfoSpec.ACTION_TURN_RIGHT, YolKurallari.yazidanEylem(k.talimat))
        // Cümledeki mesafe değişince saat yeniden titremez
        val t = YolKurallari.Takip()
        fun c(s: String) = YolKurallari.coz(s, null, "Varış: 11:42", -1)!!
        assertEquals("sağa dönün", c("250 m sonra sağa dönün").talimat); assertEquals("Turn left", c("Turn left in 500 ft").talimat)
        assertTrue(t.gonderilsin(c("Gazi Cd. için 400 m sonra sağa dönün"), 0)); assertFalse(t.gonderilsin(c("Gazi Cd. için 390 m sonra sağa dönün"), 1000))
    }

    @Test
    fun yolTarifiOlmayanHaritalarBildirimiCozulmez() {
        assertNull(yol("Ayşe konumunu paylaştı", "Canlı konumu gör", null))
        assertNull(yol("Kafe nasıldı?", "Yorum yaz", "Haritalar"))
        assertNull(yol("5 mekan sana göre", "Yakınında", null))
        assertNull(yol("3 Mart etkinliği", "Yer", null))
        assertNull(yol(null, null, null))
    }

    @Test
    fun yonYazidaYoksaEklenir() {
        val y = yol("250 m", "Atatürk Blv.", "13 dk. · 4,6 km · 18:40 varış")!!
        assertEquals("250 m · Sağa dön" to "Atatürk Blv.\nVarış 18:40 · 4,6 km", YolKurallari.yazi(y, "Sağa dön", "Varış"))
        assertEquals("250 m" to "Sağa dönün\nVarış 18:40", YolKurallari.yazi(yol("250 m", "Sağa dönün", "18:40")!!, "Sağa dön", "Varış"))
        // Sokak adındaki "Sağlık" yön sayılmaz
        assertEquals("80 m · Sola dön", YolKurallari.yazi(yol("80 m", "Sağlık Sk.", null)!!, "Sola dön", "Varış").first)
        assertEquals("Kuzeye ilerleyin" to "Varış 9:05", YolKurallari.yazi(yol("Kuzeye ilerleyin", null, "9:05")!!, "", "Varış"))
    }

    @Test
    fun herDonusEnCokIkiKezTitrer() {
        val t = YolKurallari.Takip()
        // 50 km/sa: 1000 m'den dönüşe kadar her saniye bir bildirim
        val gidenler = (0..70).map { sn -> 1000 - 14 * sn }.filter { it >= 0 }.mapIndexedNotNull { sn, m ->
            m.takeIf { t.gonderilsin(YolKurallari.Yol(m, "$m m", "A Cd.", NavigationInfoSpec.ACTION_TURN_LEFT, null, null), sn * 1000L) }
        }
        assertEquals(2, gidenler.size); assertEquals(1000, gidenler[0]); assertTrue("${gidenler[1]}", gidenler[1] in 140..170)
        // Sonraki dönüş aynı yolun üstünde olsa da yenidir
        assertTrue(t.gonderilsin(YolKurallari.Yol(600, "600 m", "A Cd.", NavigationInfoSpec.ACTION_TURN_LEFT, null, null), 80_000))
        assertFalse(t.gonderilsin(YolKurallari.Yol(590, "590 m", "A Cd.", -1, null, null), 81_000))
        assertTrue(t.gonderilsin(YolKurallari.Yol(500, "500 m", "B Cd.", NavigationInfoSpec.ACTION_TURN_LEFT, null, null), 82_000))
    }

    @Test
    fun yakindaBaslayanDonusBirKezVeYuruyusteGecHatirlatilir() {
        val t = YolKurallari.Takip()
        fun y(m: Int) = YolKurallari.Yol(m, "$m m", "A Sk.", -1, null, null)
        assertTrue(t.gonderilsin(y(40), 0)); assertFalse(t.gonderilsin(y(20), 10_000)); assertFalse(t.gonderilsin(y(5), 20_000))
        t.sifirla()
        val yuruyus = (0..140).filter { sn -> t.gonderilsin(y((200 - 1.4 * sn).toInt().coerceAtLeast(0)), sn * 1000L) }.map { (200 - 1.4 * it).toInt() }
        assertEquals(2, yuruyus.size); assertTrue("$yuruyus", yuruyus[1] in 20..60)
    }

    // ---- Enerji ----

    @Test
    fun uykuKaydiYoksaPuanYok() {
        assertNull(Enerji.hesapla(Enerji.Girdi(0, 0))); assertNull(Enerji.hesapla(Enerji.Girdi(59, 20)))
        assertNotNull(Enerji.hesapla(Enerji.Girdi(60, 20)))
    }

    @Test
    fun enerjiUykuNabizVeHareketleDegisir() {
        fun p(g: Enerji.Girdi) = Enerji.hesapla(g)!!.puan
        val iyi = Enerji.Girdi(480, 200, 52, 52)
        assertEquals(100, p(iyi))
        assertTrue(p(iyi.copy(uykuDk = 300, derinRemDk = 120)) in 65..75)
        assertEquals(90, p(iyi.copy(geceNabzi = 56)))
        assertEquals(80, p(iyi.copy(geceNabzi = 90)))
        assertEquals(100, p(iyi.copy(geceNabzi = 45)))
        assertEquals(100, p(iyi.copy(olaganNabiz = 0, geceNabzi = 90)))
        val aksam = p(iyi.copy(uyanikDk = 900, adim = 8000, yogunDk = 30)); assertTrue("$aksam", aksam in 35..50)
        assertTrue(p(iyi.copy(uyanikDk = 900)) > aksam)
        assertEquals(5, p(iyi.copy(uyanikDk = 5000, adim = 90_000, yogunDk = 600)))
        assertEquals(100, Enerji.hesapla(iyi.copy(uyanikDk = 900))!!.baslangic)
    }

    @Test
    fun geceNabziTekHataliOlcumdenEtkilenmez() {
        assertEquals(0, Enerji.geceNabzi(listOf(50, 51)))
        assertEquals(52, Enerji.geceNabzi(listOf(31) + List(10) { 52 + it }))
        assertEquals(0, Enerji.olagan(listOf(50, 0, 52))); assertEquals(52, Enerji.olagan(listOf(50, 52, 58, 0)))
        assertEquals(125, Enerji.yogunSiniri(60, 30))
    }

    // ---- İlaç ve su ----

    private val gun = LocalDate.of(2026, 3, 2)
    private fun an(s: String): LocalDateTime = gun.atTime(LocalTime.parse(s))
    private val suKapali = Su(false, LocalTime.of(9, 0), LocalTime.of(21, 0), 120, an("00:00"))
    private val hap = Ilac(1, "Hap", listOf(LocalTime.of(9, 0), LocalTime.of(21, 0)), an("00:00"))
    private val plan = Plan(listOf(hap), suKapali, emptyMap())

    @Test
    fun ilacVaktindeGelirAlinincaBiter() {
        assertEquals(an("09:00"), HatirlatmaKurallari.sonraki(plan, an("08:00")))
        assertTrue(HatirlatmaKurallari.vadesi(plan, an("08:59")).isEmpty())
        val v = HatirlatmaKurallari.vadesi(plan, an("09:00")); assertEquals(listOf(Doz(1, an("09:00"))), v)
        val g = HatirlatmaKurallari.gonderildi(plan, v, an("09:00"))
        assertTrue(HatirlatmaKurallari.vadesi(g, an("09:05")).isEmpty()); assertEquals(an("09:10"), HatirlatmaKurallari.sonraki(g, an("09:00")))
        val a = HatirlatmaKurallari.alindi(g, v, an("09:03"))
        assertTrue(HatirlatmaKurallari.vadesi(a, an("09:10")).isEmpty()); assertEquals(an("21:00"), HatirlatmaKurallari.sonraki(a, an("09:10")))
        assertEquals(1 to 1, HatirlatmaKurallari.sayi(a, gun, false, an("12:00")))
        assertEquals(gun.plusDays(1).atTime(9, 0), HatirlatmaKurallari.sonraki(plan, an("21:30")))
    }

    @Test
    fun yanitsizIlacUcKezErteleYenidenBaslatir() {
        var p = plan; var kez = 0
        for (dk in 0..100) { val s = an("09:00").plusMinutes(dk.toLong()); val v = HatirlatmaKurallari.vadesi(p, s); if (v.isNotEmpty()) { kez++; p = HatirlatmaKurallari.gonderildi(p, v, s) } }
        assertEquals(3, kez)
        val e = HatirlatmaKurallari.ertele(p, listOf(Doz(1, an("09:00"))), an("11:00"))
        assertEquals(1, HatirlatmaKurallari.vadesi(e, an("11:10")).size)
        // Alınmış ilaç, gecikmiş bir Ertele ile geri dönmez
        val a = HatirlatmaKurallari.alindi(p, listOf(Doz(1, an("09:00"))), an("11:00"))
        assertEquals(a, HatirlatmaKurallari.ertele(a, listOf(Doz(1, an("09:00"))), an("11:01")))
    }

    @Test
    fun gecEklenenVeKacirilanCalmaz() {
        val p = plan.copy(ilaclar = listOf(hap.copy(eklendi = an("10:30"))))
        assertTrue(HatirlatmaKurallari.vadesi(p, an("10:30")).isEmpty()); assertEquals(an("21:00"), HatirlatmaKurallari.sonraki(p, an("10:30")))
        assertEquals(1, HatirlatmaKurallari.vadesi(plan, an("10:30")).size); assertTrue(HatirlatmaKurallari.vadesi(plan, an("11:01")).isEmpty())
        // Gece yarısını aşan hatırlatma kaybolmaz
        val gece = plan.copy(ilaclar = listOf(hap.copy(saatler = listOf(LocalTime.of(23, 30)))))
        assertEquals(1, HatirlatmaKurallari.vadesi(gece, gun.plusDays(1).atTime(0, 10)).size)
    }

    @Test
    fun suBirKezVeYalnizEnYenisiGelir() {
        val p = Plan(emptyList(), suKapali.copy(acik = true, aralikDk = 60), emptyMap())
        assertEquals(13, HatirlatmaKurallari.suSaatleri(p.su).size); assertEquals(7, HatirlatmaKurallari.suSaatleri(suKapali).size)
        assertTrue(HatirlatmaKurallari.suSaatleri(suKapali.copy(aralikDk = 0)).isEmpty())
        val v = HatirlatmaKurallari.vadesi(p, an("10:30")); assertEquals(listOf(an("10:00")), v.map { it.an })
        val g = HatirlatmaKurallari.gonderildi(p, v, an("10:30")); assertNull(g.durumlar.values.single().sonraki)
        assertEquals(an("11:00"), HatirlatmaKurallari.sonraki(g, an("10:30")))
    }

    @Test
    fun silinenIlacCalmazGecmisiKalir() {
        val v = HatirlatmaKurallari.vadesi(plan, an("09:00"))
        val g = HatirlatmaKurallari.gonderildi(plan, v, an("09:00"))
        assertTrue(HatirlatmaKurallari.beklemeyiSil(g, 1).copy(ilaclar = emptyList()).durumlar.isEmpty())
        val a = HatirlatmaKurallari.beklemeyiSil(HatirlatmaKurallari.alindi(g, v, an("09:01")), 1).copy(ilaclar = emptyList())
        assertEquals("Hap", HatirlatmaKurallari.ad(a, HatirlatmaKurallari.gunluk(a, gun).single())); assertNull(HatirlatmaKurallari.sonraki(a, an("09:02")))
        assertTrue(HatirlatmaKurallari.eskileriSil(a, gun.plusDays(91)).durumlar.isEmpty())
    }

    @Test
    fun yanitlarYanlisIsaretlemez() {
        for (y in listOf("Aldım", "ALDIM", "İçtim", "Tamam", "Taken", "Drank")) assertEquals(y, Yanit.ALDI, HatirlatmaKurallari.yanit(y))
        for (y in listOf("Ertele", "Sonra alırım", "Snooze", "Tamam, birazdan")) assertEquals(y, Yanit.ERTELE, HatirlatmaKurallari.yanit(y))
        for (y in listOf("Almadım", "İçmedim", "Not taken", "Hayır", "Yoldayım", "", null)) assertNull(y, HatirlatmaKurallari.yanit(y))
        val d = listOf(Doz(1, an("09:00")), Doz(0, an("21:30")))
        assertEquals(d, HatirlatmaKurallari.oku(HatirlatmaKurallari.yaz(d))); assertTrue(HatirlatmaKurallari.oku("bozuk;1|x").isEmpty())
    }
}
