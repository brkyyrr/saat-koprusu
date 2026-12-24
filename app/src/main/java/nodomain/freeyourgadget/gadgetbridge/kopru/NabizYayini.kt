package nodomain.freeyourgadget.gadgetbridge.kopru

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import androidx.core.content.getSystemService
import org.slf4j.LoggerFactory
import java.util.UUID

/**
 * Saatin "Nabız verisi yayını" ayarı açıkken yaydığı standart Bluetooth nabız bilgisini okur (servis 180D).
 * Saat Köprüsü'nün saatle olan asıl bağlantısından ayrıdır; hiçbir şey kaydetmez.
 */
@SuppressLint("MissingPermission")
class NabizYayini(private val baglam: Context, private val durum: (Durum) -> Unit, private val nabiz: (Int) -> Unit) {
    enum class Durum { KAPALI, ARANIYOR, BULUNAMADI, BAGLI, KOPTU, BLUETOOTH_KAPALI }

    private val ana = Handler(Looper.getMainLooper())
    private val yonetici = baglam.getSystemService<BluetoothManager>()
    private var gatt: BluetoothGatt? = null
    private var tariyor = false
    private val sureBitti = Runnable { if (tariyor) { taramayiBitir(); durum(Durum.BULUNAMADI) } }

    private val tarama = object : ScanCallback() {
        override fun onScanResult(tur: Int, sonuc: ScanResult) { ana.post { if (tariyor) { taramayiBitir(); baglan(sonuc.device) } } }
        override fun onScanFailed(kod: Int) { LOG.warn("Nabız yayını aranamadı: {}", kod); ana.post { tariyor = false; durum(Durum.BULUNAMADI) } }
    }

    /** Bluetooth izni çağırandan önce alınmış olmalıdır. */
    fun basla() {
        dur()
        val tarayici = yonetici?.adapter?.takeIf { it.isEnabled }?.bluetoothLeScanner ?: return durum(Durum.BLUETOOTH_KAPALI)
        try {
            tarayici.startScan(
                listOf(ScanFilter.Builder().setServiceUuid(ParcelUuid(SERVIS)).build()),
                ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), tarama
            )
        } catch (e: RuntimeException) {
            LOG.warn("Nabız yayını aranamadı", e)
            return durum(Durum.BULUNAMADI)
        }
        tariyor = true
        durum(Durum.ARANIYOR)
        ana.postDelayed(sureBitti, ARAMA_MS)
    }

    fun dur() {
        taramayiBitir()
        gatt?.let { it.disconnect(); it.close() }
        gatt = null
    }

    private fun taramayiBitir() {
        ana.removeCallbacks(sureBitti)
        if (!tariyor) return
        tariyor = false
        try { yonetici?.adapter?.bluetoothLeScanner?.stopScan(tarama) } catch (e: RuntimeException) { LOG.warn("Arama durdurulamadı", e) }
    }

    private fun baglan(cihaz: BluetoothDevice) {
        gatt = cihaz.connectGatt(baglam, false, dinleyici, BluetoothDevice.TRANSPORT_LE)
    }

    @Suppress("DEPRECATION")
    private val dinleyici = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, sonuc: Int, hal: Int) {
            if (hal == BluetoothProfile.STATE_CONNECTED) g.discoverServices()
            else if (hal == BluetoothProfile.STATE_DISCONNECTED) ana.post { if (gatt === g) { g.close(); gatt = null; durum(Durum.KOPTU) } }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, sonuc: Int) {
            val olcum = g.getService(SERVIS)?.getCharacteristic(OLCUM)
            val ayar = olcum?.getDescriptor(BILDIRIM_AYARI)
            if (olcum == null || ayar == null || !g.setCharacteristicNotification(olcum, true)) { g.disconnect(); return }
            ayar.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            g.writeDescriptor(ayar)
        }

        override fun onDescriptorWrite(g: BluetoothGatt, ayar: BluetoothGattDescriptor, sonuc: Int) {
            if (sonuc == BluetoothGatt.GATT_SUCCESS) ana.post { if (gatt === g) durum(Durum.BAGLI) } else g.disconnect()
        }

        @Deprecated("Android 13 öncesi için")
        override fun onCharacteristicChanged(g: BluetoothGatt, ozellik: BluetoothGattCharacteristic) {
            val deger = coz(ozellik.value) ?: return
            ana.post { if (gatt === g) nabiz(deger) }
        }
    }

    companion object {
        private val LOG = LoggerFactory.getLogger(NabizYayini::class.java)
        private const val ARAMA_MS = 25_000L
        private fun kisa(k: String) = UUID.fromString("0000$k-0000-1000-8000-00805f9b34fb")
        private val SERVIS = kisa("180d")
        private val OLCUM = kisa("2a37")
        private val BILDIRIM_AYARI = kisa("2902")

        /** Standart nabız ölçümü: ilk baytın son biti, değerin bir mi iki bayt mı olduğunu söyler. Anlamsız değerde null. */
        fun coz(veri: ByteArray?): Int? {
            if (veri == null || veri.size < 2) return null
            val iki = veri[0].toInt() and 1 == 1
            if (iki && veri.size < 3) return null
            val d = (veri[1].toInt() and 0xff) or (if (iki) (veri[2].toInt() and 0xff) shl 8 else 0)
            return d.takeIf { it in 30..230 }
        }
    }
}
