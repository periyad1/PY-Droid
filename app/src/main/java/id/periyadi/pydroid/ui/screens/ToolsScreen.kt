package id.periyadi.pydroid.ui.screens

import id.periyadi.pydroid.widget.WidgetUpdater
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.BatteryChargingFull
import id.periyadi.pydroid.util.tr
import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.WifiFind
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.PictureInPicture
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.periyadi.pydroid.Tool
import id.periyadi.pydroid.overlay.OverlayService
import id.periyadi.pydroid.ui.components.Hint

@Composable
fun ToolsScreen(onOpen: (Tool) -> Unit) {
    val ctx = LocalContext.current
    val overlayOn by OverlayService.running.collectAsStateWithLifecycle()
    var canDraw by remember { mutableStateOf(Settings.canDrawOverlays(ctx)) }
    var wantOverlay by remember { mutableStateOf(false) }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        OverlayService.start(ctx)
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        canDraw = Settings.canDrawOverlays(ctx)
        if (wantOverlay && canDraw) {
            wantOverlay = false
            OverlayService.start(ctx)
        }
    }

    fun toggleOverlay(on: Boolean) {
        if (!on) {
            OverlayService.stop(ctx); return
        }
        if (!Settings.canDrawOverlays(ctx)) {
            wantOverlay = true
            ctx.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}")))
            return
        }
        if (Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        else OverlayService.start(ctx)
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            ToolCard(Icons.Rounded.Folder, "File Manager", tr("Lokal & cloud (OneDrive, Dropbox, Drive): salin, pindah, hapus, ganti nama, upload", "Local & cloud (OneDrive, Dropbox, Drive): copy, move, delete, rename, upload")) { onOpen(Tool.FILES) }
        }
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(tr("RAM & Aplikasi Aktif", "RAM & Active Apps"), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
                    RamCleanButton()
                }
            }
        }
        item { ToolCard(Icons.Rounded.CleaningServices, tr("Pembersih & Analisis File", "Cleaner & File Analysis"), tr("File besar, duplikat, unduhan lama, APK sisa, folder kosong", "Large files, duplicates, old downloads, leftover APKs, empty folders")) { onOpen(Tool.CLEANER) } }
        item { ToolCard(Icons.Rounded.Apps, tr("Manajer Aplikasi", "App Manager"), tr("Ukuran, pemakaian data, waktu layar, ekspor APK, copot", "Size, data usage, screen time, APK export, uninstall")) { onOpen(Tool.APPS) } }
        item {
            ToolCard(Icons.Rounded.BatteryChargingFull, tr("Riwayat & Peringatan Baterai", "Battery History & Alerts"),
                tr("Grafik 24 jam, perkiraan sisa waktu, peringatan batas isi 80% & suhu", "24-hour chart, time-left estimate, 80% charge & temperature alerts")) { onOpen(Tool.BATTERY) }
        }
        item {
            ToolCard(Icons.Rounded.Lan, tr("Pemindai Jaringan", "Network Scanner"),
                tr("Perangkat yang terhubung ke Wi-Fi Anda, layanan terbuka, panel router", "Devices on your Wi-Fi, open services, router panel")) { onOpen(Tool.LAN) }
        }
        item {
            ToolCard(Icons.Rounded.Security, tr("Audit Izin Aplikasi", "App Permission Audit"),
                tr("Aplikasi yang bisa akses lokasi, kamera, mikrofon, SMS, aksesibilitas, dll.", "Apps with location, camera, mic, SMS, accessibility access & more")) { onOpen(Tool.PERMS) }
        }
        item {
            ToolCard(Icons.Rounded.Widgets, tr("Widget Layar Utama", "Home Screen Widget"),
                tr("Ketuk untuk menambahkan widget CPU/RAM/baterai ke beranda", "Tap to add the CPU/RAM/battery widget to your home screen")) {
                if (!WidgetUpdater.requestPin(ctx)) android.widget.Toast.makeText(
                    ctx,
                    tr("Tekan lama layar utama → Widget → PY-Droid", "Long-press the home screen → Widgets → PY-Droid"),
                    android.widget.Toast.LENGTH_LONG,
                ).show()
            }
        }
        item { ToolCard(Icons.Rounded.Speed, "Speed Test", tr("Ping, jitter, unduh & unggah (server Cloudflare)", "Ping, jitter, download & upload (Cloudflare servers)")) { onOpen(Tool.SPEED) } }
        item {
            ToolCard(Icons.Rounded.WifiFind, "Wi-Fi Analyzer", tr("Jaringan Wi-Fi sekitar, sinyal, kanal, grafik & saran kanal", "Nearby Wi-Fi networks, signal, channels, graph & best channel")) { onOpen(Tool.WIFI) }
        }
        item { ToolCard(Icons.Rounded.Router, "Ping & DNS", tr("Latensi ke host mana pun, uji resolusi DNS", "Latency to any host, DNS lookup test")) { onOpen(Tool.PING) } }
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.PictureInPicture, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(tr("Overlay Melayang", "Floating Overlay"), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
                            Text(
                                tr("CPU, RAM, suhu, dan kecepatan jaringan di atas aplikasi lain", "CPU, RAM, temperature and network speed on top of other apps"),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(checked = overlayOn, onCheckedChange = { toggleOverlay(it) })
                    }
                    if (!canDraw) Hint(tr("Perlu izin \"Tampilkan di atas aplikasi lain\". Saat sakelar dinyalakan, Anda akan diarahkan ke pengaturannya.", "Needs \"Appear on top\" permission. Turning the switch on takes you to that setting."))
                    Hint(tr("Geser overlay untuk memindahkan, ketuk untuk membuka PY-Droid. Diperbarui tiap 1,5 detik.", "Drag the overlay to move it, tap to open PY-Droid. Updates every 1.5 seconds."))
                }
            }
        }
    }
}

@Composable
private fun ToolCard(icon: ImageVector, title: String, sub: String, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
                Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
