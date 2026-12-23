package id.periyadi.pydroid.tools

import id.periyadi.pydroid.ui.components.StatGrid
import id.periyadi.pydroid.ui.components.Stat
import id.periyadi.pydroid.ui.components.DetailHero
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.runtime.produceState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import id.periyadi.pydroid.util.tr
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
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.itemsIndexed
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

internal val catColors = mapOf(
    FileCategory.IMAGES to Accent,
    FileCategory.VIDEO to Violet,
    FileCategory.AUDIO to Accent2,
    FileCategory.DOCS to Good,
    FileCategory.APK to Warn,
    FileCategory.ARCHIVES to Color(0xFFE5C07B),
    FileCategory.OTHER to Color(0xFF6B7380),
)

private enum class CTab(private val idL: String, private val enL: String) { LARGE("File besar", "Large files"), DUP("Duplikat", "Duplicates"), OLD("Unduhan lama", "Old downloads"), APK("APK", "APK"), EMPTY("Folder kosong", "Empty folders"); val label: String get() = tr(idL, enL) }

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
    val prefs by id.periyadi.pydroid.data.AppSettings.prefs.collectAsStateWithLifecycle()
    // Menu tekan-lama, penampil foto/video, dan dialog aksi satu file
    var menuFor by remember { mutableStateOf<String?>(null) }
    var viewer by remember { mutableStateOf<Pair<List<java.io.File>, Int>?>(null) }
    var single by remember { mutableStateOf<String?>(null) }
    var renameOf by remember { mutableStateOf<String?>(null) }
    var detailsOf by remember { mutableStateOf<String?>(null) }
    fun toast(m: String) = Toast.makeText(ctx, m, Toast.LENGTH_SHORT).show()

    fun openFile(path: String, siblings: List<FEntry>) {
        val f = java.io.File(path)
        if (!f.exists()) { toast(tr("File sudah tidak ada", "File no longer exists")); Cleaner.forget(listOf(path)); return }
        if (prefs.fmInternalViewer && isViewable(f)) {
            val media = siblings.map { java.io.File(it.path) }.filter { isViewable(it) && it.exists() }
            viewer = media to media.indexOfFirst { it.absolutePath == f.absolutePath }.coerceAtLeast(0)
        } else FileOpener.open(ctx, path)
    }

    fun action(e: FEntry, act: String, siblings: List<FEntry>, group: List<FEntry>?) {
        val path = e.path
        when (act) {
            "open" -> openFile(path, siblings)
            "openwith" -> FileOpener.openExternal(ctx, path)
            "keep" -> group?.let { g ->
                selected = selected - path + g.filter { it.path != path }.map { it.path }
                toast(tr("File ini dipertahankan; ${g.size - 1} salinan lain dipilih untuk dihapus", "Keeping this file; ${g.size - 1} other copies selected for deletion"))
            }
            "mark" -> selected = if (path in selected) selected - path else selected + path
            "folder" -> {
                FileOps.openAt.value = java.io.File(path).parent
                id.periyadi.pydroid.Nav.request.value = id.periyadi.pydroid.Tool.FILES
            }
            "copy", "move" -> {
                FileOps.clip.value = FileClip(if (act == "copy") ClipMode.COPY else ClipMode.MOVE, listOf(path))
                toast(tr("Buka folder tujuan, lalu ketuk Tempel", "Open the destination folder, then tap Paste"))
                FileOps.openAt.value = java.io.File(path).parent
                id.periyadi.pydroid.Nav.request.value = id.periyadi.pydroid.Tool.FILES
            }
            "rename" -> renameOf = path
            "share" -> runCatching { FileOps.share(ctx, listOf(path)) }
            "hide" -> {
                id.periyadi.pydroid.hide.Vault.pendingAdd.value = listOf(path)
                selected = selected - path
                id.periyadi.pydroid.Nav.request.value = id.periyadi.pydroid.Tool.PYHIDE
            }
            "details" -> detailsOf = path
            "delete" -> single = path
        }
    }

    @Composable
    fun Item(e: FEntry, siblings: List<FEntry>, group: List<FEntry>?) {
        Box {
            FileRow(
                e, e.path in selected,
                onToggle = { on -> selected = if (on) selected + e.path else selected - e.path },
                onOpen = { openFile(e.path, siblings) },
                onLong = { menuFor = e.path },
            )
            if (menuFor == e.path) Box {
                val isSel = e.path in selected
                FileMenu(
                    java.io.File(e.path),
                    onDismiss = { menuFor = null },
                    only = setOf("copy", "move", "rename", "share", "hide", "details", "delete"),
                    extra = buildList {
                        if (group != null) add(Triple("keep", Icons.Rounded.Verified, tr("Pertahankan ini (pilih salinan lain)", "Keep this (select other copies)")))
                        add(Triple("mark", if (isSel) Icons.Rounded.CheckBoxOutlineBlank else Icons.Rounded.CheckBox,
                            if (isSel) tr("Batal pilih", "Unselect") else tr("Pilih untuk dihapus", "Select for deletion")))
                        add(Triple("folder", Icons.Rounded.FolderOpen, tr("Tampilkan di folder", "Show in folder")))
                    },
                ) { act -> menuFor = null; action(e, act, siblings, group) }
            }
        }
    }

    val st = remember(deleteTick, result) { StatFs(Environment.getDataDirectory().path) }

    if (!granted) {
        Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionCard(tr("Izin dibutuhkan", "Permission required"), Icons.Rounded.Lock) {
                Text(tr("Untuk memindai file besar, duplikat, dan sisa unduhan, PY-Droid perlu izin \"Akses semua file\".", "To scan for large files, duplicates and leftover downloads, PY-Droid needs \"All files access\"."))
                Hint(tr("Pemindaian berjalan sepenuhnya di HP. Tidak ada file yang dikirim ke mana pun, dan tidak ada yang dihapus tanpa konfirmasi Anda.", "Scanning runs entirely on the phone. No files are sent anywhere, and nothing is deleted without your confirmation."))
                Button(onClick = { openAllFilesSetting(ctx) }) { Text(tr("Buka pengaturan izin", "Open permission settings")) }
            }
            SectionCard(tr("Cache aplikasi lain", "Other apps' cache"), Icons.Rounded.CleaningServices) {
                Hint(tr("Sejak Android 11, aplikasi pihak ketiga tidak bisa menghapus cache aplikasi lain. Gunakan menu pembersih bawaan Samsung:", "Since Android 11, third-party apps cannot clear other apps' cache. Use Samsung's built-in cleaner:"))
                FilledTonalButton(onClick = { openStorageCleanup(ctx) }) { Text(tr("Buka pembersih penyimpanan sistem", "Open system storage cleaner")) }
            }
        }
        return
    }

    val r = result
    val curTab = tab
    val list: List<Any> = when (curTab) {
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
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                val free = st.availableBytes.bytes()
                val usedF = 1f - st.availableBytes.toFloat() / st.totalBytes
                DetailHero(
                    value = free.substringBefore(' '), unit = free.substringAfter(' '),
                    title = tr("bebas", "free"),
                    line = tr("dari ${st.totalBytes.bytes()} · ${(usedF * 100).toInt()}% terpakai", "of ${st.totalBytes.bytes()} · ${(usedF * 100).toInt()}% used"),
                    progress = usedF,
                    color = if (usedF > 0.9f) Danger else if (usedF > 0.8f) Warn else id.periyadi.pydroid.ui.theme.Good,
                )
            }
            if (r != null) item {
                StatGrid(
                    listOf(
                        Stat(tr("Duplikat", "Duplicates"), r.duplicateWaste.bytes(), tr("${r.duplicates.size} grup bisa dihemat", "${r.duplicates.size} groups to reclaim"), if (r.duplicateWaste > 500_000_000) Warn else null),
                        Stat(tr("File besar", "Large files"), "${r.large.size}", r.large.sumOf { it.size }.bytes()),
                        Stat(tr("Unduhan lama", "Old downloads"), "${r.oldDownloads.size}", r.oldDownloads.sumOf { it.size }.bytes()),
                        Stat(tr("APK sisa", "Leftover APKs"), "${r.apks.size}", r.apks.sumOf { it.size }.bytes()),
                    ),
                )
            }
            item {
                SectionCard(tr("Penyimpanan", "Storage"), Icons.Rounded.FolderOpen) {
                    val used = st.totalBytes - st.availableBytes
                    Row { Text(tr("Terpakai", "Used"), Modifier.weight(1f)); Text("${used.bytes()} / ${st.totalBytes.bytes()}", fontWeight = FontWeight.SemiBold) }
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
                        Hint(tr("Sisa (${(used - r.totalBytes).coerceAtLeast(0).bytes()}) = sistem, aplikasi, dan data aplikasi yang tidak bisa dibaca dari luar.", "Remainder (${(used - r.totalBytes).coerceAtLeast(0).bytes()}) = system, apps and app data that cannot be read from outside."))
                    }
                    if (scanning) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        Hint(progress.ifEmpty { tr("Memulai…", "Starting…") })
                        OutlinedButton(onClick = { Cleaner.cancel() }) { Text(tr("Batalkan", "Cancel")) }
                    } else {
                        Button(onClick = { selected = emptySet(); Cleaner.scan() }) {
                            Text(if (r == null) tr("Pindai penyimpanan", "Scan storage") else tr("Pindai ulang", "Scan again"))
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
                        }) { Text(tr("Bersihkan", "Clear")) }
                        OutlinedButton(onClick = { openStorageCleanup(ctx) }) { Text(tr("Cache app lain…", "Other apps' cache…")) }
                    }
                    Hint(tr("Cache aplikasi lain hanya bisa dibersihkan lewat menu sistem (Android 11+).", "Other apps' cache can only be cleared from the system menu (Android 11+)."))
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
                        selectedTabIndex = curTab.ordinal,
                        edgePadding = 0.dp,
                        containerColor = MaterialTheme.colorScheme.background,
                    ) {
                        CTab.entries.forEach { t ->
                            Tab(selected = curTab == t, onClick = { tab = t }, text = { Text("${t.label} (${counts[t]})") })
                        }
                    }
                }
                item {
                    Hint(tr("Ketuk file untuk membuka (foto & video langsung di PY-Droid). Tekan lama untuk menu aksi: Buka dengan, Pertahankan ini, Tampilkan di folder, Salin, Pindahkan, dll. Centang kotak untuk memilih yang akan dihapus.",
                        "Tap a file to open it (photos & videos open in PY-Droid). Long-press for actions: Open with, Keep this, Show in folder, Copy, Move, etc. Tick the box to select it for deletion."))
                }
                item {
                    Hint(
                        when (curTab) {
                            CTab.LARGE -> tr("File ≥ 100 MB, terbesar di atas.", "Files ≥ 100 MB, largest first.")
                            CTab.DUP -> tr("Isi file identik (dicek dengan hash). File terbaru di tiap grup tidak dipilih otomatis.", "Identical content (verified by hash). The newest file in each group is never auto-selected.")
                            CTab.OLD -> tr("File di folder Download yang tidak diubah > ${Cleaner.OLD_DAYS} hari.", "Files in Download not modified for > ${Cleaner.OLD_DAYS} days.")
                            CTab.APK -> tr("File installer APK yang tertinggal. Aman dihapus jika aplikasinya sudah terpasang.", "Leftover APK installers. Safe to delete if the app is already installed.")
                            CTab.EMPTY -> tr("Folder tanpa isi.", "Folders with no content.")
                        }
                    )
                }
                if (curTab == CTab.DUP && r.duplicates.isNotEmpty()) item {
                    TextButton(onClick = {
                        selected = selected + r.duplicates.flatMap { g -> g.drop(1).map { it.path } }
                    }) { Text(tr("Pilih semua salinan (sisakan 1 per grup)", "Select all copies (keep 1 per group)")) }
                }
                if (list.isEmpty()) item { Hint(tr("Tidak ada item.", "No items.")) }
                when (curTab) {
                    CTab.DUP -> r.duplicates.forEachIndexed { gi, g ->
                        item(key = "g$gi-${g.first().path}") {
                            Text(
                                tr("Grup ${gi + 1} · ${g.size} file × ${g.first().size.bytes()}", "Group ${gi + 1} · ${g.size} files × ${g.first().size.bytes()}"),
                                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(top = 6.dp),
                            )
                        }
                        itemsIndexed(g, key = { i, _ -> "d$gi-$i" }) { _, e -> Item(e, g, g) }
                    }
                    CTab.EMPTY -> itemsIndexed(r.emptyDirs, key = { i, _ -> "e$i" }) { _, p ->
                        val on = p in selected
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(on, { selected = if (it) selected + p else selected - p })
                            Text(
                                p.removePrefix(Cleaner.rootPath), style = MaterialTheme.typography.bodySmall, maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).clickable { FileOpener.open(ctx, p) }.padding(vertical = 10.dp),
                            )
                        }
                    }
                    else -> {
                        val files: List<FEntry> = when (curTab) {
                            CTab.LARGE -> r.large
                            CTab.OLD -> r.oldDownloads
                            CTab.APK -> r.apks
                            else -> emptyList()
                        }
                        itemsIndexed(files, key = { i, _ -> "${curTab.name}$i" }) { _, e -> Item(e, files, null) }
                    }
                }
            }
        }

        if (selected.isNotEmpty()) {
            Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, tonalElevation = 3.dp) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(tr("${selected.size} dipilih", "${selected.size} selected"), fontWeight = FontWeight.SemiBold)
                        if (selBytes > 0) Text(selBytes.bytes(), style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton(onClick = { selected = emptySet() }) { Text(tr("Batal", "Cancel")) }
                    Button(onClick = { confirm = true }, colors = ButtonDefaults.buttonColors(containerColor = Danger)) {
                        Icon(Icons.Rounded.Delete, null); Spacer(Modifier.width(6.dp)); Text(tr("Hapus", "Delete"))
                    }
                }
            }
        }
    }

    viewer?.let { (items, start) -> MediaViewer(items, start) { viewer = null } }

    single?.let { path ->
        val f = java.io.File(path)
        AlertDialog(
            onDismissRequest = { single = null },
            title = { Text(tr("Hapus file ini?", "Delete this file?")) },
            text = { Text(tr("${f.name}\n${f.length().bytes()} akan dibebaskan. Tidak masuk ke Sampah dan tidak bisa dikembalikan.",
                "${f.name}\n${f.length().bytes()} will be freed. It does not go to the Recycle bin and cannot be restored.")) },
            confirmButton = {
                TextButton(onClick = {
                    single = null
                    scope.launch {
                        val (n, freed) = withContext(Dispatchers.IO) { Cleaner.delete(ctx, setOf(path)) }
                        selected = selected - path
                        deleteTick++
                        toast(if (n > 0) tr("Dihapus · ${freed.bytes()} dibebaskan", "Deleted · ${freed.bytes()} freed") else tr("Gagal menghapus", "Delete failed"))
                    }
                }) { Text(tr("Hapus permanen", "Delete permanently"), color = Danger) }
            },
            dismissButton = { TextButton(onClick = { single = null }) { Text(tr("Batal", "Cancel")) } },
        )
    }

    renameOf?.let { path ->
        val f = java.io.File(path)
        NameDialog(tr("Ganti nama", "Rename"), f.name, onDismiss = { renameOf = null }) { name ->
            renameOf = null
            if (runCatching { FileOps.rename(ctx, f, name) }.getOrDefault(false)) {
                val np = java.io.File(f.parentFile, name).absolutePath
                Cleaner.renamed(path, np)
                if (path in selected) selected = selected - path + np
            } else toast(tr("Nama tidak valid atau sudah dipakai", "Invalid name or already exists"))
        }
    }

    detailsOf?.let { path -> DetailsDialog(java.io.File(path)) { detailsOf = null } }

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(tr("Hapus ${selected.size} item?", "Delete ${selected.size} items?")) },
            text = {
                val whole = r?.duplicates.orEmpty().count { g -> g.all { it.path in selected } }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(tr("${if (selBytes > 0) selBytes.bytes() + " akan dibebaskan. " else ""}File yang dihapus tidak masuk ke Sampah dan tidak bisa dikembalikan.", "${if (selBytes > 0) selBytes.bytes() + " will be freed. " else ""}Deleted files do not go to the Recycle bin and cannot be restored."))
                    if (whole > 0) Text(
                        tr("Perhatian: di $whole grup duplikat SEMUA salinan dipilih — tidak ada yang tersisa. Batalkan lalu pakai \"Pertahankan ini\" bila ingin menyisakan satu.",
                            "Warning: in $whole duplicate group(s) ALL copies are selected — none will remain. Cancel and use \"Keep this\" to keep one."),
                        color = Danger, fontWeight = FontWeight.SemiBold,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    confirm = false
                    val toDelete = selected
                    scope.launch {
                        val (n, freed) = withContext(Dispatchers.IO) { Cleaner.delete(ctx, toDelete) }
                        selected = emptySet()
                        deleteTick++
                        Toast.makeText(ctx, tr("$n item dihapus · ${freed.bytes()} dibebaskan", "$n items deleted · ${freed.bytes()} freed"), Toast.LENGTH_LONG).show()
                    }
                }) { Text(tr("Hapus permanen", "Delete permanently"), color = Danger) }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text(tr("Batal", "Cancel")) } },
        )
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun FileRow(e: FEntry, checked: Boolean, onToggle: (Boolean) -> Unit, onOpen: () -> Unit, onLong: () -> Unit) {
    val cat = remember(e.path) { FileCategory.of(e.name) }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (checked) MaterialTheme.colorScheme.primary.copy(alpha = 0.10f) else Color.Transparent),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked, onToggle)
        Row(
            Modifier
                .weight(1f)
                .combinedClickable(onClick = onOpen, onLongClick = onLong)
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FileThumb(e.path, cat)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(e.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "${e.folder} · ${ago(e.modified)}",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                e.size.bytes(), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 8.dp, end = 4.dp),
            )
        }
    }
}

