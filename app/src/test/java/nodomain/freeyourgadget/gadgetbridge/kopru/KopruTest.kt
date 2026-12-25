package nodomain.freeyourgadget.gadgetbridge.kopru

import androidx.core.content.edit
import nodomain.freeyourgadget.gadgetbridge.GBApplication
import nodomain.freeyourgadget.gadgetbridge.R
import nodomain.freeyourgadget.gadgetbridge.model.ActivityKind
import nodomain.freeyourgadget.gadgetbridge.model.ActivitySample
import nodomain.freeyourgadget.gadgetbridge.model.DailyTotals
import nodomain.freeyourgadget.gadgetbridge.model.NotificationSpec
import nodomain.freeyourgadget.gadgetbridge.test.TestBase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Kapı ve içerik kuralları, uygulamanın gerçek ayar deposuyla. */
class KopruTest : TestBase() {
    private val ayarlar get() = GBApplication.getPrefs().preferences
    private val mms = "com.google.android.apps.messaging"

    private fun bildirim(paket: String, baslik: String, metin: String) = NotificationSpec(
        title = baslik, body = metin, sourceAppId = paket,
        attachedActions = arrayListOf(NotificationSpec.Action(title = "Kopyala 482913"))
    )

    @Test
    fun bankaBildirimiKapidanGecmezVeSayilir() {
        val once = Kopru.sayac().second
        assertFalse(Kopru.kapi("com.garanti.cepsubesi"))
        assertFalse(Kopru.kapi(null))
        assertTrue(Kopru.kapi("com.whatsapp"))
        assertEquals(once + 2, Kopru.sayac().second)
        assertFalse(Kopru.icerik(bildirim("com.garanti.cepsubesi", "Garanti", "Merhaba")))
    }

    @Test
    fun anahtarKapaliysaUygulamaGecmez() {
        ayarlar.edit(commit = true) { putBoolean(Kopru.AYAR_WHATSAPP, false) }
        assertFalse(Kopru.kapi("com.whatsapp"))
        assertTrue(Kopru.kapi(mms))
        ayarlar.edit(commit = true) { putBoolean(Kopru.AYAR_WHATSAPP, true) }
        assertTrue(Kopru.kapi("com.whatsapp"))
    }

    @Test
    fun haritalarAcilmadanGecmezVeOlduguGibiHicAktarilmaz() {
        val h = "com.google.android.apps.maps"
        ayarlar.edit(commit = true) { remove(Kopru.AYAR_YOL) }
        assertFalse(Kopru.kapi(h))
        ayarlar.edit(commit = true) { putBoolean(Kopru.AYAR_YOL, true) }
        assertTrue(Kopru.kapi(h))
        assertFalse(Kopru.icerik(bildirim(h, "Ayşe konumunu paylaştı", "Gör")))
        ayarlar.edit(commit = true) { remove(Kopru.AYAR_YOL) }
    }

    @Test
    fun hatirlatmaKaydiYazilipOkunurBozukKayitCokertmez() {
        val c = GBApplication.getContext()
        Hatirlatma.ilacYaz(c, null, "Hap \"A\"", listOf(java.time.LocalTime.of(21, 0), java.time.LocalTime.of(9, 0)))
        Hatirlatma.suYaz(c, Hatirlatma.plan().su.copy(acik = true))
        val i = Hatirlatma.plan().ilaclar.single()
        val doz = HatirlatmaKurallari.Doz(i.no, Hatirlatma.simdi().withNano(0))
        Hatirlatma.yanitla(c, listOf(doz), HatirlatmaKurallari.Yanit.ALDI)
        val p = Hatirlatma.plan()
        assertEquals(p, Hatirlatma.coz(Hatirlatma.yaz(p)))
        assertEquals(java.time.LocalTime.of(9, 0), i.saatler[0])
        assertTrue(p.durumlar[doz]?.alindi != null)
        assertEquals(3, Hatirlatma.cevaplar().size)
        assertFalse(Hatirlatma.yanit(123456, "Aldım"))
        Hatirlatma.ilacSil(c, i.no)
        Hatirlatma.suYaz(c, Hatirlatma.plan().su.copy(acik = false))
        assertTrue(Hatirlatma.cevaplar().isEmpty())
        assertFalse(Hatirlatma.coz("bozuk").acik)
    }

    /** Saat kaydı: yalnız vakti, türü ve nabzı olan örnek */
    private fun kayit(an: Int, tur: ActivityKind, nabiz: Int): ActivitySample = java.lang.reflect.Proxy.newProxyInstance(
        javaClass.classLoader, arrayOf(ActivitySample::class.java)
    ) { _, m, _ -> when (m.name) { "getTimestamp" -> an; "getKind" -> tur; "getHeartRate" -> nabiz; else -> 0 } } as ActivitySample

