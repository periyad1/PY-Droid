package id.periyadi.pydroid.tools

import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.periyadi.pydroid.ui.components.Hint
import id.periyadi.pydroid.ui.components.InfoRow
import id.periyadi.pydroid.ui.theme.Good
import id.periyadi.pydroid.ui.theme.Warn
import id.periyadi.pydroid.util.bytes
import id.periyadi.pydroid.util.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private data class ApkMeta(
    val label: String?,
    val pkg: String?,
    val version: String?,
    val code: Long,
    val icon: ImageBitmap?,
    val installedVersion: String?,
    val installedCode: Long?,
    val size: Long,
)

@Suppress("DEPRECATION")
private fun readApk(pm: PackageManager, path: String): ApkMeta {
    val f = File(path)
    val pi: PackageInfo? = try {
        if (Build.VERSION.SDK_INT >= 33) pm.getPackageArchiveInfo(path, PackageManager.PackageInfoFlags.of(0))
        else pm.getPackageArchiveInfo(path, 0)
    } catch (_: Throwable) {
        null
    }
    val ai = pi?.applicationInfo?.apply { sourceDir = path; publicSourceDir = path }
    val label = try { ai?.loadLabel(pm)?.toString() } catch (_: Throwable) { null }
    val icon = try { ai?.loadIcon(pm)?.toBitmap(96, 96)?.asImageBitmap() } catch (_: Throwable) { null }
    val installed = pi?.packageName?.let {
        try {
            pm.getPackageInfo(it, 0)
        } catch (_: Throwable) {
            null
        }
    }
    return ApkMeta(label, pi?.packageName, pi?.versionName, pi?.longVersionCode ?: 0, icon, installed?.versionName, installed?.longVersionCode, f.length())
}

/** Dialog info APK: PY-Droid tidak memasang APK sendiri (tanpa izin pasang = aman dari Play Protect). */
@Composable
fun ApkDialog() {
    val ctx = LocalContext.current
    val path by FileOpener.apkPrompt.collectAsStateWithLifecycle()
    val p = path ?: return
    val meta by produceState<ApkMeta?>(null, p) { value = withContext(Dispatchers.IO) { readApk(ctx.packageManager, p) } }
    val close = { FileOpener.apkPrompt.value = null }

    AlertDialog(
        onDismissRequest = close,
        icon = {
            val ic = meta?.icon
            if (ic != null) Image(ic, null, Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)))
            else Icon(Icons.Rounded.Android, null)
        },
        title = { Text(meta?.label ?: File(p).name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val m = meta
                if (m == null) Hint(tr("Membaca APK…", "Reading APK…"))
                else if (m.pkg == null) Text(tr("File ini bukan APK yang valid atau rusak.", "This file is not a valid APK or is damaged."), color = Warn)
                else {
                    InfoRow(tr("Paket", "Package"), m.pkg)
                    InfoRow(tr("Versi APK", "APK version"), "${m.version ?: "?"} (${m.code})")
                    InfoRow(tr("Ukuran", "Size"), m.size.bytes())
                    val status = when {
                        m.installedCode == null -> tr("Belum terpasang", "Not installed") to MaterialTheme.colorScheme.onSurface
                        m.code > m.installedCode -> tr("Pembaruan dari ${m.installedVersion}", "Update from ${m.installedVersion}") to Good
                        m.code == m.installedCode -> tr("Versi yang sama sudah terpasang", "Same version already installed") to MaterialTheme.colorScheme.onSurfaceVariant
                        else -> tr("Lebih lama dari yang terpasang (${m.installedVersion})", "Older than installed (${m.installedVersion})") to Warn
                    }
                    InfoRow(tr("Status", "Status"), status.first, status.second)
                }
                Hint(
                    tr(
                        "Untuk keamanan, PY-Droid tidak memasang aplikasi sendiri. Ketuk \"Buka di Files\", lalu ketuk file APK di sana untuk memasang.",
                        "For safety, PY-Droid does not install apps itself. Tap \"Open in Files\", then tap the APK there to install it.",
                    ),
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                val ok = FileOpener.openFolder(ctx, File(p).parentFile ?: File(p))
                if (!ok) Toast.makeText(ctx, tr("Aplikasi Files tidak ditemukan", "No Files app found"), Toast.LENGTH_SHORT).show()
                close()
            }) { Text(tr("Buka di Files", "Open in Files")) }
        },
        dismissButton = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { runCatching { FileOps.share(ctx, listOf(p)) }; close() }) { Text(tr("Bagikan", "Share")) }
                Spacer(Modifier.width(4.dp))
                TextButton(onClick = close) { Text(tr("Tutup", "Close")) }
            }
        },
    )
}
