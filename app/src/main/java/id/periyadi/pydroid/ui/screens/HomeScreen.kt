package id.periyadi.pydroid.ui.screens

import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.periyadi.pydroid.Nav
import id.periyadi.pydroid.Tool
import id.periyadi.pydroid.data.ActiveApp
import id.periyadi.pydroid.data.ActiveApps
import id.periyadi.pydroid.data.AppSettings
import id.periyadi.pydroid.data.LiveMetrics
import id.periyadi.pydroid.data.NetDetails
import id.periyadi.pydroid.data.NetInfo
import id.periyadi.pydroid.data.Snapshot
import id.periyadi.pydroid.tools.AppRepo
import id.periyadi.pydroid.tools.Cleaner
import id.periyadi.pydroid.ui.components.LoadingBox
import id.periyadi.pydroid.ui.components.Sparkline
import id.periyadi.pydroid.ui.components.UsageBar
import id.periyadi.pydroid.ui.theme.Accent
import id.periyadi.pydroid.ui.theme.Danger
import id.periyadi.pydroid.ui.theme.Good
import id.periyadi.pydroid.ui.theme.Grotesk
import id.periyadi.pydroid.ui.theme.Violet
import id.periyadi.pydroid.ui.theme.Warn
import id.periyadi.pydroid.ui.theme.levelColor
import id.periyadi.pydroid.util.Lang
import id.periyadi.pydroid.util.bytes
import id.periyadi.pydroid.util.duration
import id.periyadi.pydroid.util.f1
import id.periyadi.pydroid.util.ghz
import id.periyadi.pydroid.util.rate
import id.periyadi.pydroid.util.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import kotlin.math.roundToInt

/** Skor kesehatan 0–100 + kalimat status, dari data yang benar-benar terbaca. */
private data class Health(val score: Int, val title: String, val line: String)

private fun health(s: Snapshot, issues: Int): Health {
    var sc = 100
    val b = s.battery
    when {
        b.tempC >= 43 -> sc -= 20
        b.tempC >= 39 -> sc -= 8
    }
    if (s.thermalStatus >= 3) sc -= 15 else if (s.thermalStatus >= 1) sc -= 5
    val ramAvail = s.ramAvail.toFloat() / s.ramTotal
    if (ramAvail < 0.08f) sc -= 15 else if (ramAvail < 0.15f) sc -= 6
    if (s.storageUsedFrac > 0.92f) sc -= 20 else if (s.storageUsedFrac > 0.82f) sc -= 8
    b.healthPct?.let { if (it < 80) sc -= 15 else if (it < 88) sc -= 6 }
    if (!b.charging && b.levelPct <= 15) sc -= 5
    sc = sc.coerceIn(0, 100)
    val title = when {
        sc >= 85 -> tr("Kondisi baik", "Looking good")
        sc >= 65 -> tr("Perlu sedikit perhatian", "Needs a little attention")
        else -> tr("Perlu perhatian", "Needs attention")
    }
    val temp = if (b.tempC >= 39) tr("Suhu agak tinggi", "Running warm") else tr("Suhu normal", "Temperature normal")
    val ram = if (ramAvail < 0.15f) tr("RAM menipis", "RAM is low") else tr("RAM aman", "RAM is fine")
    val more = if (issues > 0) tr(" $issues hal bisa dirapikan.", " $issues things to tidy up.") else tr(" Tidak ada yang perlu ditindak.", " Nothing to fix.")
    return Health(sc, title, "$temp, ${ram.replaceFirstChar { it.lowercase() }}.$more")
}

private data class Suggestion(val icon: ImageVector, val color: Color, val title: String, val sub: String, val action: String, val tool: Tool)

