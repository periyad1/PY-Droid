package id.periyadi.pydroid.battery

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
    LaunchedEffect(Unit) { while (true) { delay(30_000); tick++ } }
    val log by produceState(emptyList<BatSample>(), tick, on) { value = withContext(Dispatchers.IO) { BatteryLog.read(ctx) } }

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
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SectionCard(tr("Pemantau latar", "Background monitor"), Icons.Rounded.NotificationsActive, trailing = {
                Switch(on || p.batteryGuard, { setGuard(it) })
            }) {
                Text(
                    tr("Mencatat riwayat baterai terus-menerus, memberi peringatan batas isi & suhu, dan memperbarui widget tiap menit. Sangat hemat: hanya bangun saat sistem melaporkan perubahan baterai.",
                        "Keeps logging battery history, alerts on charge limit & temperature, and refreshes the widget every minute. Very light: it only wakes when the system reports a battery change."),
                    style = MaterialTheme.typography.bodySmall,
                )
                if (!on) Hint(tr("Saat mati, riwayat hanya tercatat ketika PY-Droid dibuka.", "When off, history is only logged while PY-Droid is open."))
            }
        }

        if (b != null) item {
            SectionCard(tr("Perkiraan", "Estimate"), Icons.Rounded.Timer) {
                val rate = BatteryLog.ratePerHour(log, b.charging)
                when {
                    b.charging -> {
                        val toLimit = (p.chargeLimit - b.levelPct).coerceAtLeast(0)
                        val toFull = 100 - b.levelPct
                        if (rate != null && rate > 0) {
                            InfoRow(tr("Laju isi", "Charge rate"), "+${f1(rate)}%/" + tr("jam", "h"))
                            if (toLimit > 0) InfoRow(tr("Sampai ${p.chargeLimit}%", "To ${p.chargeLimit}%"), hm(toLimit / rate))
                            InfoRow(tr("Sampai penuh", "To full"), hm(toFull / rate) + tr(" (melambat di atas 80%)", " (slows above 80%)"))
                        } else Hint(tr("Menghitung laju pengisian… (butuh ±10 menit data)", "Measuring charge rate… (needs ~10 min of data)"))
                    }
                    else -> {
                        val cur = b.currentMa?.let { abs(it) }?.takeIf { it > 50 }
                        val chg = b.chargeCounterMah
                        if (cur != null && chg != null) InfoRow(tr("Sisa (pemakaian saat ini)", "Left (current usage)"), hm(chg.toDouble() / cur))
                        if (rate != null && rate < 0) {
                            InfoRow(tr("Laju pengurasan", "Drain rate"), "${f1(rate)}%/" + tr("jam", "h"))
                            InfoRow(tr("Sisa (rata-rata 1 jam)", "Left (1-hour average)"), hm(b.levelPct / -rate))
                        } else if (cur == null) Hint(tr("Menghitung laju pengurasan…", "Measuring drain rate…"))
                    }
                }
            }
        }

        item {
            SectionCard(tr("Riwayat 24 jam", "Last 24 hours"), Icons.Rounded.History, trailing = {
                TextButton(onClick = { BatteryLog.clear(ctx); tick++ }) { Text(tr("Hapus", "Clear")) }
            }) {
                if (log.size < 2) Hint(tr("Belum cukup data. Nyalakan pemantau latar agar riwayat terekam walau aplikasi ditutup.",
                    "Not enough data yet. Turn on the background monitor to log history even when the app is closed."))
                else {
                    Text(tr("Level baterai (%)", "Battery level (%)"), style = MaterialTheme.typography.labelLarge)
                    HistoryChart(log, { it.level.toFloat() }, 0f, 100f, Accent, showCharging = true)
                    Text(tr("Suhu (°C)", "Temperature (°C)"), style = MaterialTheme.typography.labelLarge)
                    val tMin = (log.minOf { it.tempC } - 2).coerceAtMost(25f)
                    val tMax = (log.maxOf { it.tempC } + 2).coerceAtLeast(45f)
                    HistoryChart(log, { it.tempC }, tMin, tMax, Warn, limit = p.tempLimit.toFloat())
                    val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
                    Row {
                        Text(fmt.format(Date(log.first().ts)), Modifier.weight(1f), style = MaterialTheme.typography.labelSmall)
                        Text(fmt.format(Date(log.last().ts)), style = MaterialTheme.typography.labelSmall)
                    }
                    InfoRow(tr("Suhu tertinggi", "Peak temperature"), "${f1(log.maxOf { it.tempC })}°C")
                    InfoRow(tr("Level terendah", "Lowest level"), "${log.minOf { it.level }}%")
                    Hint(tr("Area hijau = sedang mengisi daya.", "Green area = charging."))
                }
            }
        }

        item {
            SectionCard(tr("Peringatan", "Alerts"), Icons.Rounded.BatteryChargingFull) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Batas isi", "Charge limit"), Modifier.weight(1f))
                    Text(if (p.chargeLimit >= 100) tr("Mati", "Off") else "${p.chargeLimit}%", fontWeight = FontWeight.SemiBold)
                }
                Slider(
                    value = p.chargeLimit.toFloat(), valueRange = 60f..100f, steps = 7,
                    onValueChange = { v -> AppSettings.update(ctx) { it.copy(chargeLimit = (v / 5).roundToInt() * 5) } },
                )
                Hint(tr("Notifikasi saat mengisi mencapai batas ini. Menjaga baterai di bawah 80–85% memperlambat penurunan kapasitas. One UI juga punya \"Perlindungan baterai\" (Pengaturan → Baterai) yang berhenti otomatis di 80%.",
                    "Notifies when charging reaches this level. Keeping the battery under 80–85% slows capacity loss. One UI also has \"Battery protection\" (Settings → Battery) that stops at 80% automatically."))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Batas suhu", "Temperature limit"), Modifier.weight(1f))
                    Text("${p.tempLimit}°C", fontWeight = FontWeight.SemiBold)
                }
                Slider(
                    value = p.tempLimit.toFloat(), valueRange = 36f..50f, steps = 13,
                    onValueChange = { v -> AppSettings.update(ctx) { it.copy(tempLimit = v.roundToInt()) } },
                )
                if (!on) Hint(tr("Peringatan hanya bekerja saat pemantau latar aktif.", "Alerts only work while the background monitor is on."))
            }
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
