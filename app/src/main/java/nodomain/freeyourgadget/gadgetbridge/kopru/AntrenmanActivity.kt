package nodomain.freeyourgadget.gadgetbridge.kopru

import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.core.content.edit
import androidx.core.view.isVisible
import com.google.android.material.button.MaterialButton
import nodomain.freeyourgadget.gadgetbridge.GBApplication
import nodomain.freeyourgadget.gadgetbridge.R
import nodomain.freeyourgadget.gadgetbridge.databinding.ActivityKopruAntrenmanBinding
import nodomain.freeyourgadget.gadgetbridge.kopru.AntrenmanSayaci.Asama
import nodomain.freeyourgadget.gadgetbridge.kopru.AntrenmanSayaci.Plan

/** Antrenman planı ve çalışan sayaç. Sayaç [Antrenman] içinde sürer; bu ekran kapansa da durmaz. */
class AntrenmanActivity : KopruEkrani() {
    private lateinit var b: ActivityKopruAntrenmanBinding
    private val ayarlar get() = GBApplication.getPrefs().preferences
    private lateinit var plan: Plan

    override fun onCreate(d: Bundle?) {
        super.onCreate(d)
        b = ActivityKopruAntrenmanBinding.inflate(layoutInflater)
        yerles(b.root)
        plan = Antrenman.sayac?.takeIf { it.surer }?.plan ?: Plan(ayarlar.getInt(SET, 4), ayarlar.getInt(CALISMA, 40), ayarlar.getInt(DINLENME, 20))
        b.antrenmanGeri.setOnClickListener { finish() }
        for ((dugme, p) in listOf(b.antrenmanTabata to Plan(8, 20, 10), b.antrenmanInterval to Plan(6, 40, 20), b.antrenmanKuvvet to Plan(4, 0, 90))) {
            dugme.setOnClickListener { degistir(p) }
        }
        adim(b.antrenmanSetEksi, b.antrenmanSetArti) { y -> plan.copy(set = (plan.set + y).coerceIn(1, 30)) }
        adim(b.antrenmanCalisEksi, b.antrenmanCalisArti) { y -> plan.copy(calisma = (plan.calisma + 5 * y).coerceIn(0, 600)) }
        adim(b.antrenmanDinlenEksi, b.antrenmanDinlenArti) { y -> plan.copy(dinlenme = (plan.dinlenme + 5 * y).coerceIn(0, 600)) }
        b.antrenmanSes.isSaveEnabled = false
        b.antrenmanSes.isChecked = ayarlar.getBoolean(Antrenman.AYAR_SES, true)
        b.antrenmanSes.setOnCheckedChangeListener { _, acik -> ayarlar.edit { putBoolean(Antrenman.AYAR_SES, acik) } }
        b.antrenmanBasla.setOnClickListener { if (Antrenman.surer) Antrenman.bas(Kumanda.Tus.OYNAT) else Antrenman.basla(plan) }
        b.antrenmanOnceki.setOnClickListener { Antrenman.bas(Kumanda.Tus.ONCEKI) }
        b.antrenmanSonraki.setOnClickListener { Antrenman.bas(Kumanda.Tus.SONRAKI) }
        b.antrenmanBitir.setOnClickListener { Antrenman.bitir() }
    }

    override fun onStart() { super.onStart(); Antrenman.ekran = ::ciz; ciz() }
    override fun onStop() { Antrenman.ekran = null; super.onStop() }

    private fun adim(eksi: MaterialButton, arti: MaterialButton, yeni: (Int) -> Plan) {
        eksi.setOnClickListener { degistir(yeni(-1)) }
        arti.setOnClickListener { degistir(yeni(1)) }
    }

    private fun degistir(yeni: Plan) {
        plan = yeni
        ayarlar.edit { putInt(SET, plan.set); putInt(CALISMA, plan.calisma); putInt(DINLENME, plan.dinlenme) }
        if (Antrenman.sayac?.asama == Asama.BITTI) Antrenman.bitir()
        ciz()
    }

    private fun sureYaz(sn: Int): String = if (sn < 60) getString(R.string.kopru_saniye, sn) else Antrenman.sure(sn.toLong())

    private fun ciz() {
        val s = Antrenman.sayac?.takeIf { it.asama != Asama.HAZIR }
        val surer = s?.surer == true
        if (surer) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        b.antrenmanPlan.isVisible = !surer
        b.antrenmanKumanda.isVisible = surer
        b.antrenmanBitir.isVisible = surer
        b.antrenmanSetDeger.text = plan.set.toString()
        b.antrenmanCalisDeger.text = if (plan.calisma == 0) getString(R.string.kopru_antrenman_elle) else sureYaz(plan.calisma)
        b.antrenmanDinlenDeger.text = sureYaz(plan.dinlenme)
        b.antrenmanNot.text = saatNotu(R.string.kopru_antrenman_kullanim)
        if (s == null) {
            val toplam = plan.set * plan.calisma + (plan.set - 1) * plan.dinlenme
            b.antrenmanHalka.ayarla(getString(R.string.kopru_antrenman_toplam), Antrenman.sure(toplam.toLong()), getString(if (plan.calisma == 0) R.string.kopru_antrenman_yalniz_dinlenme else R.string.kopru_antrenman_hazirlik_not), 0f, 0)
            b.antrenmanBasla.setText(R.string.kopru_antrenman_basla)
            return
        }
        val kalan = s.kalan(SystemClock.elapsedRealtime())
        val uzunluk = 1000f * when (s.asama) { Asama.HAZIRLAN -> AntrenmanSayaci.HAZIRLIK; Asama.CALIS -> s.plan.calisma; Asama.DINLEN -> s.plan.dinlenme; else -> 1 }
        val renk = when (s.asama) { Asama.CALIS -> R.color.kopru_kadran_adim; Asama.HAZIRLAN -> R.color.kopru_kadran_yazi; else -> R.color.kopru_kadran_pil }
        val orta = when { s.asama == Asama.BITTI -> "✓"; s.kendiHizinda -> s.set.toString(); else -> Antrenman.sure((kalan + 999) / 1000) }
        b.antrenmanHalka.ayarla(Antrenman.baslik(s), orta, Antrenman.altYazi(s), if (s.asama == Asama.BITTI || s.kendiHizinda) 1f else kalan / uzunluk, renk)
        b.antrenmanBasla.setText(
            when { !surer -> R.string.kopru_antrenman_basla; s.kendiHizinda -> R.string.kopru_antrenman_set_bitti; s.duraklatildi -> R.string.kopru_antrenman_devam; else -> R.string.kopru_antrenman_duraklat }
        )
    }

    private companion object {
        const val SET = "kopru_antrenman_set"
        const val CALISMA = "kopru_antrenman_calisma"
        const val DINLENME = "kopru_antrenman_dinlenme"
    }
}
