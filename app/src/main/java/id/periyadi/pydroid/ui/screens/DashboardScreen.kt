package id.periyadi.pydroid.ui.screens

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
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.periyadi.pydroid.data.DeviceInfo
import id.periyadi.pydroid.data.LiveMetrics
import id.periyadi.pydroid.data.Snapshot
import id.periyadi.pydroid.data.thermalLabel
import id.periyadi.pydroid.ui.components.Dot
import id.periyadi.pydroid.ui.components.Hint
import id.periyadi.pydroid.ui.components.InfoRow
import id.periyadi.pydroid.ui.components.LoadingBox
import id.periyadi.pydroid.ui.components.RingGauge
import id.periyadi.pydroid.ui.components.SectionCard
import id.periyadi.pydroid.ui.components.Sparkline
import id.periyadi.pydroid.ui.components.UsageBar
import id.periyadi.pydroid.ui.theme.Accent
import id.periyadi.pydroid.ui.theme.Accent2
import id.periyadi.pydroid.ui.theme.Danger
import id.periyadi.pydroid.ui.theme.Good
import id.periyadi.pydroid.ui.theme.Violet
import id.periyadi.pydroid.ui.theme.Warn
import id.periyadi.pydroid.ui.theme.levelColor
import id.periyadi.pydroid.util.bytes
import id.periyadi.pydroid.util.duration
import id.periyadi.pydroid.util.f1
import id.periyadi.pydroid.util.ghz
import id.periyadi.pydroid.util.pct
import id.periyadi.pydroid.util.rate
import kotlin.math.abs

@Composable
fun DashboardScreen() {
    val st by LiveMetrics.state.collectAsStateWithLifecycle()
    val s = st.snapshot
    if (s == null) {
        LoadingBox("Membaca sensor…")
        return
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SectionCard("Ringkasan", Icons.Rounded.Speed, trailing = {
                Text("Nyala ${duration(s.uptimeMs)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    RingGauge(s.cpuLoad, "CPU*", s.cpuLoad?.let { pct(it) } ?: "–", levelColor(s.cpuLoad ?: 0f))
                    RingGauge(s.ramUsedFrac, "RAM", pct(s.ramUsedFrac), levelColor(s.ramUsedFrac))
                    RingGauge(s.storageUsedFrac, "Storage", pct(s.storageUsedFrac), levelColor(s.storageUsedFrac))
                    val b = s.battery
                    RingGauge(
                        b.levelPct / 100f, "Baterai", "${b.levelPct}%",
                        when {
                            b.charging -> Good
                            b.levelPct <= 15 -> Danger
                            b.levelPct <= 30 -> Warn
                            else -> Accent
                        },
                    )
                }
            }
        }
        item { CpuCard(s, st.cpu) }
        item { MemoryCard(s, st.ram) }
        item { BatteryCard(s, st.temp) }
        item { ThermalCard(s) }
        item { NetMiniCard(s, st.rx, st.tx) }
    }
}

@Composable
private fun CpuCard(s: Snapshot, hist: List<Float>) {
    SectionCard("Prosesor", Icons.Rounded.Memory) {
        InfoRow("Chipset", DeviceInfo.socName())
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Beban (estimasi)", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text(s.cpuLoad?.let { pct(it) } ?: "–", fontWeight = FontWeight.Bold, color = levelColor(s.cpuLoad ?: 0f))
        }
        Sparkline(hist, Accent, max = 1f)
        s.cores.forEach { c ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "C${c.index}", style = MaterialTheme.typography.labelMedium, fontFamily = FontFamily.Monospace,
                    modifier = Modifier.width(30.dp),
                )
                Box(Modifier.weight(1f)) { UsageBar(c.load ?: 0f, levelColor(c.load ?: 0f), height = 6.dp) }
                Spacer(Modifier.width(10.dp))
                Text(
                    "${ghz(c.curKHz).removeSuffix(" GHz")}/${ghz(c.maxKHz)}",
                    style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Hint("*Android 8+ menutup akses statistik CPU untuk aplikasi biasa, jadi beban diperkirakan dari frekuensi tiap inti.")
    }
}