@Composable
internal fun FileThumb(
    path: String,
    cat: FileCategory,
    size: androidx.compose.ui.unit.Dp = 42.dp,
    modifier: Modifier = Modifier.size(size),
    radius: androidx.compose.ui.unit.Dp = 8.dp,
) {
    val px = with(androidx.compose.ui.platform.LocalDensity.current) { size.roundToPx() }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val isApk = path.substringAfterLast('.', "").equals("apk", ignoreCase = true)
    val bmp by produceState<ImageBitmap?>(null, path, px > 160) {
        if (cat == FileCategory.IMAGES || cat == FileCategory.VIDEO) {
            value = withContext(Dispatchers.IO) { FileOpener.thumbnail(path, cat, px)?.asImageBitmap() }
        } else if (isApk) {
            value = withContext(Dispatchers.IO) { apkIcon(ctx, path, px) }
        }
    }
    Box(
        modifier
            .clip(RoundedCornerShape(radius))
            .background(if (bmp != null && isApk) Color.Transparent else fileType(path).color.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
    ) {
        val b = bmp
        if (b != null) {
            Image(b, null, if (isApk) Modifier.fillMaxSize(0.82f) else Modifier.fillMaxSize(), contentScale = if (isApk) ContentScale.Fit else ContentScale.Crop)
            if (cat == FileCategory.VIDEO) Icon(Icons.Rounded.PlayCircle, null, tint = Color.White, modifier = Modifier.size((size * 0.4f).coerceIn(16.dp, 48.dp)))
        } else {
            FileTypeGlyph(path.substringAfterLast('/'), size, Modifier.fillMaxSize(), radius, background = false)
        }
    }
}

internal fun catIcon(c: FileCategory) = when (c) {
    FileCategory.IMAGES -> Icons.Rounded.Image
    FileCategory.VIDEO -> Icons.Rounded.Movie
    FileCategory.AUDIO -> Icons.Rounded.MusicNote
    FileCategory.DOCS -> Icons.Rounded.Description
    FileCategory.APK -> Icons.Rounded.Android
    FileCategory.ARCHIVES -> Icons.Rounded.FolderZip
    FileCategory.OTHER -> Icons.AutoMirrored.Rounded.InsertDriveFile
}

/** Ikon aplikasi dari dalam file APK (tanpa memasangnya). */
internal fun apkIcon(ctx: android.content.Context, path: String, px: Int): ImageBitmap? = runCatching {
    val pm = ctx.packageManager
    val info = pm.getPackageArchiveInfo(path, 0) ?: return null
    val ai = info.applicationInfo ?: return null
    ai.sourceDir = path; ai.publicSourceDir = path
    val d = ai.loadIcon(pm)
    val s = px.coerceIn(48, 256)
    val bmp = android.graphics.Bitmap.createBitmap(s, s, android.graphics.Bitmap.Config.ARGB_8888)
    val c = android.graphics.Canvas(bmp)
    d.setBounds(0, 0, s, s); d.draw(c)
    bmp.asImageBitmap()
}.getOrNull()
