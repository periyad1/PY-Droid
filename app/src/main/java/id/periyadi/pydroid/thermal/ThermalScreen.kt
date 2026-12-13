package id.periyadi.pydroid.thermal

import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.periyadi.pydroid.Nav
import id.periyadi.pydroid.Tool
import id.periyadi.pydroid.battery.BatteryService
import id.periyadi.pydroid.data.AppSettings
import id.periyadi.pydroid.data.LiveMetrics
import id.periyadi.pydroid.data.thermalLabel
import id.periyadi.pydroid.ui.components.DetailHero
import id.periyadi.pydroid.ui.components.Hint
import id.periyadi.pydroid.ui.components.SectionCard
import id.periyadi.pydroid.ui.components.Stat
import id.periyadi.pydroid.ui.components.StatGrid
import id.periyadi.pydroid.ui.components.TipCard
import id.periyadi.pydroid.ui.theme.Danger
import id.periyadi.pydroid.ui.theme.Good
import id.periyadi.pydroid.ui.theme.Warn
import id.periyadi.pydroid.util.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

private fun levelColor(l: ThermalGuard.Level): Color = when (l) {
    ThermalGuard.Level.NORMAL -> Good
    ThermalGuard.Level.WARM -> Color(0xFFFFD166)
    ThermalGuard.Level.HOT -> Warn
    ThermalGuard.Level.VERY_HOT -> Danger
}

private fun perform(ctx: Context, a: ThermalGuard.Act) {
    fun go(i: Intent) = runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
    when (a) {
        is ThermalGuard.Act.AppInfo -> go(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${a.pkg}")))
        ThermalGuard.Act.RamScreen -> Nav.request.value = Tool.RAM
        ThermalGuard.Act.Wifi -> go(Intent(Settings.Panel.ACTION_WIFI)) || go(Intent(Settings.ACTION_WIFI_SETTINGS))
        ThermalGuard.Act.Hotspot -> go(Intent("android.settings.TETHER_SETTINGS")) || go(Intent(Settings.ACTION_WIRELESS_SETTINGS))
        ThermalGuard.Act.BatterySettings -> go(Intent(Intent.ACTION_POWER_USAGE_SUMMARY)) || go(Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS))
        ThermalGuard.Act.PowerSaver -> go(Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)) || go(Intent(Intent.ACTION_POWER_USAGE_SUMMARY))
        ThermalGuard.Act.Brightness -> {
            if (ThermalGuard.lowerBrightness(ctx)) Toast.makeText(ctx, tr("Kecerahan diturunkan", "Brightness lowered"), Toast.LENGTH_SHORT).show()
            else if (!ThermalGuard.canWriteSettings(ctx)) {
                Toast.makeText(ctx, tr("Izinkan PY-Droid mengubah setelan sistem, lalu ketuk lagi", "Allow PY-Droid to modify system settings, then tap again"), Toast.LENGTH_LONG).show()
                go(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${ctx.packageName}")))
            } else go(Intent(Settings.ACTION_DISPLAY_SETTINGS))
        }
    }
}

