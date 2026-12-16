package id.periyadi.pydroid.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PictureInPicture
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.WifiFind
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.periyadi.pydroid.Tool
import id.periyadi.pydroid.data.AppSettings
import id.periyadi.pydroid.overlay.OverlayService
import id.periyadi.pydroid.ui.components.Hint
import id.periyadi.pydroid.ui.theme.Accent2
import id.periyadi.pydroid.ui.theme.Good
import id.periyadi.pydroid.ui.theme.Violet
import id.periyadi.pydroid.ui.theme.Warn
import id.periyadi.pydroid.util.tr
import id.periyadi.pydroid.widget.WidgetUpdater

/** Satu alat di layar Tools. [tool] null = aksi khusus (overlay, widget). */
private data class ToolItem(
    val key: String,
    val icon: ImageVector,
    val title: String,
    val sub: String,
    val color: Color,
    val tool: Tool?,
)

private data class ToolGroup(val title: String, val items: List<ToolItem>)

@Composable
private fun groups(overlayOn: Boolean): List<ToolGroup> {
    val perf = MaterialTheme.colorScheme.primary
    return listOf(
        ToolGroup(
            tr("Performa", "Performance"), listOf(
                ToolItem("RAM", Icons.Rounded.Memory, tr("RAM & aplikasi aktif", "RAM & active apps"), tr("Rincian & siapa di latar", "Breakdown & who runs in background"), perf, Tool.RAM),
                ToolItem("THERMAL", Icons.Rounded.Thermostat, tr("Penjaga Suhu", "Thermal Guard"), tr("Analisis penyebab panas", "Why your phone heats up"), Warn, Tool.THERMAL),
                ToolItem("BATTERY", Icons.Rounded.BatteryChargingFull, tr("Riwayat baterai", "Battery history"), tr("Grafik 24 jam & peringatan", "24-hour chart & alerts"), Good, Tool.BATTERY),
            ),
        ),
        ToolGroup(
            tr("Penyimpanan", "Storage"), listOf(
                ToolItem("CLEANER", Icons.Rounded.CleaningServices, tr("Pembersih", "Cleaner"), tr("Duplikat, file besar, APK sisa", "Duplicates, large files, leftover APKs"), Warn, Tool.CLEANER),
                ToolItem("FILES", Icons.Rounded.Folder, "File Manager", tr("Lokal & cloud", "Local & cloud"), Warn, Tool.FILES),
                ToolItem("APPS", Icons.Rounded.Apps, tr("Manajer aplikasi", "App manager"), tr("Ukuran, data, ekspor APK", "Size, data, APK export"), Warn, Tool.APPS),
            ),
        ),
        ToolGroup(
            tr("Jaringan", "Network"), listOf(
                ToolItem("SPEED", Icons.Rounded.Speed, "Speed test", tr("Ping, unduh, unggah", "Ping, download, upload"), Accent2, Tool.SPEED),
                ToolItem("WIFI", Icons.Rounded.WifiFind, "Wi-Fi Analyzer", tr("Kanal & sinyal sekitar", "Nearby channels & signal"), Accent2, Tool.WIFI),
                ToolItem("LAN", Icons.Rounded.Lan, tr("Pemindai jaringan", "Network scanner"), tr("Siapa di Wi-Fi Anda", "Who is on your Wi-Fi"), Accent2, Tool.LAN),
                ToolItem("PING", Icons.Rounded.Router, "Ping & DNS", tr("Latensi ke host", "Latency to a host"), Accent2, Tool.PING),
            ),
        ),
        ToolGroup(
            tr("Utilitas", "Utilities"), listOf(
                ToolItem("QR", Icons.Rounded.QrCodeScanner, tr("Pemindai QR", "QR scanner"), tr("Pindai, cek tautan, buat QR Wi-Fi", "Scan, check links, make Wi-Fi QR"), Accent2, Tool.QR),
            ),
        ),
        ToolGroup(
            tr("Keamanan & tampilan", "Security & display"), listOf(
                ToolItem("PYHIDE", Icons.Rounded.Lock, "PY-Hide", tr("Brankas file terenkripsi", "Encrypted file vault"), Violet, Tool.PYHIDE),
                ToolItem("PERMS", Icons.Rounded.Security, tr("Audit izin", "Permission audit"), tr("Izin berisiko per aplikasi", "Risky permissions per app"), Violet, Tool.PERMS),
                ToolItem(
                    "OVERLAY", Icons.Rounded.PictureInPicture, tr("Overlay melayang", "Floating overlay"),
                    if (overlayOn) tr("Aktif · ketuk untuk mematikan", "On · tap to turn off") else tr("CPU/RAM di atas aplikasi", "CPU/RAM over other apps"),
                    Violet, null,
                ),
                ToolItem("WIDGET", Icons.Rounded.Widgets, tr("Widget beranda", "Home widget"), tr("Ringkas / lengkap · real-time", "Compact / full · live"), Violet, null),
            ),
        ),
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ToolsScreen(onOpen: (Tool) -> Unit) {
    val ctx = LocalContext.current
    val prefs by AppSettings.prefs.collectAsStateWithLifecycle()
    val overlayOn by OverlayService.running.collectAsStateWithLifecycle()
    var wantOverlay by remember { mutableStateOf(false) }
    var widgetDlg by remember { mutableStateOf(false) }
    if (widgetDlg) id.periyadi.pydroid.widget.WidgetSetupDialog { widgetDlg = false }
    var query by rememberSaveable { mutableStateOf("") }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { OverlayService.start(ctx) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (wantOverlay && Settings.canDrawOverlays(ctx)) {
            wantOverlay = false
            OverlayService.start(ctx)
        }
    }

    fun toggleOverlay() {
        if (overlayOn) {
            OverlayService.stop(ctx); return
        }
        if (!Settings.canDrawOverlays(ctx)) {
            wantOverlay = true
            Toast.makeText(ctx, tr("Izinkan \"Tampilkan di atas aplikasi lain\"", "Allow \"Appear on top\""), Toast.LENGTH_SHORT).show()
            ctx.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}")))
            return
        }
        if (Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) else OverlayService.start(ctx)
    }

    fun run(item: ToolItem) {
        val t = item.tool
        when {
            t != null -> onOpen(t)
            item.key == "OVERLAY" -> toggleOverlay()
            item.key == "WIDGET" -> widgetDlg = true
        }
    }

    fun togglePin(key: String) {
        val wasPinned = key in AppSettings.prefs.value.pinned
        AppSettings.update(ctx) { p -> p.copy(pinned = if (key in p.pinned) p.pinned - key else (p.pinned + key).takeLast(4)) }
        Toast.makeText(ctx, if (wasPinned) tr("Lepas sematan", "Unpinned") else tr("Disematkan", "Pinned"), Toast.LENGTH_SHORT).show()
    }

    val all = groups(overlayOn)
    val flat = all.flatMap { it.items }
    val q = query.trim()

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item {
            OutlinedTextField(
                value = query, onValueChange = { query = it }, singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(tr("Cari alat… (mis. duplikat, ping)", "Search tools… (e.g. duplicates, ping)")) },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                ),
            )
        }
        if (q.isNotEmpty()) {
            val hits = flat.filter { it.title.contains(q, true) || it.sub.contains(q, true) }
            item { TileGrid(hits, prefs.pinned, { run(it) }, { togglePin(it) }) }
            if (hits.isEmpty()) item { Hint(tr("Tidak ada alat yang cocok.", "No matching tools.")) }
        } else {
            val pins = prefs.pinned.mapNotNull { k -> flat.firstOrNull { it.key == k } }
            if (pins.isNotEmpty()) item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(tr("Disematkan", "Pinned"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        pins.forEach { t ->
                            Row(
                                Modifier
                                    .height(44.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(t.color.copy(alpha = 0.16f))
                                    .combinedClickable(onClick = { run(t) }, onLongClick = { togglePin(t.key) })
                                    .padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(t.icon, null, tint = t.color, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(8.dp))
                                Text(t.title, color = t.color, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
            all.forEach { g ->
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(g.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            Text(
                                tr("${g.items.size} alat", "${g.items.size} tools"),
                                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        TileGrid(g.items, prefs.pinned, { run(it) }, { togglePin(it) })
                    }
                }
            }
            item { Hint(tr("Tekan lama sebuah alat untuk menyematkan / melepasnya (maks. 4).", "Long-press a tool to pin / unpin it (max 4).")) }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TileGrid(items: List<ToolItem>, pinned: List<String>, onClick: (ToolItem) -> Unit, onLong: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { t ->
                    Column(
                        Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 118.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .border(BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), RoundedCornerShape(22.dp))
                            .combinedClickable(onClick = { onClick(t) }, onLongClick = { onLong(t.key) })
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row {
                            Box(
                                Modifier.size(40.dp).clip(RoundedCornerShape(13.dp)).background(t.color.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center,
                            ) { Icon(t.icon, null, tint = t.color, modifier = Modifier.size(21.dp)) }
                            Spacer(Modifier.weight(1f))
                            if (t.key in pinned) {
                                Icon(Icons.Rounded.PushPin, tr("Disematkan", "Pinned"), tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                            }
                        }
                        Text(t.title, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyLarge)
                        Text(t.sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}