    @Test
    fun enerjiSaatKayitlarindanHesaplanir() {
        val simdi = (System.currentTimeMillis() / 1000).toInt()
        val uyanma = simdi - 3 * 3600
        fun gece(son: Int, nabiz: Int) = (0 until 480).map { kayit(son - (479 - it) * 60, if (it % 3 == 0) ActivityKind.DEEP_SLEEP else ActivityKind.LIGHT_SLEEP, nabiz) }
        // Uyandıktan sonra 20 dakika yüksek nabız
        val gun = gece(uyanma, 56) + (1..60).map { kayit(uyanma + it * 60, ActivityKind.ACTIVITY, if (it <= 20) 170 else 80) }
        val toplam = DailyTotals(2000, 0, longArrayOf(280, 160, 40, 0), 0, 0)
        val gecmis = (1..5).flatMap { gece(uyanma - it * 86_400, 52) }
        val e = Saglik.enerji(toplam, gun, simdi) { gecmis }!!
        assertEquals(480, e.girdi.uykuDk); assertEquals(200, e.girdi.derinRemDk)
        assertEquals(56, e.girdi.geceNabzi); assertEquals(52, e.girdi.olaganNabiz)
        assertEquals(20, e.girdi.yogunDk); assertEquals(180, e.girdi.uyanikDk)
        assertEquals(90, e.baslangic); assertEquals(74, e.puan)
        assertEquals(null, Saglik.enerji(DailyTotals(), gun, simdi) { gecmis })
        assertEquals(null, Saglik.enerji(toplam, emptyList(), simdi) { gecmis })
    }

    @Test
    fun smsKoduGizlenirVeDugmelerSilinir() {
        val s = bildirim(mms, "BANKA", "Onay kodunuz 482913")
        assertTrue(Kopru.icerik(s))
        assertEquals("BANKA", s.title)
        assertEquals(GBApplication.getContext().getString(R.string.kopru_kod_gizlendi), s.body)
        assertFalse(s.toString().contains("482913"))
    }

    @Test
    fun gizlemeKapaliysaVeyaWhatsappIseMetinKalir() {
        ayarlar.edit(commit = true) { putBoolean(Kopru.AYAR_KOD_GIZLE, false) }
        val s = bildirim(mms, "BANKA", "Onay kodunuz 482913")
        assertTrue(Kopru.icerik(s))
        assertEquals("Onay kodunuz 482913", s.body)
        ayarlar.edit(commit = true) { putBoolean(Kopru.AYAR_KOD_GIZLE, true) }
        val w = bildirim("com.whatsapp", "Annem", "Kapı kodu 1234")
        assertTrue(Kopru.icerik(w))
        assertEquals("Kapı kodu 1234", w.body)
    }

    @Test
    fun baslikBossaTamamlanirVeYalnizYanitlaIleKapatKalir() {
        val s = bildirim(mms, "", "Hassas bildirim içeriği gizlendi")
        s.attachedActions = arrayListOf(
            NotificationSpec.Action(NotificationSpec.Action.TYPE_WEARABLE_REPLY, 1, "Yanıtla"),
            NotificationSpec.Action(NotificationSpec.Action.TYPE_SYNTHETIC_DISMISS, 2, "Kapat"),
            NotificationSpec.Action(NotificationSpec.Action.TYPE_SYNTHETIC_MUTE, 3, "Sustur"),
            NotificationSpec.Action(NotificationSpec.Action.TYPE_WEARABLE_SIMPLE, 4, "Okundu")
        )
        assertTrue(Kopru.icerik(s))
        assertEquals("SMS", s.title)
        assertEquals(listOf("Yanıtla", "Kapat"), s.attachedActions?.map { it?.title })
    }

    @Test
    fun saatinBildirimiHerBaglantidaOlcumlerYalnizIlkSeferdeAcilir() {
        val a = GBApplication.getDeviceSpecificSharedPrefs("AA:BB:CC:DD:EE:FF")
        Kopru.saatVarsayilanlari(a)
        assertTrue(a.getBoolean("notification_enable", false))
        assertTrue(a.getBoolean("heartrate_automatic_enable", false))
        assertTrue(a.getBoolean("trusleep", false))
        a.edit(commit = true) { putBoolean("notification_enable", false); putBoolean("trusleep", false) }
        Kopru.saatVarsayilanlari(a)
        assertTrue(a.getBoolean("notification_enable", false))
        assertFalse(a.getBoolean("trusleep", true))
    }

