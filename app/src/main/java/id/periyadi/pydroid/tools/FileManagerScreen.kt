package id.periyadi.pydroid.tools

import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.periyadi.pydroid.data.AppSettings
import id.periyadi.pydroid.data.FmSort
import id.periyadi.pydroid.ui.components.Hint
import id.periyadi.pydroid.ui.components.InfoRow
import id.periyadi.pydroid.ui.components.SectionCard
import id.periyadi.pydroid.ui.theme.Danger
import id.periyadi.pydroid.util.ago
import id.periyadi.pydroid.util.bytes
import id.periyadi.pydroid.util.dateTime
import id.periyadi.pydroid.util.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private val ROOT: String = Environment.getExternalStorageDirectory().absolutePath

private enum class FmDialog { NONE, DELETE, RENAME, MKDIR, DETAILS, SETTINGS }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun FileManagerScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val p by AppSettings.prefs.collectAsStateWithLifecycle()
    val clip by FileOps.clip.collectAsStateWithLifecycle()
    val progress by FileOps.progress.collectAsStateWithLifecycle()

    var granted by remember { mutableStateOf(Environment.isExternalStorageManager()) }
    var dirPath by rememberSaveable { mutableStateOf(ROOT) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var refresh by remember { mutableIntStateOf(0) }
    var dialog by remember { mutableStateOf(FmDialog.NONE) }
    val listState = rememberLazyListState()

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        granted = Environment.isExternalStorageManager()
        refresh++
    }

    if (!granted) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            SectionCard(tr("Izin dibutuhkan", "Permission required"), Icons.Rounded.Lock) {
                Text(tr("File Manager perlu izin \"Akses semua file\" untuk menjelajah dan mengelola penyimpanan.",
                    "The File Manager needs \"All files access\" to browse and manage storage."))
                Button(onClick = {
                    try {
                        ctx.startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${ctx.packageName}")))
                    } catch (_: Throwable) {
                        ctx.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                    }
                }) { Text(tr("Buka pengaturan izin", "Open permission settings")) }
            }
        }
        return
    }

    val dir = File(dirPath)
    val atRoot = dirPath == ROOT
    val selecting = selected.isNotEmpty()

    BackHandler(enabled = selecting || !atRoot) {
        if (selecting) selected = emptySet()
        else dirPath = dir.parentFile?.absolutePath?.takeIf { it.startsWith(ROOT) } ?: ROOT
    }

    val files by produceState<List<File>?>(null, dirPath, refresh, p.fmShowHidden, p.fmSort, p.fmAscending, p.fmFoldersFirst) {
        value = withContext(Dispatchers.IO) { FileOps.list(dir, p) }
    }

    fun go(path: String) {
        dirPath = path; selected = emptySet()
        scope.launch { listState.scrollToItem(0) }
    }

    fun toast(msg: String) = Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()

    Column(Modifier.fillMaxSize()) {
        // Pintasan
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(
                ROOT to tr("Internal", "Internal"),
                "$ROOT/${Environment.DIRECTORY_DOWNLOADS}" to "Download",
                "$ROOT/${Environment.DIRECTORY_DCIM}" to "DCIM",
                "$ROOT/${Environment.DIRECTORY_DOCUMENTS}" to "Documents",
                "$ROOT/${Environment.DIRECTORY_PICTURES}" to "Pictures",
                "$ROOT/${Environment.DIRECTORY_MOVIES}" to "Movies",
                "$ROOT/${Environment.DIRECTORY_MUSIC}" to "Music",
            ).filter { File(it.first).exists() }.forEach { (path, label) ->
                FilterChip(dirPath == path, { go(path) }, label = { Text(label) })
            }
        }

        // Jejak folder + alat
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                val parts = dirPath.removePrefix(ROOT).split('/').filter { it.isNotEmpty() }
                TextButton(onClick = { go(ROOT) }) { Text(tr("Internal", "Internal")) }
                var acc = ROOT
                parts.forEach { part ->
                    acc = "$acc/$part"
                    val target = acc
                    Icon(Icons.Rounded.ChevronRight, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(onClick = { go(target) }) { Text(part, maxLines = 1) }
                }
            }
            IconButton(onClick = { dialog = FmDialog.MKDIR }) { Icon(Icons.Rounded.CreateNewFolder, tr("Folder baru", "New folder")) }
            IconButton(onClick = { dialog = FmDialog.SETTINGS }) { Icon(Icons.Rounded.Tune, tr("Pengaturan File Manager", "File Manager settings")) }
        }

        progress?.let { pr ->
            Column(Modifier.padding(horizontal = 16.dp)) {
                LinearProgressIndicator(progress = { if (pr.total > 0) pr.done.toFloat() / pr.total else 0f }, modifier = Modifier.fillMaxWidth())
                Hint("${pr.label} ${pr.done}/${pr.total} · ${pr.current}")
            }
        }

        val list = files
        LazyColumn(
            Modifier.weight(1f),
            state = listState,
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 12.dp),
        ) {
            if (list == null) item { LinearProgressIndicator(Modifier.fillMaxWidth().padding(16.dp)) }
            else if (list.isEmpty()) item {
                Hint(tr("Folder kosong", "Empty folder") + if (!p.fmShowHidden) tr(" (file tersembunyi tidak ditampilkan)", " (hidden files are not shown)") else "")
            }
            else {
                item { Hint(tr("${list.size} item · tekan lama untuk memilih", "${list.size} items · long-press to select")) }
                itemsIndexed(list, key = { i, f -> "$i|${f.name}" }) { _, f ->
                    val isSel = f.absolutePath in selected
                    FmRow(
                        f = f, selected = isSel, selecting = selecting, thumbs = p.fmThumbs,
                        onClick = {
                            when {
                                selecting -> selected = if (isSel) selected - f.absolutePath else selected + f.absolutePath
                                f.isDirectory -> go(f.absolutePath)
                                else -> FileOpener.open(ctx, f.absolutePath)
                            }
                        },
                        onLongClick = { selected = if (isSel) selected - f.absolutePath else selected + f.absolutePath },
                    )
                }
            }
        }

        // Bilah aksi
        when {
            selecting -> Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, tonalElevation = 3.dp) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { selected = emptySet() }) { Icon(Icons.Rounded.Close, tr("Batal", "Cancel")) }
                        Text(tr("${selected.size} dipilih", "${selected.size} selected"), fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        IconButton(onClick = {
                            selected = list.orEmpty().map { it.absolutePath }.toSet()
                        }) { Icon(Icons.Rounded.Checklist, tr("Pilih semua", "Select all")) }
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        ActionBtn(Icons.Rounded.ContentCopy, tr("Salin", "Copy")) {
                            FileOps.clip.value = FileClip(ClipMode.COPY, selected.toList()); selected = emptySet()
                        }
                        ActionBtn(Icons.Rounded.DriveFileMove, tr("Pindah", "Move")) {
                            FileOps.clip.value = FileClip(ClipMode.MOVE, selected.toList()); selected = emptySet()
                        }
                        if (selected.size == 1) ActionBtn(Icons.Rounded.DriveFileRenameOutline, tr("Ganti nama", "Rename")) { dialog = FmDialog.RENAME }
                        if (selected.all { File(it).isFile }) ActionBtn(Icons.Rounded.Share, tr("Bagikan", "Share")) {
                            runCatching { FileOps.share(ctx, selected.toList()) }
                        }
                        if (selected.size == 1) ActionBtn(Icons.Rounded.Info, tr("Detail", "Details")) { dialog = FmDialog.DETAILS }
                        ActionBtn(Icons.Rounded.Delete, tr("Hapus", "Delete"), danger = true) { dialog = FmDialog.DELETE }
                    }
                }
            }
            clip != null && progress == null -> Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, tonalElevation = 3.dp) {
                val c = clip!!
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (c.mode == ClipMode.COPY) tr("${c.paths.size} item siap disalin", "${c.paths.size} items to copy")
                        else tr("${c.paths.size} item siap dipindah", "${c.paths.size} items to move"),
                        modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
                    )
                    TextButton(onClick = { FileOps.clip.value = null }) { Text(tr("Batal", "Cancel")) }
                    Button(onClick = {
                        scope.launch {
                            val (ok, fail) = withContext(Dispatchers.IO) { FileOps.paste(ctx, dir) }
                            refresh++
                            toast(
                                if (fail == 0) tr("$ok item ditempel", "$ok items pasted")
                                else tr("$ok berhasil, $fail gagal", "$ok done, $fail failed"),
                            )
                        }
                    }) {
                        Icon(Icons.Rounded.ContentPaste, null); Spacer(Modifier.width(6.dp)); Text(tr("Tempel di sini", "Paste here"))
                    }
                }
            }
        }
    }

    // ---------- Dialog ----------
    when (dialog) {
        FmDialog.DELETE -> AlertDialog(
            onDismissRequest = { dialog = FmDialog.NONE },
            title = { Text(tr("Hapus ${selected.size} item?", "Delete ${selected.size} items?")) },
            text = { Text(tr("Folder ikut terhapus beserta isinya. Tidak bisa dikembalikan.", "Folders are deleted with their contents. This cannot be undone.")) },
            confirmButton = {
                TextButton(onClick = {
                    val paths = selected
                    dialog = FmDialog.NONE
                    scope.launch {
                        val (ok, fail) = withContext(Dispatchers.IO) { FileOps.delete(ctx, paths) }
                        selected = emptySet(); refresh++
                        toast(if (fail == 0) tr("$ok item dihapus", "$ok items deleted") else tr("$ok dihapus, $fail gagal", "$ok deleted, $fail failed"))
                    }
                }) { Text(tr("Hapus", "Delete"), color = Danger) }
            },
            dismissButton = { TextButton(onClick = { dialog = FmDialog.NONE }) { Text(tr("Batal", "Cancel")) } },
        )
        FmDialog.RENAME -> {
            val f = File(selected.first())
            NameDialog(tr("Ganti nama", "Rename"), f.name, onDismiss = { dialog = FmDialog.NONE }) { name ->
                if (FileOps.rename(ctx, f, name)) {
                    selected = emptySet(); refresh++
                } else toast(tr("Nama tidak valid atau sudah dipakai", "Invalid name or already exists"))
                dialog = FmDialog.NONE
            }
        }
        FmDialog.MKDIR -> NameDialog(tr("Folder baru", "New folder"), "", onDismiss = { dialog = FmDialog.NONE }) { name ->
            if (FileOps.mkdir(dir, name)) refresh++ else toast(tr("Nama tidak valid atau sudah dipakai", "Invalid name or already exists"))
            dialog = FmDialog.NONE
        }
        FmDialog.DETAILS -> DetailsDialog(File(selected.first())) { dialog = FmDialog.NONE }
        FmDialog.SETTINGS -> ModalBottomSheet(onDismissRequest = { dialog = FmDialog.NONE }) { FmSettings() }
        FmDialog.NONE -> {}
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FmRow(f: File, selected: Boolean, selecting: Boolean, thumbs: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val cat = remember(f.path) { FileCategory.of(f.name) }
    val isDir = remember(f.path) { f.isDirectory }
    val info by produceState("", f.path) {
        value = withContext(Dispatchers.IO) {
            if (isDir) tr("${f.list()?.size ?: 0} item", "${f.list()?.size ?: 0} items") + " · " + ago(f.lastModified())
            else f.length().bytes() + " · " + ago(f.lastModified())
        }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else androidx.compose.ui.graphics.Color.Transparent)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(vertical = 6.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selecting) Checkbox(selected, { onClick() })
        if (isDir) {
            Box(
                Modifier.size(42.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.Folder, null, tint = MaterialTheme.colorScheme.primary) }
        } else if (thumbs) {
            FileThumb(f.absolutePath, cat)
        } else {
            Box(Modifier.size(42.dp), contentAlignment = Alignment.Center) { Icon(catIcon(cat), null, tint = catColors.getValue(cat)) }
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                f.name, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = if (f.name.startsWith(".")) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            )
            Text(info, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

@Composable
private fun ActionBtn(icon: ImageVector, label: String, danger: Boolean = false, onClick: () -> Unit) {
    TextButton(onClick = onClick, colors = if (danger) ButtonDefaults.textButtonColors(contentColor = Danger) else ButtonDefaults.textButtonColors()) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null)
            Text(label, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun NameDialog(title: String, initial: String, onDismiss: () -> Unit, onOk: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { OutlinedTextField(name, { name = it }, singleLine = true, label = { Text(tr("Nama", "Name")) }) },
        confirmButton = { TextButton(onClick = { onOk(name) }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Batal", "Cancel")) } },
    )
}

@Composable
private fun DetailsDialog(f: File, onDismiss: () -> Unit) {
    val stats by produceState<FileOps.Stats?>(null, f.path) { value = withContext(Dispatchers.IO) { FileOps.stats(f) } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(f.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                InfoRow(tr("Lokasi", "Location"), f.parent?.removePrefix(ROOT)?.ifEmpty { "/" } ?: "/")
                InfoRow(tr("Jenis", "Type"), if (f.isDirectory) tr("Folder", "Folder") else FileOpener.mimeOf(f.name))
                InfoRow(tr("Ukuran", "Size"), stats?.bytes?.bytes() ?: tr("menghitung…", "calculating…"))
                if (f.isDirectory) stats?.let { InfoRow(tr("Isi", "Contents"), tr("${it.files} file, ${it.folders} folder", "${it.files} files, ${it.folders} folders")) }
                InfoRow(tr("Diubah", "Modified"), dateTime(f.lastModified()))
                InfoRow(tr("Tersembunyi", "Hidden"), if (f.name.startsWith(".")) tr("Ya", "Yes") else tr("Tidak", "No"))
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(tr("Tutup", "Close")) } },
    )
}

@Composable
private fun FmSettings() {
    val ctx = LocalContext.current
    val p by AppSettings.prefs.collectAsStateWithLifecycle()
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 16.dp).navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(tr("Pengaturan File Manager", "File Manager settings"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        SwitchRow(tr("Tampilkan file tersembunyi", "Show hidden files"), tr("File & folder yang namanya diawali titik (.)", "Files & folders whose names start with a dot (.)"), p.fmShowHidden) { v ->
            AppSettings.update(ctx) { it.copy(fmShowHidden = v) }
        }
        SwitchRow(tr("Folder di atas", "Folders first"), null, p.fmFoldersFirst) { v -> AppSettings.update(ctx) { it.copy(fmFoldersFirst = v) } }
        SwitchRow(tr("Pratinjau foto & video", "Photo & video previews"), tr("Matikan untuk menghemat baterai di folder besar", "Turn off to save battery in big folders"), p.fmThumbs) { v ->
            AppSettings.update(ctx) { it.copy(fmThumbs = v) }
        }
        HorizontalDivider()
        Text(tr("Urutkan menurut", "Sort by"), style = MaterialTheme.typography.labelLarge)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                FmSort.NAME to tr("Nama", "Name"), FmSort.DATE to tr("Tanggal", "Date"),
                FmSort.SIZE to tr("Ukuran", "Size"), FmSort.TYPE to tr("Jenis", "Type"),
            ).forEach { (s, label) -> FilterChip(p.fmSort == s, { AppSettings.update(ctx) { it.copy(fmSort = s) } }, label = { Text(label) }) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(p.fmAscending, { AppSettings.update(ctx) { it.copy(fmAscending = true) } }, label = { Text(tr("Naik (A→Z)", "Ascending (A→Z)")) })
            FilterChip(!p.fmAscending, { AppSettings.update(ctx) { it.copy(fmAscending = false) } }, label = { Text(tr("Turun (Z→A)", "Descending (Z→A)")) })
        }
    }
}

@Composable
private fun SwitchRow(title: String, sub: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title)
            if (sub != null) Hint(sub)
        }
        Switch(checked, onChange)
    }
}
