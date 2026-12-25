package nodomain.freeyourgadget.gadgetbridge.kopru

import android.os.Bundle
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.view.isVisible
import com.google.android.material.chip.Chip
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.timepicker.MaterialTimePicker
import com.google.android.material.timepicker.TimeFormat
import nodomain.freeyourgadget.gadgetbridge.R
import nodomain.freeyourgadget.gadgetbridge.databinding.ActivityKopruHatirlatmaBinding
import nodomain.freeyourgadget.gadgetbridge.databinding.ItemKopruAdimBinding
import nodomain.freeyourgadget.gadgetbridge.databinding.ItemKopruIlacBinding
import nodomain.freeyourgadget.gadgetbridge.kopru.HatirlatmaKurallari.Ilac
import nodomain.freeyourgadget.gadgetbridge.kopru.HatirlatmaKurallari.SU
import nodomain.freeyourgadget.gadgetbridge.kopru.HatirlatmaKurallari.Su
import nodomain.freeyourgadget.gadgetbridge.kopru.HatirlatmaKurallari.Yanit
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** İlaç ve su: bugünün listesi, ilaçlar, su düzeni ve son yedi gün. */
class HatirlatmaActivity : KopruEkrani() {
    private lateinit var b: ActivityKopruHatirlatmaBinding
    private var ciziliyor = false

    override fun onCreate(d: Bundle?) {
        super.onCreate(d)
        b = ActivityKopruHatirlatmaBinding.inflate(layoutInflater)
        yerles(b.root)
        b.hatirlatGeri.setOnClickListener { finish() }
        b.hatirlatIlacEkle.setOnClickListener { ilacSor(null) }
        b.hatirlatSu.isSaveEnabled = false
        b.hatirlatSu.setOnCheckedChangeListener { _, acik -> if (!ciziliyor) su { it.copy(acik = acik) } }
        b.hatirlatSuBas.setOnClickListener { saatSec(R.string.kopru_hatirlat_su_bas, plan().su.bas) { s -> suSinir { it.copy(bas = s) } } }
        b.hatirlatSuBit.setOnClickListener { saatSec(R.string.kopru_hatirlat_su_bit, plan().su.bit) { s -> suSinir { it.copy(bit = s) } } }
        b.hatirlatSuAralik.setOnClickListener {
            MaterialAlertDialogBuilder(this).setTitle(R.string.kopru_hatirlat_su_aralik)
                .setItems(ARALIKLAR.map(::aralikYaz).toTypedArray()) { _, i -> su { it.copy(aralikDk = ARALIKLAR[i]) } }
                .setNegativeButton(R.string.kopru_vazgec, null).show()
        }
        b.hatirlatDene.setOnClickListener {
            val bagli = Kopru.bagliSaat() != null
            if (bagli) Hatirlatma.ornek(this)
            Toast.makeText(this, if (bagli) R.string.kopru_deneme_gitti else R.string.kopru_once_baglan, Toast.LENGTH_SHORT).show()
        }
    }

    override fun onStart() { super.onStart(); Hatirlatma.ekran = { runOnUiThread(::ciz) }; ciz() }
    override fun onStop() { Hatirlatma.ekran = null; super.onStop() }

    private fun plan() = Hatirlatma.plan()

    private fun su(yeni: (Su) -> Su) { Hatirlatma.suYaz(this, yeni(plan().su)); ciz() }

    private fun suSinir(yeni: (Su) -> Su) {
        if (yeni(plan().su).let { it.bit <= it.bas }) Toast.makeText(this, R.string.kopru_hatirlat_su_sira, Toast.LENGTH_LONG).show() else su(yeni)
    }

    private fun aralikYaz(dk: Int): String = if (dk % 60 == 0) resources.getQuantityString(R.plurals.kopru_hatirlat_saatte, dk / 60, dk / 60) else getString(R.string.kopru_hatirlat_dakikada, dk)

    private fun satir(ana: LinearLayout, baslik: String, alt: String, dugme: String, aciklama: String, one: Boolean = false, tikla: () -> Unit) {
        val s = ItemKopruAdimBinding.inflate(layoutInflater, ana, true)
        s.adimBaslik.text = baslik
        s.adimAlt.text = alt
        s.adimAlt.isVisible = alt.isNotEmpty()
        s.adimDugme.text = dugme
        s.adimDugme.contentDescription = aciklama
        // Dolu renk yalnız şu an yanıt bekleyen satırda
        if (!one) { s.adimDugme.backgroundTintList = getColorStateList(R.color.kopru_cizgi); s.adimDugme.setTextColor(getColor(R.color.kopru_yazi)) }
        s.adimDugme.setOnClickListener { tikla() }
    }