    @Test
    fun engelliGondericiGitmez() {
        ayarlar.edit(commit = true) { putString(Kopru.AYAR_ENGELLI, "Garanti, akbank") }
        assertFalse(Kopru.icerik(bildirim(mms, "GARANTI BBVA", "Kampanya")))
        assertTrue(Kopru.icerik(bildirim(mms, "Annem", "Neredesin?")))
        ayarlar.edit(commit = true) { remove(Kopru.AYAR_ENGELLI) }
    }

    private val chrome = "com.android.chrome"
    private val etiket = "p#https://defter.ornek.com#0task-1"

    private fun hatirlatma() = bildirim(chrome, "🔔 Fatura", "🕒 15 dk sonra").apply {
        attachedActions = arrayListOf(
            NotificationSpec.Action(NotificationSpec.Action.TYPE_SYNTHETIC_DISMISS, 0, "Kapat"),
            NotificationSpec.Action(NotificationSpec.Action.TYPE_CUSTOM_SIMPLE, 162, "✓ Tamamla"),
            NotificationSpec.Action(NotificationSpec.Action.TYPE_CUSTOM_SIMPLE, 163, "⏰ 1 saat ertele"),
            NotificationSpec.Action(NotificationSpec.Action.TYPE_SYNTHETIC_OPEN, 0, "Aç")
        )
    }

    @Test
    fun tarayiciBildirimiYalnizYazilanSitedenGecer() {
        ayarlar.edit(commit = true) { remove(Kopru.AYAR_SITE) }
        assertFalse(Kopru.kapi(chrome, etiket)); assertFalse(Kopru.icerik(hatirlatma()))
        ayarlar.edit(commit = true) { putString(Kopru.AYAR_SITE, "defter.ornek.com") }
        assertTrue(Kopru.kapi(chrome, etiket)); assertTrue(Kopru.izinli("org.chromium.webapk.abc_v2", etiket))
        assertFalse(Kopru.kapi(chrome, "p#https://haber.ornek.com#0")); assertFalse(Kopru.kapi(chrome)); assertFalse(Kopru.kapi("com.garanti.cepsubesi", etiket))
        ayarlar.edit(commit = true) { remove(Kopru.AYAR_SITE) }
    }

    @Test
    fun hatirlatmaSaatteYanitlaIleGiderVeYanitDugmeyeCevrilir() {
        ayarlar.edit(commit = true) { putString(Kopru.AYAR_SITE, "defter.ornek.com") }
        val s = hatirlatma()
        assertTrue(Kopru.icerik(s))
        assertEquals(listOf(NotificationSpec.Action.TYPE_SYNTHETIC_DISMISS, NotificationSpec.Action.TYPE_CUSTOM_REPLY), s.attachedActions!!.map { it!!.type })
        val tutamak = s.attachedActions!![1]!!.handle.toInt()
        assertEquals(162, Kopru.siteDugmesi(tutamak, "Bitti"))
        assertEquals(163, Kopru.siteDugmesi(tutamak, "Ertele"))
        assertEquals(-1, Kopru.siteDugmesi(tutamak, "Yoldayım"))
        assertEquals("WhatsApp yanıtına dokunulmaz", 9001, Kopru.siteDugmesi(9001, "Bitti"))
        ayarlar.edit(commit = true) { remove(Kopru.AYAR_SITE) }
    }

    @Test
    fun kumandaTuslariYalnizOturumVarkenTutulur() {
        val basilan = ArrayList<Kumanda.Tus>()
        val oturum = Kumanda.Oturum { basilan.add(it) }
        val olay = nodomain.freeyourgadget.gadgetbridge.deviceevents.GBDeviceEventMusicControl.Event.NEXT
        assertFalse(Kumanda.tus(olay))
        Kumanda.basla(oturum)
        Kumanda.yaz(oturum, "Dinlen 0:20", "Set 2 / 4", true)
        assertTrue(Kumanda.tus(olay))
        assertFalse("ses tuşu telefonundur", Kumanda.tus(nodomain.freeyourgadget.gadgetbridge.deviceevents.GBDeviceEventMusicControl.Event.VOLUMEUP))
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertEquals(listOf(Kumanda.Tus.SONRAKI), basilan)
        assertEquals("Dinlen 0:20", Kumanda.parca().track)
        Kumanda.bitir { }
        assertTrue("başkası kapatamaz", Kumanda.acik)
        Kumanda.bitir(oturum)
        assertFalse(Kumanda.acik); assertFalse(Kumanda.tus(olay))
    }
}