private fun suggestions(s: Snapshot, apps: List<ActiveApp>, dupBytes: Long, guardOn: Boolean): List<Suggestion> {
    val out = ArrayList<Suggestion>()
    apps.firstOrNull { it.advice() != null }?.let { a ->
        out += Suggestion(
            Icons.Rounded.Timer, Warn,
            tr("${a.label} jalan di latar ${duration(a.backgroundMs)}", "${a.label} in background for ${duration(a.backgroundMs)}"),
            tr("Dibuka ${duration(a.screenTodayMs)} hari ini", "Opened ${duration(a.screenTodayMs)} today"),
            tr("Batasi", "Restrict"), Tool.RAM,
        )
    }
    if (s.storageUsedFrac > 0.82f) out += Suggestion(
        Icons.Rounded.SdStorage, Warn,
        tr("Penyimpanan ${(s.storageUsedFrac * 100).roundToInt()}% terpakai", "Storage ${(s.storageUsedFrac * 100).roundToInt()}% full"),
        tr("Sisa ${s.storageFree.bytes()} · cari file besar & duplikat", "${s.storageFree.bytes()} left · find large files & duplicates"),
        tr("Pindai", "Scan"), Tool.CLEANER,
    )
    if (dupBytes > 200_000_000) out += Suggestion(
        Icons.Rounded.ContentCopy, Accent,
        tr("${dupBytes.bytes()} file duplikat", "${dupBytes.bytes()} of duplicate files"),
        tr("Dari pemindaian terakhir", "From the last scan"),
        tr("Tinjau", "Review"), Tool.CLEANER,
    )
    val b = s.battery
    if (b.tempC >= 40) out += Suggestion(
        Icons.Rounded.Thermostat, Danger,
        tr("Baterai hangat ${f1(b.tempC)}°C", "Battery warm ${f1(b.tempC)}°C"),
        tr("Hentikan game/kamera sebentar, lepas casing saat mengisi", "Pause games/camera, remove the case while charging"),
        tr("Detail", "Details"), Tool.BATTERY,
    )
    b.healthPct?.let { h ->
        if (h < 88) out += Suggestion(
            Icons.Rounded.BatteryAlert, Warn,
            tr("Kesehatan baterai $h%", "Battery health $h%"),
            tr("Aktifkan Perlindungan baterai (berhenti di 80%)", "Turn on Battery protection (stops at 80%)"),
            tr("Detail", "Details"), Tool.BATTERY,
        )
    }
    if (s.ramAvail.toFloat() / s.ramTotal < 0.12f) out += Suggestion(
        Icons.Rounded.Memory, Warn, tr("RAM hampir habis", "RAM almost full"),
        tr("Lihat aplikasi yang aktif di latar", "See which apps run in the background"), tr("Lihat", "View"), Tool.RAM,
    )
    if (!guardOn && out.size < 2) out += Suggestion(
        Icons.Rounded.NotificationsActive, Violet, tr("Aktifkan pemantau baterai", "Turn on the battery monitor"),
        tr("Riwayat 24 jam & peringatan isi 80%", "24-hour history & 80% charge alert"), tr("Aktifkan", "Turn on"), Tool.BATTERY,
    )
    return out.take(3)
}

private fun go(t: Tool) {
    Nav.request.value = t
}

@Composable
fun HomeScreen() {
    val ctx = LocalContext.current
    val st by LiveMetrics.state.collectAsStateWithLifecycle()
    val prefs by AppSettings.prefs.collectAsStateWithLifecycle()
    val scan by Cleaner.result.collectAsStateWithLifecycle()
    val s = st.snapshot
    val apps by produceState(emptyList<ActiveApp>()) {
        while (true) {
            value = if (AppRepo.hasUsageAccess(ctx)) withContext(Dispatchers.IO) { runCatching { ActiveApps.read(ctx) }.getOrDefault(emptyList()) } else emptyList()
            delay(120_000)
        }
    }
    val net by produceState<NetDetails?>(null) {
        while (true) {
            value = withContext(Dispatchers.IO) { runCatching { NetInfo.read(ctx) }.getOrNull() }
            delay(5000)
        }
    }
    val deviceName = remember {
        runCatching { Settings.Global.getString(ctx.contentResolver, Settings.Global.DEVICE_NAME) }.getOrNull() ?: android.os.Build.MODEL
    }
    if (s == null) {
        LoadingBox(tr("Membaca sensor…", "Reading sensors…")); return
    }
    val sug = suggestions(s, apps, scan?.duplicateWaste ?: 0L, prefs.batteryGuard)
    val h = health(s, sug.size)

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item { Header(deviceName) }
        item { HealthHero(h) }
        item { Tiles(s, st.cpu) }
        item { QuickActions() }
        item { SuggestionCard(sug) }
        item { NetCard(s, st.rx, st.tx, net) }
    }
}