@Composable
private fun MemoryCard(s: Snapshot, hist: List<Float>) {
    SectionCard("Memori & Penyimpanan", Icons.Rounded.SdStorage) {
        val used = s.ramTotal - s.ramAvail
        Row { Text("RAM", modifier = Modifier.weight(1f)); Text("${used.bytes()} / ${s.ramTotal.bytes()}", fontWeight = FontWeight.SemiBold) }
        UsageBar(s.ramUsedFrac, levelColor(s.ramUsedFrac))
        Sparkline(hist, Accent2, max = 1f, modifier = Modifier.fillMaxWidth().height(40.dp))
        InfoRow("Tersedia", s.ramAvail.bytes())
        InfoRow("Batas memori rendah", s.ramThreshold.bytes())
        if (s.lowMemory) Text("Memori sedang rendah — sistem akan menutup aplikasi latar.", color = Warn, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(4.dp))
        val sUsed = s.storageTotal - s.storageFree
        Row { Text("Penyimpanan", modifier = Modifier.weight(1f)); Text("${sUsed.bytes()} / ${s.storageTotal.bytes()}", fontWeight = FontWeight.SemiBold) }
        UsageBar(s.storageUsedFrac, levelColor(s.storageUsedFrac))
        InfoRow("Kosong", s.storageFree.bytes())
    }
}

@Composable
private fun BatteryCard(s: Snapshot, temps: List<Float>) {
    val b = s.battery
    SectionCard("Baterai", Icons.Rounded.BatteryChargingFull) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text("${b.levelPct}%", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(10.dp))
            Text(b.status, color = if (b.charging) Good else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            Text("${f1(b.tempC)}°C", style = MaterialTheme.typography.titleMedium, color = tempColor(b.tempC))
        }
        Sparkline(temps, Warn, modifier = Modifier.fillMaxWidth().height(40.dp), max = 50f)
        InfoRow("Sumber daya", b.plugged)
        InfoRow("Kesehatan", b.health)
        InfoRow("Tegangan", "${b.voltageMv} mV")
        b.currentMa?.let { ma ->
            val w = abs(ma) / 1000.0 * (b.voltageMv / 1000.0)
            InfoRow(
                "Arus", "${if (ma > 0) "+" else ""}$ma mA  (${f1(w)} W)",
                if (ma > 0) Good else MaterialTheme.colorScheme.onSurface,
            )
        }
        b.chargeCounterMah?.let { InfoRow("Muatan tersisa", "$it mAh") }
        b.cycleCount?.let { InfoRow("Siklus pengisian", "$it") }
        InfoRow("Teknologi", b.technology)
    }
}

@Composable
private fun ThermalCard(s: Snapshot) {
    SectionCard("Suhu & Throttling", Icons.Rounded.Thermostat) {
        val color = when {
            s.thermalStatus >= 3 -> Danger
            s.thermalStatus >= 1 -> Warn
            else -> Good
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Dot(color)
            Spacer(Modifier.width(8.dp))
            Text("Status termal: ${thermalLabel(s.thermalStatus)}", fontWeight = FontWeight.SemiBold)
        }
        s.thermalHeadroom?.let { h ->
            Row { Text("Jarak ke throttling", modifier = Modifier.weight(1f)); Text(pct((1f - h).coerceIn(0f, 1f)) + " sisa") }
            UsageBar(h.coerceIn(0f, 1f), levelColor(h))
        }
        InfoRow("Baterai", "${f1(s.battery.tempC)}°C")
        if (s.thermalZones.isNotEmpty()) {
            s.thermalZones.sortedByDescending { it.tempC }.take(10).forEach { z ->
                InfoRow(z.name, "${f1(z.tempC)}°C", tempColor(z.tempC))
            }
        } else {
            Hint("Sensor suhu internal (CPU/GPU/modem) dikunci oleh One UI untuk aplikasi tanpa root. Yang terbaca: suhu baterai dan status termal sistem.")
        }
    }
}

@Composable
private fun NetMiniCard(s: Snapshot, rx: List<Float>, tx: List<Float>) {
    SectionCard("Lalu Lintas Jaringan", Icons.Rounded.SwapVert) {
        Row {
            Column(Modifier.weight(1f)) {
                Text("↓ Unduh", color = Accent, style = MaterialTheme.typography.labelMedium)
                Text(rate(s.rxRate), fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
            }
            Column(Modifier.weight(1f)) {
                Text("↑ Unggah", color = Violet, style = MaterialTheme.typography.labelMedium)
                Text(rate(s.txRate), fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
            }
        }
        val mx = ((rx + tx).maxOrNull() ?: 1f).coerceAtLeast(10_000f)
        Box {
            Sparkline(rx, Accent, max = mx)
            Sparkline(tx, Violet, max = mx, fill = false)
        }
        InfoRow("Total sejak nyala", "↓ ${s.rxTotal.bytes()}   ↑ ${s.txTotal.bytes()}")
    }
}

fun tempColor(c: Float) = when {
    c >= 45f -> Danger
    c >= 40f -> Warn
    else -> Good
}
