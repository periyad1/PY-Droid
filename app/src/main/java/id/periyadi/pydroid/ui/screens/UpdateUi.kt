package id.periyadi.pydroid.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.periyadi.pydroid.data.Updater
import id.periyadi.pydroid.ui.components.Hint
import id.periyadi.pydroid.ui.components.InfoRow
import id.periyadi.pydroid.ui.components.SectionCard
import id.periyadi.pydroid.ui.theme.Good
import id.periyadi.pydroid.util.bytes
import id.periyadi.pydroid.util.pct
import id.periyadi.pydroid.util.tr

/** Kartu pembaruan di halaman Tentang. */
@Composable
fun UpdateCard() {
    val ctx = LocalContext.current
    val s by Updater.state.collectAsStateWithLifecycle()
    val current = Updater.currentVersion(ctx)
    LaunchedEffect(Unit) { Updater.autoCheck(ctx) }

    SectionCard(tr("Pembaruan", "Updates"), Icons.Rounded.SystemUpdate) {
        InfoRow(tr("Versi terpasang", "Installed version"), current)
        val rel = s.latest
        if (rel != null) InfoRow(tr("Versi terbaru", "Latest version"), rel.version)
        val newer = rel != null && Updater.isNewer(rel.version, current)
        when {
            s.checking -> {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Hint(tr("Memeriksa GitHub…", "Checking GitHub…"))
            }
            s.downloading -> {
                LinearProgressIndicator(progress = { s.progress }, modifier = Modifier.fillMaxWidth())
                Hint(tr("Mengunduh… ${pct(s.progress)}", "Downloading… ${pct(s.progress)}"))
            }
            s.downloaded -> {
                Text(tr("Unduhan selesai.", "Download complete."), color = Good, fontWeight = FontWeight.SemiBold)
                Button(onClick = {
                    val f = java.io.File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS), "PY-Droid-${rel!!.version}.apk")
                    if (!id.periyadi.pydroid.data.SelfInstaller.installDownloaded(ctx, f)) Updater.openInstaller(ctx)
                }, modifier = Modifier.fillMaxWidth()) { Text(tr("Pasang sekarang", "Install now")) }
                InstallHint()
            }
            newer -> {
                Text(
                    tr("Versi ${rel!!.version} tersedia", "Version ${rel!!.version} is available") +
                        if (rel.size > 0) " · ${rel.size.bytes()}" else "",
                    fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary,
                )
                Button(onClick = { Updater.download(ctx) }, modifier = Modifier.fillMaxWidth()) {
                    Text(tr("Perbarui sekarang", "Update now"))
                }
            }
            rel != null -> Text(tr("PY-Droid sudah versi terbaru.", "PY-Droid is up to date."), color = Good)
        }
        s.error?.let { Hint(it) }
        if (!s.checking && !s.downloading) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { Updater.check(ctx) }) { Text(tr("Periksa pembaruan", "Check for updates")) }
            }
        }
    }
}

@Composable
private fun InstallHint() {
    Hint(
        tr(
            "Daftar Unduhan akan terbuka: ketuk PY-Droid-…apk, lalu Pasang. Bisa juga lewat notifikasi \"Unduhan selesai\". Data & pengaturan tetap tersimpan.",
            "The Downloads list opens: tap PY-Droid-…apk, then Install. You can also use the \"Download complete\" notification. Your data and settings are kept.",
        ),
    )
}

/** Dialog otomatis saat aplikasi dibuka dan ada versi baru. */
@Composable
fun UpdateDialog() {
    val ctx = LocalContext.current
    val s by Updater.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { Updater.autoCheck(ctx) }
    val rel = s.latest ?: return
    if (!Updater.isNewer(rel.version, Updater.currentVersion(ctx)) || s.dismissedVersion == rel.version) return
    if (s.downloading || s.downloaded) return

    AlertDialog(
        onDismissRequest = { Updater.dismiss() },
        icon = { androidx.compose.material3.Icon(Icons.Rounded.SystemUpdate, null) },
        title = { Text(tr("PY-Droid ${rel.version} tersedia", "PY-Droid ${rel.version} available")) },
        text = {
            Column(Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(tr("Versi Anda: ${Updater.currentVersion(ctx)}", "Your version: ${Updater.currentVersion(ctx)}"))
                if (rel.notes.isNotBlank()) Text(rel.notes.take(1200), style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            Button(onClick = { Updater.download(ctx); Updater.dismiss() }) { Text(tr("Perbarui", "Update")) }
        },
        dismissButton = { TextButton(onClick = { Updater.dismiss() }) { Text(tr("Nanti", "Later")) } },
    )
}
