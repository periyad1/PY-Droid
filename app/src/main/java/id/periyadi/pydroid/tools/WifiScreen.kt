package id.periyadi.pydroid.tools

import id.periyadi.pydroid.ui.components.StatGrid
import id.periyadi.pydroid.ui.components.Stat
import id.periyadi.pydroid.ui.components.DetailHero
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.periyadi.pydroid.ui.components.Hint
import id.periyadi.pydroid.ui.components.SectionCard
import id.periyadi.pydroid.ui.components.UsageBar
import id.periyadi.pydroid.ui.theme.Danger
import id.periyadi.pydroid.ui.theme.Good
import id.periyadi.pydroid.ui.theme.Warn
import id.periyadi.pydroid.util.ago
import id.periyadi.pydroid.util.tr
import kotlinx.coroutines.delay
import kotlin.math.abs

private val apPalette = listOf(
    Color(0xFF2EC4B6), Color(0xFF7AA2F7), Color(0xFFFF9F43), Color(0xFFC792EA), Color(0xFF7BD88F),
    Color(0xFFFF6B9D), Color(0xFFE5C07B), Color(0xFF56B6C2), Color(0xFFF78C6C), Color(0xFFB2CCD6),
)

private fun apColor(bssid: String) = apPalette[abs(bssid.hashCode()) % apPalette.size]

private fun signalColor(rssi: Int) = when {
    rssi >= -60 -> Good
    rssi >= -75 -> Warn
    else -> Danger
}

@Composable
fun WifiScreen() {
    val ctx = LocalContext.current
    val s by WifiScan.state.collectAsStateWithLifecycle()
    var band by rememberSaveable { mutableIntStateOf(0) } // 0 = semua
    var permTick by remember { mutableIntStateOf(0) }
    val perms = remember {
        buildList {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.NEARBY_WIFI_DEVICES)
        }.toTypedArray()
    }
    val hasPerm = remember(permTick) {
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    }
    var locOn by remember { mutableStateOf(true) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { permTick++ }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        permTick++
        locOn = ctx.getSystemService(LocationManager::class.java).isLocationEnabled
    }
    if (hasPerm) {
        LifecycleResumeEffect(Unit) {
            WifiScan.start(ctx)
            onPauseOrDispose { WifiScan.stop(ctx) }
        }
        // Pindai ulang tiap 15 detik (Android membatasi 4 pemindaian per 2 menit)
        LaunchedEffect(Unit) {
            while (true) {
                delay(15_000); WifiScan.scan(ctx)
            }
        }
    }

    val aps = s.aps.filter { band == 0 || it.band == band }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        s.aps.firstOrNull { it.connected }?.let { c ->
            item {
                DetailHero(
                    value = "${c.rssi}", unit = "dBm",
                    title = c.ssid.ifEmpty { tr("Terhubung", "Connected") },
                    line = tr("Kanal ${c.channel} · ${bandLabel(c.band)} · ${c.widthMhz} MHz", "Channel ${c.channel} · ${bandLabel(c.band)} · ${c.widthMhz} MHz") + (c.standard?.let { " · $it" } ?: ""),
                    color = signalColor(c.rssi),
                    progress = ((c.rssi + 100) / 70f).coerceIn(0f, 1f),
                    scaleLabels = Triple(tr("lemah", "weak"), "", tr("sangat kuat", "excellent")),
                )
            }
        }
        if (!hasPerm || !locOn) {
            item {
                SectionCard(tr("Izin dibutuhkan", "Permission required"), Icons.Rounded.Wifi) {
                    Text(
                        tr("Android hanya memberikan daftar Wi-Fi sekitar jika aplikasi punya izin lokasi dan Lokasi HP sedang aktif. PY-Droid tidak menyimpan atau mengirim lokasi Anda.",
                            "Android only shares nearby Wi-Fi networks with apps that have location permission while Location is on. PY-Droid does not store or send your location."),
                    )
                    if (!hasPerm) Button(onClick = { launcher.launch(perms) }) { Text(tr("Beri izin", "Grant permission")) }
                    if (!locOn) Button(onClick = { ctx.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }) {
                        Text(tr("Nyalakan Lokasi", "Turn on Location"))
                    }
                }
            }
            if (!hasPerm) return@LazyColumn
        }

        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0 to tr("Semua", "All"), 2 to "2,4 GHz", 5 to "5 GHz", 6 to "6 GHz").forEach { (b, label) ->
                        val n = if (b == 0) s.aps.size else s.aps.count { it.band == b }
                        FilterChip(band == b, { band = b }, label = { Text("$label ($n)") })
                    }
                }
                IconButton(onClick = { WifiScan.scan(ctx) }) { Icon(Icons.Rounded.Refresh, tr("Pindai ulang", "Rescan")) }
            }
            if (s.scanning) LinearProgressIndicator(Modifier.fillMaxWidth())
            Hint(
                (if (s.lastScan > 0) tr("Pindai terakhir: ${ago(s.lastScan)}", "Last scan: ${ago(s.lastScan)}") else tr("Memindai…", "Scanning…")) +
                    if (s.throttled) tr(" · dibatasi Android (maks. 4×/2 menit)", " · throttled by Android (max 4×/2 min)") else "",
            )
            s.error?.let { Text(it, color = Danger, style = MaterialTheme.typography.bodySmall) }
        }

        if (s.aps.isNotEmpty()) {
            val graphBand = if (band == 0) 2 else band
            item {
                SectionCard(tr("Grafik kanal ${bandLabel(graphBand)}", "Channel graph ${bandLabel(graphBand)}"), Icons.Rounded.ShowChart) {
                    if (band == 0) Hint(tr("Pilih pita di atas untuk melihat grafik 5/6 GHz.", "Pick a band above to see the 5/6 GHz graph."))
                    ChannelGraph(s.aps.filter { it.band == graphBand }, graphBand)
                    BestChannel(s.aps, graphBand)
                }
            }
        }

        items(aps, key = { it.bssid + it.freq }) { ap -> ApRow(ap) }
        if (aps.isEmpty() && s.lastScan > 0) item { Hint(tr("Tidak ada jaringan di pita ini.", "No networks on this band.")) }
    }
}