    private fun ciz() {
        if (isDestroyed) return
        ciziliyor = true
        val p = plan()
        val an = Hatirlatma.simdi()
        val bugun = an.toLocalDate()

        b.hatirlatBugun.removeAllViews()
        val dozlar = HatirlatmaKurallari.gunluk(p, bugun)
        b.hatirlatBugunBos.isVisible = dozlar.isEmpty()
        b.hatirlatBugunBos.setText(if (p.acik) R.string.kopru_hatirlat_yarin else R.string.kopru_hatirlat_bos)
        for (z in dozlar) {
            val d = p.durumlar[z]
            val ad = if (z.no == SU) getString(R.string.kopru_hatirlat_su) else HatirlatmaKurallari.ad(p, z)
            val alindi = d?.alindi
            val alt = when {
                alindi != null -> getString(R.string.kopru_hatirlat_alindi, alindi.toLocalTime().format(BICIM))
                d?.sonraki != null && d.sonraki > an -> getString(R.string.kopru_hatirlat_yeniden, d.sonraki.toLocalTime().format(BICIM))
                z.an <= an -> getString(R.string.kopru_hatirlat_bekliyor)
                else -> ""
            }
            val dugme = getString(if (alindi != null) R.string.kopru_hatirlat_geri_al else if (z.no == SU) R.string.kopru_hatirlat_ictim else R.string.kopru_hatirlat_aldim)
            val baslik = "${z.an.toLocalTime().format(BICIM)}  $ad"
            satir(b.hatirlatBugun, baslik, alt, dugme, "$baslik, $dugme", alindi == null && z.an <= an) { Hatirlatma.yanitla(this, listOf(z), if (alindi == null) Yanit.ALDI else null) }
        }

        b.hatirlatIlaclar.removeAllViews()
        for (i in p.ilaclar) satir(b.hatirlatIlaclar, i.ad, i.saatler.joinToString(" · ") { it.format(BICIM) }, getString(R.string.kopru_hatirlat_duzenle), "${i.ad}, ${getString(R.string.kopru_hatirlat_duzenle)}") { ilacSor(i) }

        b.hatirlatSu.isChecked = p.su.acik
        b.hatirlatSuAyar.isVisible = p.su.acik
        // Yanıtlar saate ancak bir hatırlatma varken gider; ondan önce denemenin anlamı yok
        b.hatirlatDene.isVisible = p.acik
        b.hatirlatSuBas.text = getString(R.string.kopru_hatirlat_deger, getString(R.string.kopru_hatirlat_su_bas), p.su.bas.format(BICIM))
        b.hatirlatSuBit.text = getString(R.string.kopru_hatirlat_deger, getString(R.string.kopru_hatirlat_su_bit), p.su.bit.format(BICIM))
        b.hatirlatSuAralik.text = getString(R.string.kopru_hatirlat_deger, getString(R.string.kopru_hatirlat_su_aralik), aralikYaz(p.su.aralikDk))

        val gunAdi = DateTimeFormatter.ofPattern("d MMMM EEEE", Locale.forLanguageTag(getString(R.string.kopru_dil)))
        val gecmis = (0L..6L).mapNotNull { g ->
            val gun = bugun.minusDays(g)
            val (ia, it_) = HatirlatmaKurallari.sayi(p, gun, false, an)
            val (sa, st) = HatirlatmaKurallari.sayi(p, gun, true, an)
            val parca = listOfNotNull(getString(R.string.kopru_hatirlat_gecmis_ilac, ia, it_).takeIf { _ -> it_ > 0 }, getString(R.string.kopru_hatirlat_gecmis_su, sa, st).takeIf { st > 0 })
            if (parca.isEmpty()) null else "${gun.format(gunAdi)}: ${parca.joinToString(" · ")}"
        }
        b.hatirlatGecmisKart.isVisible = gecmis.isNotEmpty()
        b.hatirlatGecmis.text = gecmis.joinToString("\n")
        ciziliyor = false
    }

    private fun saatSec(baslik: Int, ilk: LocalTime, sec: (LocalTime) -> Unit) {
        val secici = MaterialTimePicker.Builder().setTimeFormat(TimeFormat.CLOCK_24H).setHour(ilk.hour).setMinute(ilk.minute)
            .setTitleText(baslik).setPositiveButtonText(R.string.kopru_kaydet).setNegativeButtonText(R.string.kopru_vazgec).build()
        secici.addOnPositiveButtonClickListener { sec(LocalTime.of(secici.hour, secici.minute)) }
        secici.show(supportFragmentManager, "saat")
    }

    private fun ilacSor(eski: Ilac?) {
        val g = ItemKopruIlacBinding.inflate(layoutInflater)
        val saatler = eski?.saatler.orEmpty().toSortedSet()
        g.ilacAd.setText(eski?.ad.orEmpty())
        fun saatleriCiz() {
            g.ilacSaatler.removeAllViews()
            for (s in saatler) g.ilacSaatler.addView(Chip(this).apply {
                text = s.format(BICIM)
                isCloseIconVisible = true
                closeIconContentDescription = getString(R.string.kopru_hatirlat_saat_sil, text)
                setOnCloseIconClickListener { saatler.remove(s); saatleriCiz() }
            })
            g.ilacSaatYok.isVisible = saatler.isEmpty()
        }
        saatleriCiz()
        g.ilacSaatEkle.setOnClickListener { saatSec(R.string.kopru_hatirlat_saat_ekle, LocalTime.of(9, 0)) { saatler.add(it); saatleriCiz() } }
        val pencere = MaterialAlertDialogBuilder(this).setTitle(if (eski == null) R.string.kopru_hatirlat_ilac_ekle else R.string.kopru_hatirlat_ilac).setView(g.root)
            .setPositiveButton(R.string.kopru_kaydet, null).setNegativeButton(R.string.kopru_vazgec, null)
            .apply { if (eski != null) setNeutralButton(R.string.kopru_hatirlat_sil) { _, _ -> Hatirlatma.ilacSil(this@HatirlatmaActivity, eski.no); ciz() } }
            .show()
        // Eksik bilgiyle pencere kapanmaz, yazılanlar kaybolmaz
        pencere.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val ad = g.ilacAd.duz()
            when {
                ad.isEmpty() -> g.ilacAd.error = getString(R.string.kopru_hatirlat_ad_gerek)
                saatler.isEmpty() -> Toast.makeText(this, R.string.kopru_hatirlat_saat_gerek, Toast.LENGTH_SHORT).show()
                else -> { Hatirlatma.ilacYaz(this, eski?.no, ad, saatler.toList()); pencere.dismiss(); ciz() }
            }
        }
    }

    private fun EditText.duz() = text.toString().replace('\n', ' ').trim().take(60)

    private companion object {
        val ARALIKLAR = listOf(60, 90, 120, 180, 240)
        val BICIM: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
    }
}
