package id.periyadi.pydroid.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import id.periyadi.pydroid.R
import id.periyadi.pydroid.ui.components.InfoRow
import id.periyadi.pydroid.ui.components.SectionCard
import id.periyadi.pydroid.util.tr

object AppInfo {
    const val NAME = "PY-Droid"
    const val AUTHOR = "Periyadi"
    const val EMAIL = "periyadi@telkomuniversity.ac.id"
    const val REPO = "https://github.com/periyad1/PY-Droid"
}

@Composable
fun AboutScreen() {
    val ctx = LocalContext.current
    val version = remember {
        try {
            val pi = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
            "${pi.versionName} (${pi.longVersionCode})"
        } catch (_: Throwable) {
            "?"
        }
    }
    fun open(url: String) = try {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (_: Throwable) {
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Image(painterResource(R.drawable.about_logo), null, Modifier.size(96.dp).clip(RoundedCornerShape(26.dp)))
                Text(AppInfo.NAME, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
                Text(tr("Versi $version", "Version $version"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    tr("Monitor perangkat & tools dalam satu aplikasi. Bagian dari keluarga aplikasi PY.",
                        "Device monitor & tools in one app. Part of the PY app family."),
                    textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 6.dp, start = 16.dp, end = 16.dp),
                )
            }
        }
        item {
            SectionCard(tr("Pengembang", "Developer"), Icons.Rounded.Person) {
                InfoRow(tr("Pembuat", "Author"), AppInfo.AUTHOR)
                InfoRow("Email", AppInfo.EMAIL)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = { open("mailto:${AppInfo.EMAIL}?subject=PY-Droid%20$version") }) { Text(tr("Kirim email", "Send email")) }
                }
            }
        }
        item { UpdateCard() }
        item {
            SectionCard(tr("Kode sumber", "Source code"), Icons.Rounded.Code) {
                InfoRow("GitHub", "periyad1/PY-Droid")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = { open("${AppInfo.REPO}/releases") }) { Text(tr("Riwayat rilis", "Release history")) }
                    OutlinedButton(onClick = { open(AppInfo.REPO) }) { Text(tr("Buka repo", "Open repo")) }
                }
            }
        }
        item {
            SectionCard(tr("Dukung pengembangan PY-Droid", "Support PY-Droid development"), Icons.Rounded.Favorite) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White)
                            .padding(12.dp),
                    ) {
                        Image(
                            bitmap = ImageBitmap.imageResource(R.drawable.donate_qr), contentDescription = "QRIS",
                            modifier = Modifier.size(220.dp),
                            filterQuality = FilterQuality.None,
                        )
                    }
                }
                Text(
                    tr("Pindai QRIS dengan DANA, GoPay, OVO, ShopeePay, atau m-banking. Nominal bebas — terima kasih!",
                        "Scan this QRIS code with any Indonesian e-wallet or mobile banking app. Any amount — thank you!"),
                    textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    tr("Tip: tangkap layar halaman ini, lalu pilih gambar QR dari galeri di aplikasi pembayaran.",
                        "Tip: take a screenshot of this page, then pick the QR image from your gallery in the payment app."),
                    textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        item { LegalCard(open = { open(it) }) }
        item {
            SectionCard(tr("Keluarga aplikasi PY", "PY app family"), null) {
                InfoRow("PY-Sys", tr("Monitor & pembersih menu bar (macOS)", "Menu bar monitor & cleaner (macOS)"))
                InfoRow("PY-Surf", tr("Browser riset (macOS)", "Research browser (macOS)"))
                InfoRow("PY-Droid", tr("Monitor & tools (Android)", "Monitor & tools (Android)"))
            }
        }
    }
}

/** Penafian, ringkasan privasi, dan lisensi (aset di assets/licenses). */
@Composable
private fun LegalCard(open: (String) -> Unit) {
    val ctx = LocalContext.current
    var shown by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
    SectionCard(tr("Lisensi, privasi & penafian", "License, privacy & disclaimer"), Icons.Rounded.Gavel) {
        Text(
            tr("PY-Droid diberikan apa adanya, tanpa jaminan. Fitur hapus, pindah, bersihkan, dan ekstrak mengubah file Anda: periksa sebelum mengonfirmasi dan cadangkan data penting. Pengembang tidak bertanggung jawab atas kehilangan data.",
                "PY-Droid is provided as is, without warranty. Delete, move, clean and extract change your files: check before confirming and back up important data. The developer is not liable for any data loss."),
            style = MaterialTheme.typography.bodySmall,
        )
        Text(
            tr("Privasi: tanpa akun, iklan, analitik, atau pelacak. Data tetap di HP Anda; internet hanya dipakai untuk speed test, ping/DNS, dan cek pembaruan.",
                "Privacy: no accounts, ads, analytics or trackers. Data stays on your phone; the internet is only used for speed test, ping/DNS and update checks."),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = { open("${AppInfo.REPO}/blob/main/PRIVACY.md") }) { Text(tr("Kebijakan privasi", "Privacy policy")) }
            OutlinedButton(onClick = { shown = "licenses/PY-Droid-MIT.txt" }) { Text(tr("Lisensi", "License")) }
        }
        androidx.compose.material3.TextButton(onClick = { shown = "licenses/third_party.txt" }) {
            Text(tr("Komponen sumber terbuka", "Open-source components"))
        }
    }
    shown?.let { path ->
        val text = androidx.compose.runtime.remember(path) {
            runCatching { ctx.assets.open(path).bufferedReader().use { it.readText() } }.getOrDefault("")
        }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { shown = null },
            title = { Text(path.substringAfterLast('/').removeSuffix(".txt")) },
            text = {
                androidx.compose.foundation.layout.Box(Modifier.limitHeight()) {
                    Text(text, style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()))
                }
            },
            confirmButton = {
                Row {
                    if (path.endsWith("third_party.txt")) {
                        androidx.compose.material3.TextButton(onClick = { shown = "licenses/Apache-2.0.txt" }) { Text("Apache 2.0") }
                        androidx.compose.material3.TextButton(onClick = { shown = "licenses/SpaceGrotesk-OFL.txt" }) { Text("OFL") }
                    }
                    androidx.compose.material3.TextButton(onClick = { shown = null }) { Text(tr("Tutup", "Close")) }
                }
            },
        )
    }
}

private fun Modifier.limitHeight() = this.then(Modifier.heightIn(max = 420.dp))