@Composable
private fun Header(deviceName: String) {
    val now = remember { Date() }
    val hour = remember { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
    val greet = when (hour) {
        in 4..10 -> tr("Selamat pagi", "Good morning")
        in 11..14 -> tr("Selamat siang", "Good afternoon")
        in 15..17 -> tr("Selamat sore", "Good afternoon")
        else -> tr("Selamat malam", "Good evening")
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                "$greet · " + SimpleDateFormat("EEEE, d MMM", Lang.locale).format(now),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(deviceName, style = MaterialTheme.typography.headlineSmall, maxLines = 1)
        }
        RoundIcon(Icons.Rounded.Settings, tr("Pengaturan", "Settings")) { go(Tool.SETTINGS) }
        Spacer(Modifier.width(8.dp))
        RoundIcon(Icons.Rounded.Info, tr("Tentang", "About")) { go(Tool.ABOUT) }
    }
}

@Composable
private fun RoundIcon(icon: ImageVector, desc: String, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), RoundedCornerShape(14.dp)),
    ) { Icon(icon, desc, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
}

@Composable
private fun Panel(modifier: Modifier = Modifier, radius: Int = 24, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(radius.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), RoundedCornerShape(radius.dp))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content,
    )
}

@Composable
private fun HealthHero(h: Health) {
    val track = MaterialTheme.colorScheme.surfaceVariant
    val color = when {
        h.score >= 85 -> MaterialTheme.colorScheme.primary
        h.score >= 65 -> Warn
        else -> Danger
    }
    Panel(radius = 28) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(116.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val sw = 12.dp.toPx()
                    val arc = Size(size.width - sw, size.height - sw)
                    val tl = Offset(sw / 2, sw / 2)
                    drawArc(track, -90f, 360f, false, tl, arc, style = Stroke(sw))
                    drawArc(color, -90f, 360f * h.score / 100f, false, tl, arc, style = Stroke(sw, cap = StrokeCap.Round))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${h.score}", fontFamily = Grotesk, fontWeight = FontWeight.Bold, fontSize = 36.sp)
                    Text(tr("skor kesehatan", "health score"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.width(18.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(h.title, style = MaterialTheme.typography.titleLarge)
                Text(h.line, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun Tile(label: String, big: String, unit: String, sub: String, modifier: Modifier, onClick: () -> Unit, extra: @Composable () -> Unit) {
    Column(
        modifier
            .clip(RoundedCornerShape(22.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(label.uppercase(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(big, fontFamily = Grotesk, fontWeight = FontWeight.Bold, fontSize = 30.sp, maxLines = 1)
            Text(unit, fontFamily = Grotesk, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 3.dp, bottom = 4.dp), maxLines = 1)
        }
        Box(Modifier.fillMaxWidth().height(34.dp), contentAlignment = Alignment.Center) { extra() }
        Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

@Composable
private fun Tiles(s: Snapshot, cpuHist: List<Float>) {
    val b = s.battery
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Tile(
                "CPU", s.cpuLoad?.let { "${(it * 100).roundToInt()}" } ?: "–", "%",
                "${s.cores.size} ${tr("inti", "cores")} · ${ghz(s.cores.mapNotNull { it.curKHz }.maxOrNull())}",
                Modifier.weight(1f), { Nav.tab.value = 2 },
            ) { Sparkline(cpuHist.takeLast(40), MaterialTheme.colorScheme.primary, Modifier.fillMaxSize(), max = 1f) }
            Tile(
                "RAM", s.ramAvail.bytes().substringBefore(' '), s.ramAvail.bytes().substringAfter(' ') + tr(" bebas", " free"),
                tr("${(s.ramTotal - s.ramAvail).bytes()} dari ${s.ramTotal.bytes()}", "${(s.ramTotal - s.ramAvail).bytes()} of ${s.ramTotal.bytes()}"),
                Modifier.weight(1f), { go(Tool.RAM) },
            ) { UsageBar(s.ramUsedFrac, levelColor(s.ramUsedFrac)) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Tile(
                tr("Baterai", "Battery"), "${b.levelPct}", "%",
                "${f1(b.tempC)} °C" + (b.healthPct?.let { tr(" · sehat $it%", " · health $it%") } ?: ""),
                Modifier.weight(1f), { go(Tool.BATTERY) },
            ) { UsageBar(b.levelPct / 100f, if (b.charging) Good else if (b.levelPct <= 15) Danger else MaterialTheme.colorScheme.primary) }
            Tile(
                tr("Penyimpanan", "Storage"), s.storageFree.bytes().substringBefore(' '), s.storageFree.bytes().substringAfter(' ') + tr(" bebas", " free"),
                tr("${(s.storageTotal - s.storageFree).bytes()} dari ${s.storageTotal.bytes()}", "${(s.storageTotal - s.storageFree).bytes()} of ${s.storageTotal.bytes()}"),
                Modifier.weight(1f), { go(Tool.CLEANER) },
            ) { UsageBar(s.storageUsedFrac, levelColor(s.storageUsedFrac)) }
        }
    }
}

@Composable
private fun QuickActions() {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(tr("Aksi cepat", "Quick actions"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(
                Triple(Icons.Rounded.CleaningServices, tr("Bersihkan", "Clean"), Tool.CLEANER),
                Triple(Icons.Rounded.Speed, "Speed test", Tool.SPEED),
                Triple(Icons.Rounded.Folder, "File", Tool.FILES),
                Triple(Icons.Rounded.Lock, "PY-Hide", Tool.PYHIDE),
            ).forEach { (icon, label, tool) ->
                Column(
                    Modifier
                        .weight(1f)
                        .height(84.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .border(BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), RoundedCornerShape(20.dp))
                        .clickable { go(tool) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.height(8.dp))
                    Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun SuggestionCard(list: List<Suggestion>) {
    Panel {
        Text(tr("Saran untuk Anda", "Suggestions for you"), style = MaterialTheme.typography.titleMedium)
        if (list.isEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.CheckCircle, null, tint = Good)
                Spacer(Modifier.width(10.dp))
                Text(tr("Semua aman. Tidak ada yang perlu ditindak sekarang.", "All good. Nothing needs action right now."), style = MaterialTheme.typography.bodyMedium)
            }
        }
        list.forEachIndexed { i, sg ->
            if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(sg.color.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) { Icon(sg.icon, null, tint = sg.color, modifier = Modifier.size(20.dp)) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(sg.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    Text(sg.sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton(onClick = { go(sg.tool) }) { Text(sg.action) }
            }
        }
    }
}

@Composable
private fun NetCard(s: Snapshot, rx: List<Float>, tx: List<Float>, net: NetDetails?) {
    Panel(Modifier.clickable { Nav.tab.value = 2; Nav.monitorNet.value = true }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(tr("Jaringan", "Network"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            val w = net?.wifi
            Text(
                when {
                    net == null -> ""
                    !net.connected -> tr("Tidak terhubung", "Offline")
                    w != null -> listOfNotNull(w.standard?.substringBefore(" ("), NetInfo.rssiQuality(w.rssi)).joinToString(" · ")
                    else -> net.type
                },
                style = MaterialTheme.typography.labelLarge,
                color = if (net?.connected == false) Danger else Good,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            Column {
                Text(tr("↓ Unduh", "↓ Download"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(rate(s.rxRate), fontFamily = Grotesk, fontWeight = FontWeight.Bold, fontSize = 22.sp)
            }
            Column {
                Text(tr("↑ Unggah", "↑ Upload"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(rate(s.txRate), fontFamily = Grotesk, fontWeight = FontWeight.Bold, fontSize = 22.sp)
            }
        }
        val mx = ((rx + tx).maxOrNull() ?: 1f).coerceAtLeast(10_000f)
        Box(Modifier.fillMaxWidth().height(44.dp)) {
            Sparkline(rx.takeLast(60), MaterialTheme.colorScheme.primary, Modifier.fillMaxSize(), max = mx)
            Sparkline(tx.takeLast(60), Violet, Modifier.fillMaxSize(), max = mx, fill = false)
        }
    }
}
