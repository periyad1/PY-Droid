package id.periyadi.pydroid.ui.screens

import id.periyadi.pydroid.util.tr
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
            SectionCard(tr("Kecepatan Live", "Live Speed"), Icons.Rounded.NetworkCheck) {
                Row {
                    Column(Modifier.weight(1f)) {
                        Text(tr("↓ Unduh", "↓ Download"), color = Accent, style = MaterialTheme.typography.labelMedium)
                        Text(rate(s?.rxRate ?: 0), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(tr("↑ Unggah", "↑ Upload"), color = Violet, style = MaterialTheme.typography.labelMedium)
                        Text(rate(s?.txRate ?: 0), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                    }
                }
                val mx = ((live.rx + live.tx).maxOrNull() ?: 1f).coerceAtLeast(10_000f)
                Box {
                    Sparkline(live.rx, Accent, max = mx, modifier = Modifier.fillMaxWidth().height(90.dp))
                    Sparkline(live.tx, Violet, max = mx, fill = false, modifier = Modifier.fillMaxWidth().height(90.dp))
                }
                Hint(tr("Skala grafik: puncak ${rate(mx.toLong())} · 90 detik terakhir", "Chart scale: peak ${rate(mx.toLong())} · last 90 seconds"))
                if (s != null) InfoRow(tr("Total sejak nyala", "Total since boot"), "↓ ${s.rxTotal.bytes()}   ↑ ${s.txTotal.bytes()}")
            }
        }

        val d = details
        if (d != null) {
            item {
                SectionCard(tr("Koneksi", "Connection"), Icons.Rounded.Lan) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Dot(if (!d.connected) Danger else if (d.validated) Good else Warn)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            when {
                                !d.connected -> tr("Tidak terhubung", "Not connected")
                                d.validated -> "${d.type} · Internet OK"
                                else -> tr("${d.type} · Tanpa akses internet", "${d.type} · No internet access")
                            },
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    InfoRow(tr("Berbayar per kuota", "Metered"), if (d.metered) "Ya" else tr("Tidak", "No"))
                    InfoRow("VPN", if (d.vpn) tr("Aktif", "Active") else tr("Tidak", "No"))
                    if (d.downKbps > 0) InfoRow(tr("Estimasi bandwidth", "Estimated bandwidth"), "↓ ${d.downKbps / 1000} Mbps  ↑ ${d.upKbps / 1000} Mbps")
                    d.iface?.let { InfoRow(tr("Antarmuka", "Interface"), it) }
                    d.ips.forEachIndexed { i, ip -> InfoRow(if (i == 0) tr("Alamat IP", "IP address") else "", ip) }
                    d.gateway?.let { InfoRow("Gateway", it) }
                    d.dns.forEachIndexed { i, dns -> InfoRow(if (i == 0) "DNS" else "", dns) }
                    d.privateDns?.let { InfoRow(tr("DNS pribadi", "Private DNS"), it) }
                    d.mtu?.let { InfoRow("MTU", "$it") }
                }
            }
            d.wifi?.let { w ->
                item {
                    SectionCard("Wi-Fi", Icons.Rounded.Wifi) {
                        InfoRow("SSID", w.ssid ?: if (hasLoc) tr("(tersembunyi)", "(hidden)") else tr("Perlu izin lokasi", "Needs location permission"))
                        w.bssid?.let { InfoRow("BSSID", it) }
                        InfoRow(tr("Sinyal", "Signal"), "${w.rssi} dBm · ${NetInfo.rssiQuality(w.rssi)}")
                        InfoRow(tr("Pita", "Band"), "${NetInfo.band(w.freqMhz)} (${w.freqMhz} MHz)")
                        w.standard?.let { InfoRow(tr("Standar", "Standard"), it) }
                        InfoRow(tr("Kecepatan link", "Link speed"), "${w.linkMbps} Mbps")
                        if (w.txMbps != null || w.rxMbps != null) InfoRow("Link TX / RX", "${w.txMbps ?: "–"} / ${w.rxMbps ?: "–"} Mbps")
                        if (!hasLoc) {
                            Hint(tr("Android hanya memberi nama Wi-Fi (SSID) jika aplikasi punya izin lokasi. Izin ini tidak dipakai untuk melacak lokasi.", "Android only reveals the Wi-Fi name (SSID) to apps with location permission. It is not used to track your location."))
                            FilledTonalButton(onClick = {
                                locLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                            }) { Text(tr("Izinkan untuk menampilkan SSID", "Allow to show SSID")) }
                        }
                    }
                }
            }
            d.cell?.let { c ->
                if (c.operator != null || c.dbm != null) item {
                    SectionCard(tr("Seluler", "Mobile"), Icons.Rounded.SignalCellularAlt) {
                        c.operator?.let { InfoRow("Operator", it) }
                        c.level?.let { InfoRow(tr("Level sinyal", "Signal level"), "$it / 4") }
                        c.dbm?.let { InfoRow(tr("Kekuatan", "Strength"), "$it dBm") }
                    }
                }
            }
        }
    }
}
