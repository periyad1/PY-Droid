package id.periyadi.pydroid.ui.screens

import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.rounded.CleaningServices
import id.periyadi.pydroid.tools.RamCleaner
import id.periyadi.pydroid.util.tr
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
        LoadingBox(tr("Membaca sensor…", "Reading sensors…"))
        return
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SectionCard(tr("Ringkasan", "Overview"), Icons.Rounded.Speed, trailing = {
                Text(tr("Nyala ${duration(s.uptimeMs)}", "Up ${duration(s.uptimeMs)}"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    RingGauge(s.cpuLoad, "CPU*", s.cpuLoad?.let { pct(it) } ?: "–", levelColor(s.cpuLoad ?: 0f))
                    RingGauge(s.ramUsedFrac, "RAM", pct(s.ramUsedFrac), levelColor(s.ramUsedFrac))
                    RingGauge(s.storageUsedFrac, "Storage", pct(s.storageUsedFrac), levelColor(s.storageUsedFrac))
                    val b = s.battery
                    RingGauge(
                        b.levelPct / 100f, tr("Baterai", "Battery"), "${b.levelPct}%",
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
    SectionCard(tr("Prosesor", "Processor"), Icons.Rounded.Memory) {
        InfoRow("Chipset", DeviceInfo.socName())
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(tr("Beban (estimasi)", "Load (estimated)"), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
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
        Hint(tr("*Android 8+ menutup akses statistik CPU untuk aplikasi biasa, jadi beban diperkirakan dari frekuensi tiap inti.", "*Android 8+ blocks CPU statistics for regular apps, so load is estimated from each core's frequency."))
    }
}

@Composable
private fun MemoryCard(s: Snapshot, hist: List<Float>) {
    SectionCard(tr("Memori & Penyimpanan", "Memory & Storage"), Icons.Rounded.SdStorage) {
        val used = s.ramTotal - s.ramAvail
        Row { Text("RAM", modifier = Modifier.weight(1f)); Text("${used.bytes()} / ${s.ramTotal.bytes()}", fontWeight = FontWeight.SemiBold) }
        UsageBar(s.ramUsedFrac, levelColor(s.ramUsedFrac))
        Sparkline(hist, Accent2, max = 1f, modifier = Modifier.fillMaxWidth().height(40.dp))
        InfoRow(tr("Tersedia", "Available"), s.ramAvail.bytes())
        InfoRow(tr("Batas memori rendah", "Low-memory threshold"), s.ramThreshold.bytes())
        if (s.lowMemory) Text(tr("Memori sedang rendah — sistem akan menutup aplikasi latar.", "Memory is low — the system will close background apps."), color = Warn, style = MaterialTheme.typography.bodySmall)
        RamCleanButton()
        Spacer(Modifier.height(4.dp))
        val sUsed = s.storageTotal - s.storageFree
        Row { Text(tr("Penyimpanan", "Storage"), modifier = Modifier.weight(1f)); Text("${sUsed.bytes()} / ${s.storageTotal.bytes()}", fontWeight = FontWeight.SemiBold) }
        UsageBar(s.storageUsedFrac, levelColor(s.storageUsedFrac))
        InfoRow(tr("Kosong", "Free"), s.storageFree.bytes())
    }
}

@Composable
private fun BatteryCard(s: Snapshot, temps: List<Float>) {
    val b = s.battery
    SectionCard(tr("Baterai", "Battery"), Icons.Rounded.BatteryChargingFull) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text("${b.levelPct}%", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(10.dp))
            Text(b.status, color = if (b.charging) Good else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            Text("${f1(b.tempC)}°C", style = MaterialTheme.typography.titleMedium, color = tempColor(b.tempC))
        }
        Sparkline(temps, Warn, modifier = Modifier.fillMaxWidth().height(40.dp), max = 50f)
        InfoRow(tr("Sumber daya", "Power source"), b.plugged)
        InfoRow(
            tr("Kesehatan", "Health"),
            b.health + (b.healthPct?.let { " · $it%" } ?: ""),
            when {
                b.healthPct == null -> androidx.compose.ui.graphics.Color.Unspecified
                b.healthPct >= 80 -> Good
                b.healthPct >= 70 -> Warn
                else -> Danger
            },
        )
        b.healthPct?.let { h -> UsageBar(h / 100f, if (h >= 80) Good else if (h >= 70) Warn else Danger, height = 6.dp) }
        if (b.fullMah != null && b.designMah != null) {
            InfoRow(tr("Kapasitas penuh / desain", "Full / design capacity"), "${b.fullMah} / ${b.designMah} mAh")
        } else b.designMah?.let { InfoRow(tr("Kapasitas desain", "Design capacity"), "$it mAh") }
        b.healthSource?.let { src ->
            Hint(
                if (src == tr("estimasi", "estimate")) tr(
                    "Persentase kesehatan = kapasitas penuh saat ini ÷ kapasitas desain. Diestimasi dari muatan tersisa; makin akurat setelah beberapa menit dan saat baterai di atas 50%.",
                    "Health % = current full capacity ÷ design capacity. Estimated from remaining charge; more accurate after a few minutes and above 50% charge.",
                ) else tr("Sumber: $src", "Source: $src"),
            )
        }
        InfoRow(tr("Tegangan", "Voltage"), "${b.voltageMv} mV")
        b.currentMa?.let { ma ->
            val w = abs(ma) / 1000.0 * (b.voltageMv / 1000.0)
            InfoRow(
                tr("Arus", "Current"), "${if (ma > 0) "+" else ""}$ma mA  (${f1(w)} W)",
                if (ma > 0) Good else MaterialTheme.colorScheme.onSurface,
            )
        }
        b.chargeCounterMah?.let { InfoRow(tr("Muatan tersisa", "Remaining charge"), "$it mAh") }
        InfoRow(
            tr("Siklus pengisian", "Charge cycles"),
            b.cycleCount?.let { "$it" } ?: tr("tidak disediakan sistem", "not provided by system"),
        )
        InfoRow(tr("Teknologi", "Technology"), b.technology)
    }
}

@Composable
private fun ThermalCard(s: Snapshot) {
    SectionCard(tr("Suhu & Throttling", "Temperature & Throttling"), Icons.Rounded.Thermostat) {
        val color = when {
            s.thermalStatus >= 3 -> Danger
            s.thermalStatus >= 1 -> Warn
            else -> Good
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Dot(color)
            Spacer(Modifier.width(8.dp))
            Text(tr("Status termal: ${thermalLabel(s.thermalStatus)}", "Thermal status: ${thermalLabel(s.thermalStatus)}"), fontWeight = FontWeight.SemiBold)
        }
        s.thermalHeadroom?.let { h ->
            Row { Text(tr("Jarak ke throttling", "Headroom to throttling"), modifier = Modifier.weight(1f)); Text(pct((1f - h).coerceIn(0f, 1f)) + tr(" sisa", " left")) }
            UsageBar(h.coerceIn(0f, 1f), levelColor(h))
        }
        InfoRow(tr("Baterai", "Battery"), "${f1(s.battery.tempC)}°C")
        if (s.thermalZones.isNotEmpty()) {
            s.thermalZones.sortedByDescending { it.tempC }.take(10).forEach { z ->
                InfoRow(z.name, "${f1(z.tempC)}°C", tempColor(z.tempC))
            }
        } else {
            Hint(tr("Sensor suhu internal (CPU/GPU/modem) dikunci oleh One UI untuk aplikasi tanpa root. Yang terbaca: suhu baterai dan status termal sistem.", "Internal temperature sensors (CPU/GPU/modem) are locked by One UI for non-root apps. Available: battery temperature and system thermal status."))
        }
    }
}

@Composable
private fun NetMiniCard(s: Snapshot, rx: List<Float>, tx: List<Float>) {
    SectionCard(tr("Lalu Lintas Jaringan", "Network Traffic"), Icons.Rounded.SwapVert) {
        Row {
            Column(Modifier.weight(1f)) {
                Text(tr("↓ Unduh", "↓ Download"), color = Accent, style = MaterialTheme.typography.labelMedium)
                Text(rate(s.rxRate), fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
            }
            Column(Modifier.weight(1f)) {
                Text(tr("↑ Unggah", "↑ Upload"), color = Violet, style = MaterialTheme.typography.labelMedium)
                Text(rate(s.txRate), fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
            }
        }
        val mx = ((rx + tx).maxOrNull() ?: 1f).coerceAtLeast(10_000f)
        Box {
            Sparkline(rx, Accent, max = mx)
            Sparkline(tx, Violet, max = mx, fill = false)
        }
        InfoRow(tr("Total sejak nyala", "Total since boot"), "↓ ${s.rxTotal.bytes()}   ↑ ${s.txTotal.bytes()}")
    }
}

fun tempColor(c: Float) = when {
    c >= 45f -> Danger
    c >= 40f -> Warn
    else -> Good
}

@Composable
fun RamCleanButton() {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val running by RamCleaner.running.collectAsStateWithLifecycle()
    val last by RamCleaner.last.collectAsStateWithLifecycle()
    Row(verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.material3.FilledTonalButton(
            enabled = !running,
            onClick = { scope.launch { RamCleaner.clean(ctx) } },
        ) {
            androidx.compose.material3.Icon(Icons.Rounded.CleaningServices, null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(if (running) tr("Membersihkan…", "Cleaning…") else tr("Bersihkan RAM", "Clear RAM"))
        }
        Spacer(Modifier.width(10.dp))
        last?.let { r ->
            Text(
                tr("${r.apps} app ditutup · +${r.freedBytes.bytes()} bebas", "${r.apps} apps closed · +${r.freedBytes.bytes()} freed"),
                style = MaterialTheme.typography.bodySmall, color = Good,
            )
        }
    }
    Hint(tr("Menutup proses latar aplikasi lain (bukan sistem, launcher, keyboard). Android bisa membuka ulang sebagian aplikasi; efeknya sementara.",
        "Closes background processes of other apps (not system, launcher or keyboard). Android may restart some apps; the effect is temporary."))
}
