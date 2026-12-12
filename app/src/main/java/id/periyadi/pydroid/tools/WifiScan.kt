package id.periyadi.pydroid.tools

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.wifi.ScanResult
import android.net.wifi.WifiManager
import android.os.Build
import androidx.core.content.ContextCompat
import id.periyadi.pydroid.util.tr
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

data class Ap(
    val ssid: String,
    val bssid: String,
    val rssi: Int,
    val freq: Int,
    val channel: Int,
    val band: Int, // 2, 5, 6 (GHz)
    val widthMhz: Int,
    val centerFreq: Int,
    val standard: String?,
    val security: String,
    val connected: Boolean,
)

data class WifiScanState(
    val aps: List<Ap> = emptyList(),
    val scanning: Boolean = false,
    val lastScan: Long = 0L,
    val throttled: Boolean = false,
    val error: String? = null,
)

object WifiScan {
    val state = MutableStateFlow(WifiScanState())
    private var receiver: BroadcastReceiver? = null

    fun channelOf(freq: Int): Int = when {
        freq == 2484 -> 14
        freq in 2412..2472 -> (freq - 2407) / 5
        freq in 5150..5925 -> (freq - 5000) / 5
        freq in 5955..7115 -> (freq - 5950) / 5
        else -> 0
    }

    fun bandOf(freq: Int): Int = when {
        freq < 3000 -> 2
        freq < 5930 -> 5
        else -> 6
    }

    private fun width(r: ScanResult): Int = when (r.channelWidth) {
        ScanResult.CHANNEL_WIDTH_40MHZ -> 40
        ScanResult.CHANNEL_WIDTH_80MHZ -> 80
        ScanResult.CHANNEL_WIDTH_160MHZ, ScanResult.CHANNEL_WIDTH_80MHZ_PLUS_MHZ -> 160
        5 -> 320
        else -> 20
    }

    private fun security(caps: String): String = when {
        caps.contains("SAE") && caps.contains("PSK") -> "WPA2/WPA3"
        caps.contains("SAE") -> "WPA3"
        caps.contains("OWE") -> "OWE"
        caps.contains("EAP") -> "WPA-Enterprise"
        caps.contains("WPA2") || caps.contains("RSN") -> "WPA2"
        caps.contains("WPA") -> "WPA"
        caps.contains("WEP") -> "WEP"
        else -> tr("Terbuka", "Open")
    }

    @Suppress("DEPRECATION")
    @SuppressLint("MissingPermission")
    private fun read(ctx: Context) {
        val wm = ctx.applicationContext.getSystemService(WifiManager::class.java)
        val connected = try { wm.connectionInfo?.bssid } catch (_: Throwable) { null }
        val list = try { wm.scanResults } catch (e: SecurityException) {
            state.update { it.copy(error = tr("Izin lokasi diperlukan", "Location permission required")) }; return
        }
        val aps = list.map { r ->
            val ssid = if (Build.VERSION.SDK_INT >= 33) r.wifiSsid?.toString()?.trim('"') ?: "" else r.SSID ?: ""
            val std = if (Build.VERSION.SDK_INT >= 30) when (r.wifiStandard) {
                4 -> "Wi-Fi 4"; 5 -> "Wi-Fi 5"; 6 -> "Wi-Fi 6/6E"; 8 -> "Wi-Fi 7"; 1 -> "Legacy"; else -> null
            } else null
            Ap(
                ssid = ssid,
                bssid = r.BSSID ?: "",
                rssi = r.level,
                freq = r.frequency,
                channel = channelOf(r.frequency),
                band = bandOf(r.frequency),
                widthMhz = width(r),
                centerFreq = if (r.centerFreq0 > 0) r.centerFreq0 else r.frequency,
                standard = std,
                security = security(r.capabilities ?: ""),
                connected = connected != null && connected.equals(r.BSSID, true),
            )
        }.sortedByDescending { it.rssi }
        state.update { it.copy(aps = aps, scanning = false, lastScan = System.currentTimeMillis(), error = null) }
    }

    /** Mulai mendengar hasil scan (panggil saat layar tampil). */
    fun start(ctx: Context) {
        if (receiver != null) return
        val app = ctx.applicationContext
        receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                val ok = i.getBooleanExtra(WifiManager.EXTRA_RESULTS_UPDATED, true)
                read(app)
                if (!ok) state.update { it.copy(throttled = true) }
            }
        }
        ContextCompat.registerReceiver(
            app, receiver, IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION), ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        read(app)
        scan(app)
    }

    fun stop(ctx: Context) {
        receiver?.let { runCatching { ctx.applicationContext.unregisterReceiver(it) } }
        receiver = null
    }

    @Suppress("DEPRECATION")
    fun scan(ctx: Context) {
        val wm = ctx.applicationContext.getSystemService(WifiManager::class.java)
        if (!wm.isWifiEnabled) {
            state.update { it.copy(error = tr("Wi-Fi sedang mati — nyalakan untuk memindai.", "Wi-Fi is off — turn it on to scan.")) }
            return
        }
        val ok = try { wm.startScan() } catch (_: Throwable) { false }
        state.update { it.copy(scanning = ok, throttled = !ok) }
        if (!ok) read(ctx) // tetap tampilkan hasil scan terakhir dari sistem
    }

    /** Skor kepadatan per kanal: jumlah AP yang tumpang tindih, diberi bobot sinyal. */
    fun congestion(aps: List<Ap>, band: Int, channel: Int): Double {
        val centerF = when (band) {
            2 -> if (channel == 14) 2484 else 2407 + channel * 5
            5 -> 5000 + channel * 5
            else -> 5950 + channel * 5
        }
        return aps.filter { it.band == band }.sumOf { ap ->
            val half = ap.widthMhz / 2 + 10
            if (kotlin.math.abs(ap.centerFreq - centerF) < half) ((ap.rssi + 100).coerceAtLeast(1)) / 70.0 else 0.0
        }
    }

    fun candidateChannels(band: Int): List<Int> = when (band) {
        2 -> listOf(1, 6, 11)
        5 -> listOf(36, 40, 44, 48, 149, 153, 157, 161)
        else -> listOf(5, 21, 37, 53, 69, 85)
    }
}