@Composable
fun ThermalScreen() {
    val ctx = LocalContext.current
    val p by AppSettings.prefs.collectAsStateWithLifecycle()
    val live by LiveMetrics.state.collectAsStateWithLifecycle()
    val samples by ThermalGuard.samples.collectAsStateWithLifecycle()
    val ep by ThermalGuard.episode.collectAsStateWithLifecycle()
    var causes by remember { mutableStateOf<List<ThermalGuard.Cause>?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    var canWrite by remember { mutableStateOf(ThermalGuard.canWriteSettings(ctx)) }

    // Sensor cahaya hanya selama layar ini terbuka (untuk mendeteksi sinar matahari)
    DisposableEffect(Unit) {
        val sm = ctx.getSystemService(SensorManager::class.java)
        val light = sm?.getDefaultSensor(Sensor.TYPE_LIGHT)
        val l = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) { ThermalGuard.lux.value = e.values.firstOrNull() }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        if (light != null) sm.registerListener(l, light, SensorManager.SENSOR_DELAY_NORMAL)
        onDispose { sm?.unregisterListener(l); ThermalGuard.lux.value = null }
    }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) canWrite = ThermalGuard.canWriteSettings(ctx) }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    // Catat sampel dari data live (tiap ±10 detik) dan analisis ulang tiap 30 detik
    LaunchedEffect(Unit) {
        while (true) {
            live.snapshot?.let { ThermalGuard.record(it) }
            delay(5_000)
        }
    }
    LaunchedEffect(refresh) {
        delay(1_500) // beri waktu sensor cahaya & sampel pertama
        while (true) {
            causes = withContext(Dispatchers.Default) { runCatching { ThermalGuard.analyze(ctx) }.getOrNull() }
            delay(30_000)
        }
    }

    val snap = live.snapshot
    val temp = snap?.battery?.tempC ?: samples.lastOrNull()?.temp
    val status = snap?.thermalStatus ?: 0
    val level = temp?.let { ThermalGuard.level(it, status) } ?: ThermalGuard.Level.NORMAL
    val sl = ThermalGuard.slope()
    val eta = ThermalGuard.minutesToNormal()

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            DetailHero(
                value = temp?.let { "%.1f".format(it) } ?: "–",
                unit = "°C",
                title = ThermalGuard.levelLabel(level),
                line = when {
                    sl == null -> tr("Mengumpulkan data tren…", "Collecting trend data…")
                    sl > 0.05f -> tr("Naik ${"%.1f".format(sl)}°C/menit", "Rising ${"%.1f".format(sl)}°C/min")
                    eta == 0 -> tr("Suhu normal", "Temperature normal")
                    eta != null -> tr("Turun · normal ±$eta menit lagi", "Cooling · normal in about $eta min")
                    else -> tr("Stabil", "Stable")
                },
                color = levelColor(level),
                progress = temp?.let { ((it - 25f) / 25f).coerceIn(0f, 1f) },
                marker = ((p.thermalLimit - 25f) / 25f).coerceIn(0f, 1f),
                scaleLabels = Triple("25°", "${p.thermalLimit}°", "50°"),
            )
        }
        item {
            val h = snap?.thermalHeadroom
            val b = snap?.battery
            val watts = b?.let { if (it.currentMa != null && it.voltageMv > 0) kotlin.math.abs(it.currentMa.toFloat()) * it.voltageMv / 1_000_000f else null }
            StatGrid(
                listOf(
                    Stat(tr("Status sistem", "System status"), thermalLabel(status)),
                    Stat(tr("Prakiraan panas", "Heat forecast"), h?.let { "${(it * 100).roundToInt()}%" } ?: "–",
                        tr("100% = mulai melambat", "100% = throttling starts"), if ((h ?: 0f) >= 0.9f) Danger else null),
                    Stat(tr("Pengisian", "Charging"), if (b?.charging == true) watts?.let { "${"%.0f".format(it)} W" } ?: tr("Ya", "Yes") else tr("Tidak", "No")),
                    Stat("CPU", snap?.cpuLoad?.let { "${(it * 100).roundToInt()}%" } ?: "–", tr("estimasi", "estimate")),
                ),
            )
        }

        item { QuickActions(ctx) }

        item {
            val cleaner = remember { id.periyadi.pydroid.data.RamCleaner.detect(ctx) }
            SectionCard(tr("Tindakan cepat", "Quick actions"), Icons.Rounded.Bolt) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = { perform(ctx, ThermalGuard.Act.Brightness) }, modifier = Modifier.weight(1f)) {
                        Text(tr("Turunkan kecerahan", "Lower brightness"), maxLines = 1, style = MaterialTheme.typography.labelMedium)
                    }
                    FilledTonalButton(onClick = {
                        runCatching { ctx.startActivity(Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    }, modifier = Modifier.weight(1f)) {
                        Text(tr("Hemat daya", "Power saving"), maxLines = 1, style = MaterialTheme.typography.labelMedium)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { perform(ctx, ThermalGuard.Act.BatterySettings) }, modifier = Modifier.weight(1f)) {
                        Text(tr("Pengaturan baterai", "Battery settings"), maxLines = 1, style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(onClick = { perform(ctx, ThermalGuard.Act.RamScreen) }, modifier = Modifier.weight(1f)) {
                        Text(tr("Aplikasi aktif", "Active apps"), maxLines = 1, style = MaterialTheme.typography.labelMedium)
                    }
                }
                Button(
                    onClick = {
                        if (cleaner == null || !id.periyadi.pydroid.data.RamCleaner.open(ctx, cleaner)) {
                            Toast.makeText(ctx, tr("Pembersih bawaan tidak ada — tutup aplikasi lewat daftar aplikasi aktif", "No built-in cleaner — close apps from the active apps list"), Toast.LENGTH_LONG).show()
                            Nav.request.value = Tool.RAM
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        if (cleaner != null && !cleaner.devOnly) tr("Tutup aplikasi latar (${cleaner.name})", "Close background apps (${cleaner.name})")
                        else tr("Tutup aplikasi latar", "Close background apps"),
                        maxLines = 1,
                    )
                }
                Hint(
                    if (cleaner != null && !cleaner.devOnly)
                        tr("Android tidak mengizinkan aplikasi menutup aplikasi lain secara langsung. Tombol ini membuka ${cleaner.name}; ketuk \"Bersihkan sekarang\" di sana.",
                            "Android doesn't let apps close other apps directly. This opens ${cleaner.name}; tap \"Clean now\" there.")
                    else tr("Android tidak mengizinkan aplikasi menutup aplikasi lain secara langsung; gunakan Paksa berhenti per aplikasi atau geser dari layar Terbaru.",
                        "Android doesn't let apps close other apps directly; use Force stop per app or swipe them away in Recents."),
                )
            }
        }

        ep?.let { e ->
            item {
                SectionCard(tr("Sedang didinginkan", "Cooling down"), Icons.Rounded.Thermostat) {
                    val now = temp ?: e.peak
                    val span = (e.peak - ThermalGuard.target()).coerceAtLeast(0.1f)
                    LinearProgressIndicator(progress = { ((e.peak - now) / span).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth(), color = Good)
                    Text(
                        tr("Mulai ${"%.1f".format(e.startTemp)}°C · puncak ${"%.1f".format(e.peak)}°C · sekarang ${"%.1f".format(now)}°C",
                            "Started ${"%.1f".format(e.startTemp)}°C · peak ${"%.1f".format(e.peak)}°C · now ${"%.1f".format(now)}°C"),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Hint(eta?.let { if (it == 0) tr("Hampir selesai", "Almost done") else tr("Perkiraan normal ±$it menit lagi", "Expected normal in about $it min") }
                        ?: tr("Belum turun — jalankan tindakan di bawah", "Not cooling yet — try the actions below"))
                }
            }
        }

        item {
            SectionCard(tr("Analisis penyebab", "Cause analysis"), Icons.Rounded.Insights, trailing = {
                OutlinedButton(onClick = { causes = null; refresh++ }) { Text(tr("Analisis ulang", "Re-analyse")) }
            }) {
                val list = causes
                if (list == null) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Hint(tr("Menganalisis…", "Analysing…"))
                } else {
                    if (level == ThermalGuard.Level.NORMAL) Hint(tr("Suhu sedang normal. Daftar ini menunjukkan apa yang paling berpotensi memanaskan HP saat ini.",
                        "Temperature is normal. This list shows what is most likely to heat the phone right now."))
                    list.take(4).forEachIndexed { i, c ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("${i + 1}. ${c.title}", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                Text("${c.score}%", color = if (c.score >= 60) Warn else MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                            }
                            LinearProgressIndicator(progress = { c.score / 100f }, modifier = Modifier.fillMaxWidth(),
                                color = if (c.score >= 60) Warn else MaterialTheme.colorScheme.primary)
                            if (c.detail.isNotBlank()) Hint(c.detail)
                            Text(c.advice, style = MaterialTheme.typography.bodySmall)
                            if (c.actions.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                c.actions.forEach { a -> FilledTonalButton(onClick = { perform(ctx, a) }) { Text(a.label, maxLines = 1) } }
                            }
                        }
                    }
                    Hint(tr("Skor = seberapa kuat tanda-tanda penyebab itu terlihat, bukan kepastian.", "Score = how strongly the signs point to that cause, not a certainty."))
                }
            }
        }

        item {
            TipCard(
                tr("Mendinginkan dengan aman: lepas casing, letakkan di permukaan keras yang sejuk, dan hindari matahari langsung. Jangan masukkan HP ke kulkas/freezer — embun bisa merusak komponen.",
                    "Cool it safely: remove the case, place it on a hard, cool surface, and keep it out of direct sun. Never put the phone in a fridge/freezer — condensation can damage it."),
                Warn,
            )
        }

        item {
            SectionCard(tr("Pemantauan latar", "Background monitoring"), Icons.Rounded.Tune) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(tr("Penjaga Suhu aktif", "Thermal Guard on"), fontWeight = FontWeight.SemiBold)
                        Hint(tr("Cek tiap 30 detik di latar dan beri notifikasi beserta penyebabnya", "Checks every 30 s in the background and notifies you with the cause"))
                    }
                    Switch(p.thermalGuard, { on ->
                        AppSettings.update(ctx) { it.copy(thermalGuard = on) }
                        BatteryService.sync(ctx)
                    })
                }
                Text(tr("Peringatan di atas ${p.thermalLimit}°C", "Alert above ${p.thermalLimit}°C"), style = MaterialTheme.typography.bodySmall)
                Slider(p.thermalLimit.toFloat(), { v -> AppSettings.update(ctx) { it.copy(thermalLimit = v.roundToInt()) } }, valueRange = 36f..46f, steps = 9)
                Text(tr("…atau bila naik ${"%.1f".format(p.thermalRise)}°C dalam 5 menit", "…or when it rises ${"%.1f".format(p.thermalRise)}°C within 5 min"), style = MaterialTheme.typography.bodySmall)
                Slider(p.thermalRise, { v -> AppSettings.update(ctx) { it.copy(thermalRise = (v * 2).roundToInt() / 2f) } }, valueRange = 1f..4f, steps = 5)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(tr("Turunkan kecerahan langsung", "Lower brightness directly"), fontWeight = FontWeight.SemiBold)
                        Hint(if (canWrite) tr("Diizinkan", "Allowed") else tr("Perlu izin \"Ubah setelan sistem\"", "Needs \"Modify system settings\" permission"))
                    }
                    if (!canWrite) OutlinedButton(onClick = {
                        runCatching { ctx.startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${ctx.packageName}"))) }
                    }) { Text(tr("Izinkan", "Allow")) }
                }
                Hint(tr("Suhu yang terbaca adalah suhu baterai; One UI tidak mengizinkan aplikasi membaca suhu CPU.", "The reading is the battery temperature; One UI doesn't let apps read CPU temperature."))
            }
        }

        item {
            val hist = remember(ep) { ThermalGuard.history(ctx) }
            val pats = remember(ep) { ThermalGuard.patterns(ctx) }
            SectionCard(tr("Riwayat & pola", "History & patterns"), Icons.Rounded.History) {
                if (hist.isEmpty()) Hint(tr("Belum ada kejadian panas tercatat. Aktifkan pemantauan latar agar kejadian dan polanya terekam.",
                    "No heat events yet. Turn on background monitoring to record events and their patterns."))
                else {
                    if (pats.isNotEmpty()) {
                        Text(tr("Sering panas karena:", "Often hot because of:"), fontWeight = FontWeight.SemiBold)
                        pats.take(3).forEach { (k, n) -> Text("• $k ($n×)", style = MaterialTheme.typography.bodySmall) }
                    }
                    val df = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                    hist.takeLast(5).reversed().forEach { h ->
                        Text(
                            "${df.format(Date(h.start))} · ${"%.1f".format(h.peak)}°C · ${(h.end - h.start) / 60_000} ${tr("mnt", "min")} · ${ThermalGuard.causeLabel(h.cause)}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
    }
}

/** Tindakan cepat: selalu tampil, tanpa menunggu hasil analisis. */
@Composable
private fun QuickActions(ctx: Context) {
    SectionCard(tr("Tindakan cepat", "Quick actions"), Icons.Rounded.Bolt) {
        val items = listOf(
            Triple(Icons.Rounded.LightMode, tr("Turunkan kecerahan", "Lower brightness"), ThermalGuard.Act.Brightness),
            Triple(Icons.Rounded.BatterySaver, tr("Hemat daya", "Power saving"), ThermalGuard.Act.PowerSaver),
            Triple(Icons.Rounded.BatteryChargingFull, tr("Pengaturan baterai", "Battery settings"), ThermalGuard.Act.BatterySettings),
            Triple(Icons.Rounded.Apps, tr("Aplikasi aktif", "Active apps"), ThermalGuard.Act.RamScreen),
        )
        items.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (icon, label, act) -> QuickBtn(icon, label, Modifier.weight(1f)) { perform(ctx, act) } }
            }
        }
    }
}

@Composable
private fun QuickBtn(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    FilledTonalButton(onClick = onClick, modifier = modifier, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)) {
        Icon(icon, null)
        Spacer(Modifier.width(6.dp))
        Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
    }
}
