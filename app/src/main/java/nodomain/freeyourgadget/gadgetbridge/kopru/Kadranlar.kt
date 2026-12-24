package nodomain.freeyourgadget.gadgetbridge.kopru

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.annotation.RequiresApi
import androidx.core.content.edit
import androidx.core.graphics.scale
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import nodomain.freeyourgadget.gadgetbridge.GBApplication
import nodomain.freeyourgadget.gadgetbridge.devices.huawei.packets.Watchface
import nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.HuaweiWatchfaceManager
import org.slf4j.LoggerFactory
import java.io.File
import java.io.IOException

/**
 * Saatteki kadranların listesi ve resimleri. Saat yalnız ad ve tür bildirir, resim göndermez. Resim sırasıyla:
 * kullanıcının seçtiği ya da yükleme sırasında kadran dosyasından alınan, sonra uygulamayla gelen (kendi kadranlarımız).
 */
object Kadranlar {
    private val LOG = LoggerFactory.getLogger(Kadranlar::class.java)
    const val ACTION_GELDI = "kopru.kadranlar_geldi"
    private const val AYAR_LISTE = "kopru_kadran_listesi"
    private const val RESIM_BOYU = 480

    data class Kadran(val id: String, val ad: String, val tur: Int) {
        val secili get() = tur and 1 != 0
        val fabrika get() = tur and 2 != 0
        val video get() = tur and 16 != 0
        val foto get() = tur and 32 != 0
        val kaleydoskop get() = tur and 128 != 0
    }

    /** Liste bu bağlantıda saatten geldi mi? Gelmeden seçme ve silme yapılamaz. */
    @Volatile
    var taze = false

    fun liste(): List<Kadran> = coz(GBApplication.getPrefs().preferences.getString(AYAR_LISTE, null).orEmpty())

    fun iste() {
        val saat = Kopru.bagliSaat() ?: return
        if (!saat.isBusy) GBApplication.deviceService(saat).onAppInfoReq()
    }

    /** Saatten liste geldiğinde bağlantı kodundan çağrılır. */
    @JvmStatic
    fun geldi(bilgiler: List<Watchface.InstalledWatchfaceInfo>, adlar: Map<String, String>?) {
        val yeni = bilgiler.map { Kadran(it.fileName, adlar?.get(it.fileName).orEmpty(), it.type.toInt() and 0xff) }
        GBApplication.getPrefs().preferences.edit { putString(AYAR_LISTE, yaz(yeni)) }
        taze = true
        // Saatten silinen kadranın resmi de silinir
        klasor(GBApplication.getContext()).listFiles()?.forEach { d ->
            if (yeni.none { it.id == d.nameWithoutExtension } && System.currentTimeMillis() - d.lastModified() > SILME_BEKLEME_MS) d.delete()
        }
        LocalBroadcastManager.getInstance(GBApplication.getContext()).sendBroadcast(Intent(ACTION_GELDI))
    }

    /** Uygulamadan kadran yüklenirken dosyadaki kapak resmi, saatin kadrana vereceği numarayla saklanır. */
    @JvmStatic
    fun yukleniyor(dosyaAdi: String, kapak: Bitmap?) {
        if (kapak != null) kaydet(GBApplication.getContext(), dosyaAdi.substringBefore('_'), kapak)
    }

    @JvmStatic
    fun yuklendi() {
        // Saat, yeni kadranı listeye birkaç saniye sonra ekler
        Handler(Looper.getMainLooper()).postDelayed(::iste, 3000)
    }

    fun sec(k: Kadran) = Kopru.bagliSaat()?.let { GBApplication.deviceService(it).onAppStart(HuaweiWatchfaceManager.toWatchfaceUUID(k.id), true) }

    fun sil(k: Kadran) = Kopru.bagliSaat()?.let { GBApplication.deviceService(it).onAppDelete(HuaweiWatchfaceManager.toWatchfaceUUID(k.id)) }

    // ---- Resimler ----

