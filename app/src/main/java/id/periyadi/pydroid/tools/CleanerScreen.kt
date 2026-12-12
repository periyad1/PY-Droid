package id.periyadi.pydroid.tools

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.os.StatFs
import android.os.storage.StorageManager
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.periyadi.pydroid.ui.components.Dot
import id.periyadi.pydroid.ui.components.Hint
import id.periyadi.pydroid.ui.components.InfoRow
import id.periyadi.pydroid.ui.components.SectionCard
import id.periyadi.pydroid.ui.components.StackedBar
import id.periyadi.pydroid.ui.theme.Accent
import id.periyadi.pydroid.ui.theme.Accent2
import id.periyadi.pydroid.ui.theme.Danger
import id.periyadi.pydroid.ui.theme.Good
import id.periyadi.pydroid.ui.theme.Violet
import id.periyadi.pydroid.ui.theme.Warn
import id.periyadi.pydroid.util.ago
import id.periyadi.pydroid.util.bytes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val catColors = mapOf(
    FileCategory.IMAGES to Accent,
    FileCategory.VIDEO to Violet,
    FileCategory.AUDIO to Accent2,
    FileCategory.DOCS to Good,
    FileCategory.APK to Warn,
    FileCategory.ARCHIVES to Color(0xFFE5C07B),
    FileCategory.OTHER to Color(0xFF6B7380),
)

private enum class CTab(val label: String) { LARGE("File besar"), DUP("Duplikat"), OLD("Unduhan lama"), APK("APK"), EMPTY("Folder kosong") }

private fun hasAllFiles(): Boolean = Environment.isExternalStorageManager()

private fun openAllFilesSetting(ctx: Context) {
    try {
        ctx.startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${ctx.packageName}")))
    } catch (_: Throwable) {
        ctx.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
    }
}

private fun openStorageCleanup(ctx: Context) {
    try {
        ctx.startActivity(Intent(StorageManager.ACTION_MANAGE_STORAGE))
    } catch (_: Throwable) {
        ctx.startActivity(Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS))
    }
}