private fun bandLabel(b: Int) = when (b) {
    2 -> "2,4 GHz"; 5 -> "5 GHz"; else -> "6 GHz"
}

@Composable
private fun ApRow(ap: Ap) {
    SectionCard(
        ap.ssid.ifEmpty { tr("(SSID tersembunyi)", "(hidden SSID)") },
        if (ap.connected) Icons.Rounded.Star else null,
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Warna yang sama dengan kurvanya di grafik kanal
                Box(Modifier.size(12.dp).clip(CircleShape).background(apColor(ap.bssid)))
                Spacer(Modifier.width(8.dp))
                Text("${ap.rssi} dBm", color = signalColor(ap.rssi), fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
            }
        },
    ) {
        UsageBar(((ap.rssi + 100) / 70f).coerceIn(0f, 1f), signalColor(ap.rssi), height = 6.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Meta(tr("Kanal", "Channel"), "${ap.channel}")
            Meta(tr("Pita", "Band"), bandLabel(ap.band))
            Meta(tr("Lebar", "Width"), "${ap.widthMhz} MHz")
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (ap.security.startsWith("WPA") || ap.security == "OWE" || ap.security == "WEP") Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                null, Modifier.padding(end = 4.dp).width(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                listOfNotNull(ap.security, ap.standard, ap.bssid).joinToString("  ·  "),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        if (ap.connected) Text(tr("Terhubung ke jaringan ini", "Connected to this network"), color = Good, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun Meta(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}

/** Frekuensi tengah (MHz) untuk nomor kanal di pita [band]. */
private fun chFreq(band: Int, ch: Int): Float = when (band) {
    2 -> if (ch == 14) 2484f else 2407f + 5f * ch
    5 -> 5000f + 5f * ch
    else -> 5950f + 5f * ch
}

/**
 * Grafik "bukit" per access point: lebar = lebar kanal, tinggi = kekuatan sinyal.
 * Tiap bukit diberi nama SSID di puncaknya, angka kanal diletakkan tepat di frekuensinya, dan ada legenda warna.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChannelGraph(aps: List<Ap>, band: Int) {
    val grid = MaterialTheme.colorScheme.outlineVariant
    val label = MaterialTheme.colorScheme.onSurfaceVariant
    val measurer = rememberTextMeasurer()
    val (fMin, fMax) = when (band) {
        2 -> 2392f to 2497f
        5 -> 5150f to 5895f
        else -> 5945f to 7125f
    }
    val ticks = when (band) {
        2 -> (1..13).toList()
        5 -> listOf(36, 52, 100, 116, 132, 149, 165)
        else -> listOf(1, 33, 65, 97, 129, 161, 193, 225)
    }
    val sorted = aps.sortedByDescending { it.rssi } // label sinyal terkuat ditempatkan dulu
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Canvas(Modifier.fillMaxWidth().height(210.dp)) {
            val w = size.width
            val axis = 18.dp.toPx()   // ruang angka kanal di bawah
            val topPad = 30.dp.toPx() // ruang nama SSID di atas puncak tertinggi
            val h = size.height - axis
            fun x(f: Float) = (f - fMin) / (fMax - fMin) * w
            fun y(dbm: Int) = h - ((dbm + 100).coerceIn(0, 70) / 70f) * (h - topPad)
            listOf(-90, -70, -50, -30).forEach { d ->
                drawLine(grid, Offset(0f, y(d)), Offset(w, y(d)), strokeWidth = 1f)
            }
            // Bukit
            sorted.reversed().forEach { ap ->
                val c = apColor(ap.bssid)
                val half = ap.widthMhz / 2f
                val x0 = x(ap.centerFreq - half)
                val x1 = x(ap.centerFreq + half)
                val top = y(ap.rssi)
                val p = Path().apply {
                    moveTo(x0, h)
                    cubicTo(x0 + (x1 - x0) * 0.1f, top, x1 - (x1 - x0) * 0.1f, top, x1, h)
                }
                drawPath(p, c.copy(alpha = 0.18f))
                drawPath(p, c, style = Stroke(2.dp.toPx()))
            }
            // Nama SSID di puncak, digeser ke atas bila bertabrakan dengan label lain
            val placed = mutableListOf<androidx.compose.ui.geometry.Rect>()
            sorted.forEach { ap ->
                val c = apColor(ap.bssid)
                val name = ap.ssid.ifEmpty { "?" }.let { if (it.length > 14) it.take(13) + "…" else it }
                val layout = measurer.measure(name, TextStyle(fontSize = 10.sp, fontWeight = FontWeight.SemiBold))
                val tw = layout.size.width.toFloat()
                val th = layout.size.height.toFloat()
                // Puncak kurva Bézier ± 0,75 × tinggi kontrol
                val peak = h - (h - y(ap.rssi)) * 0.75f
                var left = (x(ap.centerFreq.toFloat()) - tw / 2).coerceIn(0f, w - tw)
                var topY = (peak - th - 2.dp.toPx()).coerceAtLeast(0f)
                var r = androidx.compose.ui.geometry.Rect(left, topY, left + tw, topY + th)
                var guard = 0
                while (placed.any { it.overlaps(r) } && guard < 6) {
                    topY = (topY - th).coerceAtLeast(0f)
                    if (topY == 0f) left = (left + tw * 0.6f).coerceAtMost(w - tw)
                    r = androidx.compose.ui.geometry.Rect(left, topY, left + tw, topY + th)
                    guard++
                }
                placed += r
                drawText(layout, color = c, topLeft = Offset(left, topY))
            }
            // Angka kanal tepat di posisi frekuensinya
            ticks.forEach { ch ->
                val t = measurer.measure("$ch", TextStyle(fontSize = 10.sp))
                val cx = x(chFreq(band, ch))
                drawLine(grid, Offset(cx, h), Offset(cx, h + 3.dp.toPx()), strokeWidth = 1f)
                drawText(t, color = label, topLeft = Offset((cx - t.size.width / 2f).coerceIn(0f, w - t.size.width), h + 4.dp.toPx()))
            }
        }
        // Legenda: warna → SSID (kanal, dBm)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            sorted.forEach { ap ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(apColor(ap.bssid)))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "${ap.ssid.ifEmpty { tr("(tersembunyi)", "(hidden)") }} · ch${ap.channel} · ${ap.rssi}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (ap.connected) FontWeight.Bold else FontWeight.Normal,
                    )
                }
            }
        }
        Hint(tr("Sumbu tegak: −100 s.d. −30 dBm. Makin tinggi bukit, makin kuat sinyalnya. Titik warna di tiap kartu jaringan di bawah sama dengan warna kurvanya.",
            "Vertical axis: −100 to −30 dBm. Taller hill = stronger signal. The colour dot on each network card below matches its curve."))
    }
}

@Composable
private fun BestChannel(aps: List<Ap>, band: Int) {
    val scores = WifiScan.candidateChannels(band).map { it to WifiScan.congestion(aps, band, it) }
    val best = scores.minByOrNull { it.second } ?: return
    Text(
        tr("Kanal paling lega: ${best.first}", "Least crowded channel: ${best.first}"),
        fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary,
    )
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        scores.forEach { (ch, sc) ->
            Text(
                "ch$ch: ${"%.1f".format(sc)}", style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace,
                color = if (ch == best.first) Good else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    Hint(tr("Berguna saat mengatur router: pilih kanal dengan skor kepadatan terendah.", "Handy when configuring a router: pick the channel with the lowest congestion score."))
}
