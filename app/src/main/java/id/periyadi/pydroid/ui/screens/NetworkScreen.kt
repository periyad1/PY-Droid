package id.periyadi.pydroid.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.periyadi.pydroid.data.LiveMetrics
import id.periyadi.pydroid.data.NetDetails
import id.periyadi.pydroid.data.NetInfo
import id.periyadi.pydroid.ui.components.Dot
import id.periyadi.pydroid.ui.components.Hint
import id.periyadi.pydroid.ui.components.InfoRow
import id.periyadi.pydroid.ui.components.SectionCard
import id.periyadi.pydroid.ui.components.Sparkline
import id.periyadi.pydroid.ui.theme.Accent
import id.periyadi.pydroid.ui.theme.Danger
import id.periyadi.pydroid.ui.theme.Good
import id.periyadi.pydroid.ui.theme.Violet
import id.periyadi.pydroid.ui.theme.Warn
import id.periyadi.pydroid.util.bytes
import id.periyadi.pydroid.util.rate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun NetworkScreen() {
    val ctx = LocalContext.current
    val live by LiveMetrics.state.collectAsStateWithLifecycle()
    var permTick by remember { mutableIntStateOf(0) }
    val hasLoc = remember(permTick) {
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    }
    val locLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { permTick++ }

    val details by produceState<NetDetails?>(null, permTick) {
        while (true) {
            value = withContext(Dispatchers.IO) { runCatching { NetInfo.read(ctx) }.getOrNull() }
            delay(2000)
        }
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            val s = live.snapshot
            SectionCard("Kecepatan Live", Icons.Rounded.NetworkCheck) {
                Row {
                    Column(Modifier.weight(1f)) {
                        Text("↓ Unduh", color = Accent, style = MaterialTheme.typography.labelMedium)
                        Text(rate(s?.rxRate ?: 0), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                    }
                    Column(Modifier.weight(1f)) {
                        Text("↑ Unggah", color = Violet, style = MaterialTheme.typography.labelMedium)
                        Text(rate(s?.txRate ?: 0), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                    }
                }
                val mx = ((live.rx + live.tx).maxOrNull() ?: 1f).coerceAtLeast(10_000f)
                Box {
                    Sparkline(live.rx, Accent, max = mx, modifier = Modifier.fillMaxWidth().height(90.dp))
                    Sparkline(live.tx, Violet, max = mx, fill = false, modifier = Modifier.fillMaxWidth().height(90.dp))
                }
                Hint("Skala grafik: puncak ${rate(mx.toLong())} · 90 detik terakhir")
                if (s != null) InfoRow("Total sejak nyala", "↓ ${s.rxTotal.bytes()}   ↑ ${s.txTotal.bytes()}")
            }
        }

        val d = details
        if (d != null) {
            item {
                SectionCard("Koneksi", Icons.Rounded.Lan) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Dot(if (!d.connected) Danger else if (d.validated) Good else Warn)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            when {
                                !d.connected -> "Tidak terhubung"
                                d.validated -> "${d.type} · Internet OK"
                                else -> "${d.type} · Tanpa akses internet"
                            },
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    InfoRow("Berbayar per kuota", if (d.metered) "Ya" else "Tidak")
                    InfoRow("VPN", if (d.vpn) "Aktif" else "Tidak")
                    if (d.downKbps > 0) InfoRow("Estimasi bandwidth", "↓ ${d.downKbps / 1000} Mbps  ↑ ${d.upKbps / 1000} Mbps")
                    d.iface?.let { InfoRow("Antarmuka", it) }
                    d.ips.forEachIndexed { i, ip -> InfoRow(if (i == 0) "Alamat IP" else "", ip) }
                    d.gateway?.let { InfoRow("Gateway", it) }
                    d.dns.forEachIndexed { i, dns -> InfoRow(if (i == 0) "DNS" else "", dns) }
                    d.privateDns?.let { InfoRow("DNS pribadi", it) }
                    d.mtu?.let { InfoRow("MTU", "$it") }
                }
            }
            d.wifi?.let { w ->
                item {
                    SectionCard("Wi-Fi", Icons.Rounded.Wifi) {
                        InfoRow("SSID", w.ssid ?: if (hasLoc) "(tersembunyi)" else "Perlu izin lokasi")
                        w.bssid?.let { InfoRow("BSSID", it) }
                        InfoRow("Sinyal", "${w.rssi} dBm · ${NetInfo.rssiQuality(w.rssi)}")
                        InfoRow("Pita", "${NetInfo.band(w.freqMhz)} (${w.freqMhz} MHz)")
                        w.standard?.let { InfoRow("Standar", it) }
                        InfoRow("Kecepatan link", "${w.linkMbps} Mbps")
                        if (w.txMbps != null || w.rxMbps != null) InfoRow("Link TX / RX", "${w.txMbps ?: "–"} / ${w.rxMbps ?: "–"} Mbps")
                        if (!hasLoc) {
                            Hint("Android hanya memberi nama Wi-Fi (SSID) jika aplikasi punya izin lokasi. Izin ini tidak dipakai untuk melacak lokasi.")
                            FilledTonalButton(onClick = {
                                locLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                            }) { Text("Izinkan untuk menampilkan SSID") }
                        }
                    }
                }
            }
            d.cell?.let { c ->
                if (c.operator != null || c.dbm != null) item {
                    SectionCard("Seluler", Icons.Rounded.SignalCellularAlt) {
                        c.operator?.let { InfoRow("Operator", it) }
                        c.level?.let { InfoRow("Level sinyal", "$it / 4") }
                        c.dbm?.let { InfoRow("Kekuatan", "$it dBm") }
                    }
                }
            }
        }
    }
}