@Composable
fun CleanerScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var granted by remember { mutableStateOf(hasAllFiles()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { granted = hasAllFiles() }

    val scanning by Cleaner.scanning.collectAsStateWithLifecycle()
    val progress by Cleaner.progress.collectAsStateWithLifecycle()
    val result by Cleaner.result.collectAsStateWithLifecycle()
    var tab by remember { mutableStateOf(CTab.LARGE) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var confirm by remember { mutableStateOf(false) }
    var cacheSize by remember { mutableLongStateOf(Cleaner.dirSize(ctx.cacheDir)) }
    var deleteTick by remember { mutableIntStateOf(0) }

    val st = remember(deleteTick, result) { StatFs(Environment.getDataDirectory().path) }

    if (!granted) {
        Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionCard("Izin dibutuhkan", Icons.Rounded.Lock) {
                Text("Untuk memindai file besar, duplikat, dan sisa unduhan, PY-Droid perlu izin \"Akses semua file\".")
                Hint("Pemindaian berjalan sepenuhnya di HP. Tidak ada file yang dikirim ke mana pun, dan tidak ada yang dihapus tanpa konfirmasi Anda.")
                Button(onClick = { openAllFilesSetting(ctx) }) { Text("Buka pengaturan izin") }
            }
            SectionCard("Cache aplikasi lain", Icons.Rounded.CleaningServices) {
                Hint("Sejak Android 11, aplikasi pihak ketiga tidak bisa menghapus cache aplikasi lain. Gunakan menu pembersih bawaan Samsung:")
                FilledTonalButton(onClick = { openStorageCleanup(ctx) }) { Text("Buka pembersih penyimpanan sistem") }
            }
        }
        return
    }

    val r = result
    val list: List<Any> = when (tab) {
        CTab.LARGE -> r?.large ?: emptyList()
        CTab.DUP -> r?.duplicates ?: emptyList()
        CTab.OLD -> r?.oldDownloads ?: emptyList()
        CTab.APK -> r?.apks ?: emptyList()
        CTab.EMPTY -> r?.emptyDirs ?: emptyList()
    }
    val selBytes = remember(selected, r) {
        val all = (r?.large.orEmpty() + r?.duplicates.orEmpty().flatten() + r?.oldDownloads.orEmpty() + r?.apks.orEmpty())
            .associateBy { it.path }
        selected.sumOf { all[it]?.size ?: 0L }
    }

    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                SectionCard("Penyimpanan", Icons.Rounded.FolderOpen) {
                    val used = st.totalBytes - st.availableBytes
                    Row { Text("Terpakai", Modifier.weight(1f)); Text("${used.bytes()} / ${st.totalBytes.bytes()}", fontWeight = FontWeight.SemiBold) }
                    if (r != null) {
                        val total = st.totalBytes.toFloat()
                        StackedBar(FileCategory.entries.map { (r.categories[it] ?: 0L) / total to catColors.getValue(it) })
                        FileCategory.entries.forEach { c ->
                            val b = r.categories[c] ?: 0L
                            if (b > 0) Row(verticalAlignment = Alignment.CenterVertically) {
                                Dot(catColors.getValue(c), 8.dp); Spacer(Modifier.width(8.dp))
                                Text("${c.label} (${r.categoryCounts[c] ?: 0})", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                                Text(b.bytes(), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        Hint("Sisa (${(used - r.totalBytes).coerceAtLeast(0).bytes()}) = sistem, aplikasi, dan data aplikasi yang tidak bisa dibaca dari luar.")
                    }
                    if (scanning) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        Hint(progress.ifEmpty { "Memulai…" })
                        OutlinedButton(onClick = { Cleaner.cancel() }) { Text("Batalkan") }
                    } else {
                        Button(onClick = { selected = emptySet(); Cleaner.scan() }) {
                            Text(if (r == null) "Pindai penyimpanan" else "Pindai ulang")
                        }
                    }
                }
            }
            item {
                SectionCard("Cache", Icons.Rounded.CleaningServices) {
                    InfoRow("Cache PY-Droid", cacheSize.bytes())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = {
                            ctx.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
                            cacheSize = Cleaner.dirSize(ctx.cacheDir)
                        }) { Text("Bersihkan") }
                        OutlinedButton(onClick = { openStorageCleanup(ctx) }) { Text("Cache app lain…") }
                    }
                    Hint("Cache aplikasi lain hanya bisa dibersihkan lewat menu sistem (Android 11+).")
                }
            }
            if (r != null) {
                item {
                    val counts = mapOf(
                        CTab.LARGE to "${r.large.size}",
                        CTab.DUP to "${r.duplicates.size} · ${r.duplicateWaste.bytes()}",
                        CTab.OLD to "${r.oldDownloads.size}",
                        CTab.APK to "${r.apks.size}",
                        CTab.EMPTY to "${r.emptyDirs.size}",
                    )
                    ScrollableTabRow(
                        selectedTabIndex = tab.ordinal,
                        edgePadding = 0.dp,
                        containerColor = MaterialTheme.colorScheme.background,
                    ) {
                        CTab.entries.forEach { t ->
                            Tab(selected = tab == t, onClick = { tab = t }, text = { Text("${t.label} (${counts[t]})") })
                        }
                    }
                }
                item {
                    Hint(
                        when (tab) {
                            CTab.LARGE -> "File ≥ 100 MB, terbesar di atas."
                            CTab.DUP -> "Isi file identik (dicek dengan hash). File terbaru di tiap grup tidak dipilih otomatis."
                            CTab.OLD -> "File di folder Download yang tidak diubah > ${Cleaner.OLD_DAYS} hari."
                            CTab.APK -> "File installer APK yang tertinggal. Aman dihapus jika aplikasinya sudah terpasang."
                            CTab.EMPTY -> "Folder tanpa isi."
                        }
                    )
                }
                if (tab == CTab.DUP && r.duplicates.isNotEmpty()) item {
                    TextButton(onClick = {
                        selected = selected + r.duplicates.flatMap { g -> g.drop(1).map { it.path } }
                    }) { Text("Pilih semua salinan (sisakan 1 per grup)") }
                }
                if (list.isEmpty()) item { Hint("Tidak ada item.") }
                when (tab) {
                    CTab.DUP -> r.duplicates.forEachIndexed { gi, g ->
                        item(key = "g$gi-${g.first().path}") {
                            Text(
                                "Grup ${gi + 1} · ${g.size} file × ${g.first().size.bytes()}",
                                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(top = 6.dp),
                            )
                        }
                        items(g, key = { "d" + it.path }) { e ->
                            FileRow(e, e.path in selected) { on -> selected = if (on) selected + e.path else selected - e.path }
                        }
                    }
                    CTab.EMPTY -> items(r.emptyDirs, key = { "e$it" }) { p ->
                        val on = p in selected
                        Row(
                            Modifier.fillMaxWidth().clickable { selected = if (on) selected - p else selected + p },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(on, { selected = if (it) selected + p else selected - p })
                            Text(p.removePrefix(Cleaner.rootPath), style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    else -> {
                        @Suppress("UNCHECKED_CAST")
                        items(list as List<FEntry>, key = { "f" + it.path }) { e ->
                            FileRow(e, e.path in selected) { on -> selected = if (on) selected + e.path else selected - e.path }
                        }
                    }
                }
            }
        }

        if (selected.isNotEmpty()) {
            Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, tonalElevation = 3.dp) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${selected.size} dipilih", fontWeight = FontWeight.SemiBold)
                        if (selBytes > 0) Text(selBytes.bytes(), style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton(onClick = { selected = emptySet() }) { Text("Batal") }
                    Button(onClick = { confirm = true }, colors = ButtonDefaults.buttonColors(containerColor = Danger)) {
                        Icon(Icons.Rounded.Delete, null); Spacer(Modifier.width(6.dp)); Text("Hapus")
                    }
                }
            }
        }
    }

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Hapus ${selected.size} item?") },
            text = { Text("${if (selBytes > 0) selBytes.bytes() + " akan dibebaskan. " else ""}File yang dihapus tidak masuk ke Sampah dan tidak bisa dikembalikan.") },
            confirmButton = {
                TextButton(onClick = {
                    confirm = false
                    val toDelete = selected
                    scope.launch {
                        val (n, freed) = withContext(Dispatchers.IO) { Cleaner.delete(ctx, toDelete) }
                        selected = emptySet()
                        deleteTick++
                        Toast.makeText(ctx, "$n item dihapus · ${freed.bytes()} dibebaskan", Toast.LENGTH_LONG).show()
                    }
                }) { Text("Hapus permanen", color = Danger) }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Batal") } },
        )
    }
}

@Composable
private fun FileRow(e: FEntry, checked: Boolean, onToggle: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onToggle(!checked) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked, onToggle)
        Column(Modifier.weight(1f)) {
            Text(e.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                "${e.folder} · ${ago(e.modified)}",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Box(Modifier.padding(start = 8.dp)) {
            Text(e.size.bytes(), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        }
    }
}
