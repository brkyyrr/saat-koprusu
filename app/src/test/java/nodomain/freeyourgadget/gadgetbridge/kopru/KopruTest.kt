package nodomain.freeyourgadget.gadgetbridge.kopru

import androidx.core.content.edit
import nodomain.freeyourgadget.gadgetbridge.GBApplication
import nodomain.freeyourgadget.gadgetbridge.R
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
}
