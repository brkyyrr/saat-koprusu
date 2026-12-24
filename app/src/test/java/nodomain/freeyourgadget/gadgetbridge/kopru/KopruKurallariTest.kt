package nodomain.freeyourgadget.gadgetbridge.kopru

import nodomain.freeyourgadget.gadgetbridge.kopru.AramaIzleyici.Hal
import nodomain.freeyourgadget.gadgetbridge.kopru.AramaIzleyici.Olay
import nodomain.freeyourgadget.gadgetbridge.kopru.KopruKurallari.Kaynak
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KopruKurallariTest {
    @Test
    fun yalnizIzinliUygulamalarGecer() {
        assertEquals(Kaynak.WHATSAPP, KopruKurallari.kaynak("com.whatsapp"))
        assertEquals(Kaynak.SMS, KopruKurallari.kaynak("com.google.android.apps.messaging"))
        assertEquals(Kaynak.ARAMA, KopruKurallari.kaynak("com.google.android.dialer"))
        for (p in listOf(
            null, "", "com.garanti.cepsubesi", "com.akbank.android.apps.akbank_direkt", "com.ykb.android",
            "com.pozitron.iscep", "com.ziraat.ziraatmobil", "com.google.android.gm", "com.whatsapp.sahte",
            "COM.WHATSAPP", "com.whatsapp ", "org.telegram.messenger", "android"
        )) assertNull(p, KopruKurallari.kaynak(p))
    }

    @Test
    fun dogrulamaKodlariYakalanir() {
        for (m in listOf(
            "Sayin musterimiz, 3D Secure sifreniz: 482913. Kimseyle paylasmayin.",
            "ŞİFRENİZ 4829", "Onay kodunuz: 123 456", "Doğrulama kodu 123-456",
            "Your verification code is 90210.", "G-582941 is your Google verification code",
            "Tek kullanımlık şifreniz 55667788", "1.250,00 TL tutarındaki işlem için şifre: 778812",
            "WhatsApp code 555-123", "KODUNUZ 739201 İLE GİRİŞ YAPIN", "PIN: 0042",
            "Onay kodunuz 5521'dir.", "Kod:883920", "Sifre=4471", "Dogrulama kodu-908172"
        )) assertTrue(m, KopruKurallari.kodIceriyor(m))
    }

    @Test
    fun siradanMesajlarGizlenmez() {
        for (m in listOf(
            null, "", "Akşam 19:30'da görüşürüz", "Toplantı 24.12.2026 saat 10:00",
            "Kartinizdan 1.250,00 TL harcama yapildi", "Beni 0532 123 45 67 numarasından ara",
            "Şifreyi unutmuşum, eve gelince bakarım", "Kargonuz 24/12/2026 tarihinde teslim edilecek",
            "Evin şifresi ne?", "2026 yılı takvimi hazır", "Kodak marka film aldım 1998"
        )) assertFalse(m.toString(), KopruKurallari.kodIceriyor(m))
    }

    @Test
    fun gondericiEngeliBuyukKucukVeTurkceHarfAyirmaz() {
        val liste = KopruKurallari.gondericiListesi("GARANTI, İşbankası\n ;akbank")
        assertEquals(listOf("garanti", "isbankasi", "akbank"), liste)
        assertTrue(KopruKurallari.gondericiEngelli("Garanti BBVA", liste))
        assertTrue(KopruKurallari.gondericiEngelli("ISBANKASI", liste))
        assertFalse(KopruKurallari.gondericiEngelli("Annem", liste))
        assertFalse(KopruKurallari.gondericiEngelli(null, liste))
        assertFalse(KopruKurallari.gondericiEngelli("Garanti", KopruKurallari.gondericiListesi(" , ")))
    }

    @Test
    fun gelenAramaBirKezBildirilir() {
        val a = AramaIzleyici()
        assertEquals(Olay.GELEN, a.bildirim("k", Hal.CALIYOR))
        assertNull(a.bildirim("k", Hal.CALIYOR))
        assertEquals(Olay.BASLADI, a.bildirim("k", Hal.KONUSULUYOR))
        assertNull(a.bildirim("k", Hal.KONUSULUYOR))
        assertEquals(Olay.BITTI, a.kalkti("k"))
        assertNull(a.kalkti("k"))
    }

    @Test
    fun acilmayanVeGidenAramalar() {
        val a = AramaIzleyici()
        assertEquals(Olay.GELEN, a.bildirim("k", Hal.CALIYOR))
        assertEquals(Olay.BITTI, a.kalkti("k"))
        assertNull(a.bildirim("giden", Hal.KONUSULUYOR))
        assertNull(a.kalkti("giden"))
        assertNull(a.bildirim("k", Hal.DIGER))
    }

    @Test
    fun aramaAcilincaBildirimAnahtariDegisebilir() {
        val a = AramaIzleyici()
        a.bildirim("calan", Hal.CALIYOR)
        assertEquals(Olay.BASLADI, a.bildirim("suren", Hal.KONUSULUYOR))
        assertNull(a.kalkti("calan"))
        assertEquals(Olay.BITTI, a.kalkti("suren"))
    }

    @Test
    fun konusurkenIkinciAramaGosterilir() {
        val a = AramaIzleyici()
        a.bildirim("1", Hal.CALIYOR)
        a.bildirim("1", Hal.KONUSULUYOR)
        assertEquals(Olay.GELEN, a.bildirim("2", Hal.CALIYOR))
        assertEquals(Olay.BITTI, a.kalkti("2"))
    }

    @Test
    fun aramaHaliBildirimdenAnlasilir() {
        assertEquals(Hal.CALIYOR, AramaIzleyici.halBul(1, true, emptyList()))
        assertEquals(Hal.KONUSULUYOR, AramaIzleyici.halBul(2, true, listOf("Yanıtla")))
        assertEquals(Hal.CALIYOR, AramaIzleyici.halBul(0, true, listOf("Reddet", "Yanıtla")))
        assertEquals(Hal.CALIYOR, AramaIzleyici.halBul(0, true, listOf("DECLINE", "ANSWER")))
        assertEquals(Hal.KONUSULUYOR, AramaIzleyici.halBul(0, true, listOf("Hoparlör", "Aramayı sonlandır", "Kapat")))
        assertEquals(Hal.DIGER, AramaIzleyici.halBul(0, false, listOf("Yanıtla")))
        assertEquals(Hal.DIGER, AramaIzleyici.halBul(0, true, listOf(null, "Mesaj")))
    }
}
