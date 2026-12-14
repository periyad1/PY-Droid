package id.periyadi.pydroid.widget

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import id.periyadi.pydroid.battery.BatteryService
import id.periyadi.pydroid.data.AppSettings
import id.periyadi.pydroid.util.tr

/** Pilih jenis widget (ringkas / lengkap) dan mode real-time. */
@Composable
fun WidgetSetupDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val p by AppSettings.prefs.collectAsState()
    val notif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    fun pin(full: Boolean) {
        if (!WidgetUpdater.requestPin(ctx, full)) Toast.makeText(
            ctx, tr("Tekan lama layar utama → Widget → PY-Droid", "Long-press the home screen → Widgets → PY-Droid"), Toast.LENGTH_LONG,
        ).show()
    }

    fun setLive(on: Boolean) {
        AppSettings.update(ctx) { it.copy(widgetLive = on) }
        if (on && Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) notif.launch(Manifest.permission.POST_NOTIFICATIONS)
        BatteryService.sync(ctx)
        if (on && !WidgetUpdater.hasWidgets(ctx)) Toast.makeText(
            ctx, tr("Pasang widget dulu; real-time mulai jalan setelah widget ada di layar utama.",
                "Add a widget first; live mode starts once a widget is on the home screen."), Toast.LENGTH_LONG,
        ).show()
        else WidgetUpdater.update(ctx, null)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text(tr("Selesai", "Done")) } },
        title = { Text(tr("Widget beranda", "Home widget")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Choice(Icons.Rounded.Dashboard, tr("Lengkap (4×3)", "Full (4×3)"),
                    tr("Cincin CPU, RAM, memori, baterai + suhu baterai & CPU, status panas, kecepatan jaringan, sinyal, grafik lalu lintas, uptime.",
                        "CPU, RAM, storage & battery rings + battery/CPU temperature, thermal state, network speed, signal, traffic graph, uptime.")) { pin(true) }
                Choice(Icons.Rounded.ViewAgenda, tr("Ringkas (4×2)", "Compact (4×2)"),
                    tr("Bilah CPU, RAM, memori, baterai & suhu.", "CPU, RAM, storage, battery bars & temperature.")) { pin(false) }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(tr("Real-time", "Live updates"), fontWeight = FontWeight.SemiBold)
                        Text(
                            tr("Perbarui widget tiap beberapa detik selama layar menyala (berhenti saat layar mati). Menampilkan notifikasi senyap — syarat Android untuk proses latar.",
                                "Refresh widgets every few seconds while the screen is on (pauses when off). Shows a silent notification — required by Android for background work."),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Switch(p.widgetLive, { setLive(it) })
                }
                if (p.widgetLive) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(2, 3, 5, 10).forEach { sec ->
                        FilterChip(
                            selected = p.widgetLiveSec == sec,
                            onClick = { AppSettings.update(ctx) { it.copy(widgetLiveSec = sec) }; BatteryService.sync(ctx) },
                            label = { Text(tr("$sec dtk", "${sec}s")) },
                        )
                    }
                }
                if (!p.widgetLive) Text(
                    tr("Tanpa real-time, Android hanya memperbarui widget ±30 menit sekali (lebih sering saat PY-Droid terbuka atau Penjaga Suhu/Pemantau baterai aktif). Tombol ⟳ di widget memperbarui seketika.",
                        "Without live mode Android refreshes widgets only about every 30 minutes (more often while PY-Droid is open or Thermal Guard/Battery monitor is on). The ⟳ button refreshes instantly."),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
    )
}

@Composable
private fun Choice(icon: ImageVector, title: String, desc: String, onClick: () -> Unit) {
    Surface(
        Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(28.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.SemiBold)
                Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(tr("Ketuk untuk menambahkan", "Tap to add"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}