    private const val SILME_BEKLEME_MS = 10 * 60_000L
    private fun klasor(c: Context) = File(c.filesDir, "kadranlar")
    private fun dosya(c: Context, id: String) = File(klasor(c), id.filter(Char::isLetterOrDigit) + ".webp")

    fun resim(c: Context, k: Kadran): Bitmap? {
        dosya(c, k.id).takeIf(File::exists)?.let { d -> BitmapFactory.decodeFile(d.path)?.let { return it } }
        return try {
            c.assets.open("kadranlar/${dosyaAdi(k.ad)}.webp").use(BitmapFactory::decodeStream)
        } catch (e: IOException) {
            null
        }
    }

    /** Hareketli kadranlarımızın kısa gösterimi; yoksa null. Kullanıcı kendi resmini seçtiyse o gösterilir. */
    @RequiresApi(Build.VERSION_CODES.P)
    fun hareketli(c: Context, k: Kadran): Drawable? = if (dosya(c, k.id).exists() && !bizim(c, k)) null else try {
        ImageDecoder.decodeDrawable(ImageDecoder.createSource(c.assets, "kadranlar/hareketli/${dosyaAdi(k.ad)}.webp"))
    } catch (e: IOException) {
        null
    }

    /** Yükleme sırasında saklanan kapak, bizim kadranın kendi kapağıdır; hareketlisi yine gösterilebilir. */
    private fun bizim(c: Context, k: Kadran) = !File(klasor(c), k.id + ".kendi").exists()

    fun resimSec(c: Context, k: Kadran, adres: Uri): Boolean = try {
        val resim = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.contentResolver, adres)) { d, bilgi, _ ->
                d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                // Fotoğraf olduğu gibi açılırsa belleği doldurur
                d.setTargetSampleSize((minOf(bilgi.size.width, bilgi.size.height) / RESIM_BOYU).coerceAtLeast(1))
            }
        } else c.contentResolver.openInputStream(adres).use(BitmapFactory::decodeStream)
        kaydet(c, k.id, resim)
        File(klasor(c), k.id + ".kendi").writeText("")
        true
    } catch (e: Exception) {
        LOG.warn("Resim alınamadı", e)
        false
    }

    private fun kaydet(c: Context, id: String, resim: Bitmap) {
        val kenar = minOf(resim.width, resim.height)
        val kare = Bitmap.createBitmap(resim, (resim.width - kenar) / 2, (resim.height - kenar) / 2, kenar, kenar)
        try {
            klasor(c).mkdirs()
            dosya(c, id).outputStream().use {
                @Suppress("DEPRECATION")
                kare.scale(RESIM_BOYU, RESIM_BOYU).compress(Bitmap.CompressFormat.WEBP, 88, it)
            }
        } catch (e: IOException) {
            LOG.warn("Kadran resmi saklanamadı", e)
        }
    }

    // ---- Android'e bağlı değil, tek başına sınanır ----

    /** "Kokpit Gece" → "kokpit_gece" */
    fun dosyaAdi(ad: String): String = KopruKurallari.sadelestir(ad.trim()).replace(Regex("[^a-z0-9]+"), "_").ifEmpty { "_" }

    fun yaz(l: List<Kadran>): String = l.joinToString("\n") { "${it.id}\t${it.tur}\t${it.ad.replace(Regex("\\s+"), " ")}" }

    fun coz(s: String): List<Kadran> = s.lines().mapNotNull { satir ->
        val p = satir.split('\t', limit = 3)
        if (p.size == 3) Kadran(p[0], p[2], p[1].toIntOrNull() ?: 0) else null
    }

    /** Ekrandaki sıra: önce saatte seçili olan, sonra resmi olanlar, sonra kalanlar. Kendi içlerinde saatin sırası korunur. */
    fun sirala(l: List<Kadran>, resmiVar: (Kadran) -> Boolean): List<Kadran> = l.sortedBy { if (it.secili) 0 else if (resmiVar(it)) 1 else 2 }
}
