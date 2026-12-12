package id.periyadi.pydroid.battery

import androidx.compose.runtime.saveable.rememberSaveable
import id.periyadi.pydroid.ui.components.DetailHero
import id.periyadi.pydroid.ui.components.Panel
import id.periyadi.pydroid.ui.components.Segmented
import id.periyadi.pydroid.ui.components.Stat
import id.periyadi.pydroid.ui.components.StatGrid
import id.periyadi.pydroid.ui.components.TipCard
import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.periyadi.pydroid.data.AppSettings
import id.periyadi.pydroid.data.LiveMetrics
import id.periyadi.pydroid.ui.components.Hint
import id.periyadi.pydroid.ui.components.InfoRow
import id.periyadi.pydroid.ui.components.SectionCard
import id.periyadi.pydroid.ui.theme.Accent
import id.periyadi.pydroid.ui.theme.Good
import id.periyadi.pydroid.ui.theme.Warn
import id.periyadi.pydroid.util.f1
import id.periyadi.pydroid.util.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private fun hm(hours: Double): String {
    val m = (hours * 60).roundToInt().coerceAtLeast(0)
    return tr("${m / 60} j ${m % 60} m", "${m / 60} h ${m % 60} m")
}

@Composable
fun BatteryScreen() {
    val ctx = LocalContext.current
    val p by AppSettings.prefs.collectAsStateWithLifecycle()
    val on by BatteryService.running.collectAsStateWithLifecycle()
    val live by LiveMetrics.state.collectAsStateWithLifecycle()
    var tick by remember { mutableIntStateOf(0) }
    var range by rememberSaveable { mutableIntStateOf(0) } // 0 = 24 jam, 1 = 7 hari
    LaunchedEffect(Unit) { while (true) { delay(30_000); tick++ } }
    val log24 by produceState(emptyList<BatSample>(), tick, on) { value = withContext(Dispatchers.IO) { BatteryLog.read(ctx) } }
    val logRange by produceState(emptyList<BatSample>(), tick, on, range) {
        value = withContext(Dispatchers.IO) { BatteryLog.read(ctx, if (range == 0) 24 * 3600_000L else 7 * 24 * 3600_000L) }
    }

    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        AppSettings.update(ctx) { it.copy(batteryGuard = true) }
        BatteryService.start(ctx)
    }
    fun setGuard(v: Boolean) {
        if (v) {
            if (Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            else { AppSettings.update(ctx) { it.copy(batteryGuard = true) }; BatteryService.start(ctx) }
        } else {
            AppSettings.update(ctx) { it.copy(batteryGuard = false) }
            BatteryService.stop(ctx)
        }
    }

    // Saat layar ini terbuka, catat juga sampel dari data live
    val b = live.snapshot?.battery
    LaunchedEffect(b?.levelPct, b?.charging) {
        if (b != null) withContext(Dispatchers.IO) {
            BatteryLog.record(ctx, BatSample(System.currentTimeMillis(), b.levelPct, b.tempC, b.charging, b.currentMa))
        }
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (b != null) {
            item {
                val rate = BatteryLog.ratePerHour(log24, b.charging)
                val watts = b.currentMa?.let { abs(it) / 1000.0 * (b.voltageMv / 1000.0) }
                val title = if (b.charging) tr("Mengisi", "Charging") + (watts?.let { " · ${it.roundToInt()} W" } ?: "") else b.status
                val line = when {
                    b.charging && rate != null && rate > 0 && b.levelPct < p.chargeLimit ->
                        tr("Sampai ${p.chargeLimit}% ± ${hm((p.chargeLimit - b.levelPct) / rate)}", "To ${p.chargeLimit}% ~ ${hm((p.chargeLimit - b.levelPct) / rate)}")
                    b.charging -> tr("Menghitung laju pengisian…", "Measuring charge rate…")
                    else -> {
                        val cur = b.currentMa?.let { abs(it) }?.takeIf { it > 50 }
                        val chg = b.chargeCounterMah
                        when {
                            rate != null && rate < 0 -> tr("Sisa ± ${hm(b.levelPct / -rate)} (rata-rata 1 jam)", "~${hm(b.levelPct / -rate)} left (1-hour average)")
                            cur != null && chg != null -> tr("Sisa ± ${hm(chg.toDouble() / cur)} (pemakaian saat ini)", "~${hm(chg.toDouble() / cur)} left (current usage)")
                            else -> tr("Menghitung sisa waktu…", "Estimating time left…")
                        }
                    }
                }
                DetailHero(
                    value = "${b.levelPct}", unit = "%", title = title, line = line,
                    color = if (b.charging) Good else if (b.levelPct <= 15) androidx.compose.ui.graphics.Color(0xFFFF6B6B) else MaterialTheme.colorScheme.primary,
                    progress = b.levelPct / 100f,
                    marker = if (p.chargeLimit < 100) p.chargeLimit / 100f else null,
                    scaleLabels = Triple("0%", if (p.chargeLimit < 100) tr("batas isi ${p.chargeLimit}%", "charge limit ${p.chargeLimit}%") else "", "100%"),
                )
            }
            item {
                StatGrid(
                    listOf(
                        Stat(
                            tr("Kesehatan", "Health"), b.healthPct?.let { "$it%" } ?: "–",
                            listOfNotNull(b.health, b.fullMah?.let { "$it mAh" }).joinToString(" · "),
                            if ((b.healthPct ?: 100) >= 85) Good else Warn,
                        ),
                        Stat(tr("Siklus isi", "Charge cycles"), b.cycleCount?.toString() ?: "–", if (b.cycleCount != null) tr("dari ± 800 umur desain", "of ~800 design life") else tr("tidak disediakan sistem", "not provided by system")),
                        Stat(tr("Suhu", "Temperature"), "${f1(b.tempC)} °C", if (b.tempC >= 40) tr("Hangat", "Warm") else tr("Normal", "Normal"), if (b.tempC >= 40) Warn else Good),
                        Stat(
                            tr("Arus", "Current"), b.currentMa?.let { (if (it > 0) "+" else "") + "%,d".format(it).replace(',', '.') + " mA" } ?: "–",
                            "${f1(b.voltageMv / 1000f)} V · ${b.plugged}",
                        ),
                    ),
                )
            }
        }

        item {
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Riwayat", "History"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    Segmented(listOf(tr("24 jam", "24 h"), tr("7 hari", "7 days")), range) { range = it }
                }
                val log = logRange
                if (log.size < 2) Hint(tr("Belum cukup data. Nyalakan pemantau latar agar riwayat terekam walau aplikasi ditutup.",
                    "Not enough data yet. Turn on the background monitor to log history even when the app is closed."))
                else {
                    Text(tr("Level baterai (%)", "Battery level (%)"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    HistoryChart(log, { it.level.toFloat() }, 0f, 100f, MaterialTheme.colorScheme.primary, showCharging = true, limit = if (p.chargeLimit < 100) p.chargeLimit.toFloat() else null)
                    Text(tr("Suhu (°C)", "Temperature (°C)"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    val tMin = (log.minOf { it.tempC } - 2).coerceAtMost(25f)
                    val tMax = (log.maxOf { it.tempC } + 2).coerceAtLeast(45f)
                    HistoryChart(log, { it.tempC }, tMin, tMax, Warn, limit = p.tempLimit.toFloat())
                    val fmt = SimpleDateFormat(if (range == 0) "HH:mm" else "d MMM HH:mm", id.periyadi.pydroid.util.Lang.locale)
                    Row {
                        Text(fmt.format(Date(log.first().ts)), Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(tr("sekarang", "now"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text(tr("Terendah ${log.minOf { it.level }}%", "Lowest ${log.minOf { it.level }}%"), style = MaterialTheme.typography.bodySmall)
                        Text(tr("Suhu maks ${f1(log.maxOf { it.tempC })} °C", "Peak ${f1(log.maxOf { it.tempC })} °C"), style = MaterialTheme.typography.bodySmall)
                    }
                    Hint(tr("Area hijau = sedang mengisi daya. Garis jingga = batas.", "Green area = charging. Orange line = limit."))
                }
            }
        }

        item {
            Panel {
                Text(tr("Pemantau & peringatan", "Monitor & alerts"), style = MaterialTheme.typography.titleMedium)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(tr("Pemantau latar", "Background monitor"), fontWeight = FontWeight.SemiBold)
                        Text(tr("Riwayat, peringatan & widget tiap menit", "History, alerts & widget every minute"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(on || p.batteryGuard, { setGuard(it) })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Batas isi", "Charge limit"), Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                    Text(if (p.chargeLimit >= 100) tr("Mati", "Off") else "${p.chargeLimit}%", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                }
                Slider(
                    value = p.chargeLimit.toFloat(), valueRange = 60f..100f, steps = 7,
                    onValueChange = { v -> AppSettings.update(ctx) { it.copy(chargeLimit = (v / 5).roundToInt() * 5) } },
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Batas suhu", "Temperature limit"), Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                    Text("${p.tempLimit}°C", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                }
                Slider(
                    value = p.tempLimit.toFloat(), valueRange = 36f..50f, steps = 13,
                    onValueChange = { v -> AppSettings.update(ctx) { it.copy(tempLimit = v.roundToInt()) } },
                )
                if (!on) Hint(tr("Peringatan hanya bekerja saat pemantau latar aktif.", "Alerts only work while the background monitor is on."))
            }
        }
        item {
            TipCard(tr("Aktifkan Perlindungan baterai One UI (Pengaturan → Baterai → Perlindungan baterai) agar pengisian berhenti di 80% — kesehatan baterai bertahan lebih lama.",
                "Turn on One UI Battery protection (Settings → Battery → Battery protection) so charging stops at 80% — battery health lasts longer."))
        }
    }
}

@Composable
private fun HistoryChart(
    data: List<BatSample>,
    value: (BatSample) -> Float,
    min: Float,
    max: Float,
    color: Color,
    showCharging: Boolean = false,
    limit: Float? = null,
) {
    val grid = MaterialTheme.colorScheme.outlineVariant
    Canvas(Modifier.fillMaxWidth().height(110.dp)) {
        val t0 = data.first().ts.toFloat()
        val t1 = data.last().ts.toFloat().coerceAtLeast(t0 + 1)
        val w = size.width
        val h = size.height
        fun x(ts: Long) = (ts - t0) / (t1 - t0) * w
        fun y(v: Float) = h - ((v - min) / (max - min)).coerceIn(0f, 1f) * h
        listOf(0.25f, 0.5f, 0.75f).forEach { f -> drawLine(grid, Offset(0f, h * f), Offset(w, h * f), 1f) }
        if (showCharging) {
            data.zipWithNext().forEach { (a, b2) ->
                if (a.charging) drawRect(Good.copy(alpha = 0.14f), Offset(x(a.ts), 0f), androidx.compose.ui.geometry.Size(x(b2.ts) - x(a.ts), h))
            }
        }
        limit?.let { l -> drawLine(Warn.copy(alpha = 0.6f), Offset(0f, y(l)), Offset(w, y(l)), 2f) }
        val path = Path()
        data.forEachIndexed { i, s -> if (i == 0) path.moveTo(x(s.ts), y(value(s))) else path.lineTo(x(s.ts), y(value(s))) }
        drawPath(path, color, style = Stroke(2.5.dp.toPx()))
    }
}
