package nodomain.freeyourgadget.gadgetbridge.kopru

import android.graphics.Bitmap
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isInvisible
import androidx.recyclerview.widget.RecyclerView
import nodomain.freeyourgadget.gadgetbridge.R
import nodomain.freeyourgadget.gadgetbridge.databinding.ItemKopruKadranBinding

/** Yuvarlak kadran resimleri: ana ekranda yatay şerit ([genislikDp] sabit), tam ekranda ızgara. */
class KadranListesi(private val genislikDp: Int?, private val dokununca: (Kadranlar.Kadran) -> Unit) : RecyclerView.Adapter<KadranListesi.Kutu>() {
    class Kutu(val b: ItemKopruKadranBinding) : RecyclerView.ViewHolder(b.root)

    private var liste = emptyList<Kadranlar.Kadran>()
    private val resimler = HashMap<String, Bitmap?>()

    fun yenile(gorunum: View) {
        resimler.clear()
        val hepsi = Kadranlar.liste()
        for (k in hepsi) resimler[k.id] = Kadranlar.resim(gorunum.context, k)
        liste = Kadranlar.sirala(hepsi) { resimler[it.id] != null }
        @Suppress("NotifyDataSetChanged")
        notifyDataSetChanged()
    }

    override fun getItemCount() = liste.size

    override fun onCreateViewHolder(ust: ViewGroup, tur: Int): Kutu {
        val b = ItemKopruKadranBinding.inflate(LayoutInflater.from(ust.context), ust, false)
        if (genislikDp != null) b.root.layoutParams.width = (genislikDp * ust.resources.displayMetrics.density).toInt()
        return Kutu(b)
    }

    override fun onBindViewHolder(kutu: Kutu, i: Int) {
        val k = liste[i]
        val c = kutu.b.root.context
        val resim = resimler[k.id]
        if (resim != null) kutu.b.kadranResim.setImageBitmap(resim) else kutu.b.kadranResim.setImageResource(R.drawable.kopru_kadran_bos)
        kutu.b.kadranResim.strokeColor = c.getColorStateList(if (k.secili) R.color.kopru_ana else android.R.color.transparent)
        kutu.b.kadranAd.text = ad(c, k)
        kutu.b.kadranDurum.isInvisible = !k.secili
        kutu.b.root.setOnClickListener { dokununca(k) }
    }

    companion object {
        fun ad(c: android.content.Context, k: Kadranlar.Kadran): String = k.ad.ifEmpty {
            c.getString(
                when {
                    k.foto -> R.string.kopru_kadran_foto
                    k.video -> R.string.kopru_kadran_video
                    k.kaleydoskop -> R.string.kopru_kadran_kaleydoskop
                    else -> R.string.kopru_kadran_adsiz
                }
            )
        }
    }
}
