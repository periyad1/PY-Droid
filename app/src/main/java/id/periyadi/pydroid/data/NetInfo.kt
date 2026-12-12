package id.periyadi.pydroid.data

import id.periyadi.pydroid.util.tr
import android.annotation.SuppressLint
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.telephony.TelephonyManager
import java.net.Inet4Address

data class WifiDetails(
    val ssid: String?,
    val bssid: String?,
    val rssi: Int,
    val linkMbps: Int,
    val txMbps: Int?,
    val rxMbps: Int?,
    val freqMhz: Int,
    val standard: String?,
)

data class CellDetails(val operator: String?, val level: Int?, val dbm: Int?)

data class NetDetails(
    val type: String,
    val connected: Boolean,
    val validated: Boolean,
    val metered: Boolean,
    val vpn: Boolean,
    val downKbps: Int,
    val upKbps: Int,
    val iface: String?,
    val ips: List<String>,
    val dns: List<String>,
    val gateway: String?,
    val mtu: Int?,
    val privateDns: String?,
    val wifi: WifiDetails?,
    val cell: CellDetails?,
)

object NetInfo {
    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    fun read(ctx: Context): NetDetails {
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        val net = cm.activeNetwork
        val caps = net?.let { cm.getNetworkCapabilities(it) }
        val lp = net?.let { cm.getLinkProperties(it) }

        val type = when {
            caps == null -> tr("Tidak terhubung", "Not connected")
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> tr("Seluler", "Mobile")
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH) -> "Bluetooth"
            else -> tr("Lainnya", "Other")
        }

        var wifi: WifiDetails? = null
        if (caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true) {
            val wm = ctx.applicationContext.getSystemService(WifiManager::class.java)
            val legacy: WifiInfo? = try { wm.connectionInfo } catch (_: Throwable) { null }
            val fromCaps: WifiInfo? = if (Build.VERSION.SDK_INT >= 31) caps.transportInfo as? WifiInfo else null
            val wi = fromCaps ?: legacy
            if (wi != null) {
                val ssidRaw = legacy?.ssid ?: wi.ssid
                val ssid = ssidRaw?.trim('"')?.takeIf { it.isNotBlank() && it != "<unknown ssid>" }
                val bssid = (legacy?.bssid ?: wi.bssid)?.takeIf { it != "02:00:00:00:00:00" }
                val std = if (Build.VERSION.SDK_INT >= 30) when (wi.wifiStandard) {
                    1 -> "Legacy (a/b/g)"
                    4 -> "Wi-Fi 4 (802.11n)"
                    5 -> "Wi-Fi 5 (802.11ac)"
                    6 -> "Wi-Fi 6/6E (802.11ax)"
                    7 -> "802.11ad"
                    8 -> "Wi-Fi 7 (802.11be)"
                    else -> null
                } else null
                wifi = WifiDetails(
                    ssid = ssid,
                    bssid = bssid,
                    rssi = wi.rssi,
                    linkMbps = wi.linkSpeed,
                    txMbps = wi.txLinkSpeedMbps.takeIf { it > 0 },
                    rxMbps = wi.rxLinkSpeedMbps.takeIf { it > 0 },
                    freqMhz = wi.frequency,
                    standard = std,
                )
            }
        }

        var cell: CellDetails? = null
        try {
            val tm = ctx.getSystemService(TelephonyManager::class.java)
            val ss = tm.signalStrength
            cell = CellDetails(
                operator = tm.networkOperatorName?.takeIf { it.isNotBlank() },
                level = ss?.level,
                dbm = ss?.cellSignalStrengths?.firstOrNull()?.dbm?.takeIf { it != Int.MAX_VALUE },
            )
        } catch (_: Throwable) {
        }

        val gateway = lp?.routes?.firstOrNull { it.isDefaultRoute && it.gateway != null }?.gateway?.hostAddress
        return NetDetails(
            type = type,
            connected = caps != null,
            validated = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true,
            metered = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) == false,
            vpn = caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true,
            downKbps = caps?.linkDownstreamBandwidthKbps ?: 0,
            upKbps = caps?.linkUpstreamBandwidthKbps ?: 0,
            iface = lp?.interfaceName,
            ips = lp?.linkAddresses?.map { it.address }
                ?.sortedBy { if (it is Inet4Address) 0 else 1 }
                ?.mapNotNull { it.hostAddress?.substringBefore('%') } ?: emptyList(),
            dns = lp?.dnsServers?.mapNotNull { it.hostAddress } ?: emptyList(),
            gateway = gateway,
            mtu = lp?.mtu?.takeIf { it > 0 },
            privateDns = lp?.privateDnsServerName ?: if (lp?.isPrivateDnsActive == true) tr("Otomatis", "Automatic") else null,
            wifi = wifi,
            cell = cell,
        )
    }

    fun band(freq: Int): String = when {
        freq in 2400..2500 -> tr("2,4 GHz", "2.4 GHz")
        freq in 4900..5900 -> "5 GHz"
        freq in 5925..7125 -> "6 GHz"
        freq > 0 -> "$freq MHz"
        else -> "–"
    }

    fun rssiQuality(rssi: Int): String = when {
        rssi >= -55 -> tr("Sangat kuat", "Excellent")
        rssi >= -67 -> tr("Kuat", "Good")
        rssi >= -75 -> tr("Cukup", "Fair")
        rssi >= -85 -> tr("Lemah", "Weak")
        else -> tr("Sangat lemah", "Very weak")
    }
}
