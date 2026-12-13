package id.periyadi.pydroid.tools

import android.content.pm.PackageManager
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.AddLink
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Cloud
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
import androidx.compose.material3.OutlinedButton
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

private const val ASK_ANDROID = "__ask_android__"

private enum class FmDialog { NONE, DELETE, RENAME, MKDIR, DETAILS, SETTINGS, CLOUD, ARCHIVE, PASSWORD, ZIP }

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

    // --- Cloud ---
    var cloudTree by rememberSaveable { mutableStateOf<String?>(null) }
    var cloudStack by remember { mutableStateOf(listOf<Pair<String, String>>()) } // (docId, nama)
    var cloudSel by remember { mutableStateOf(setOf<String>()) } // docId
    var rootsTick by remember { mutableIntStateOf(0) }
    val roots by produceState(emptyList<CloudRoot>(), rootsTick) {
        value = withContext(Dispatchers.IO) { runCatching { CloudOps.roots(ctx) }.getOrDefault(emptyList()) }
    }
    var pendingUpload by remember { mutableStateOf<String?>(null) }
    var arcFile by remember { mutableStateOf<File?>(null) }
    var arcHere by remember { mutableStateOf(false) }
    var arcWrongPw by remember { mutableStateOf(false) }

    fun toast(msg: String) = Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()

    fun openCloud(tree: Uri) {
        cloudTree = tree.toString()
        cloudStack = listOf(CloudOps.rootDocId(tree) to (roots.firstOrNull { it.tree == tree }?.label ?: "Cloud"))
        cloudSel = emptySet(); selected = emptySet()
    }

    val treePicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val uri = res.data?.data
        if (uri != null) {
            val ok = runCatching { CloudOps.connect(ctx, uri) }.isSuccess
            if (!ok) toast(tr("Aplikasi itu tidak memberi akses tetap. Coba \"Pemilih file sistem\".", "That app didn't grant lasting access. Try the \"System file picker\"."))
            rootsTick++
            openCloud(uri)
        }
    }
    var pickerApps by remember { mutableStateOf<List<Pair<String, String>>?>(null) }
    fun treeIntent(pkg: String?): Intent {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION,
        )
        if (pkg != null) i.setPackage(pkg)
        return i
    }
    fun launchTree(pkg: String?) {
        try {
            treePicker.launch(if (pkg == ASK_ANDROID) Intent.createChooser(treeIntent(null), tr("Buka akses folder dengan", "Open folder access with")) else treeIntent(pkg))
        } catch (_: Throwable) {
            toast(tr("Aplikasi itu tidak bisa membuka akses folder", "That app can't open folder access"))
        }
    }
    fun connectCloud() {
        val pm = ctx.packageManager
        val list = ArrayList<Pair<String, String>>()
        // 1) Pemilih file sistem (DocumentsUI) — selalu ditampilkan bila terpasang
        listOf("com.google.android.documentsui", "com.android.documentsui").firstOrNull { pkg ->
            runCatching { pm.getPackageInfo(pkg, 0) }.isSuccess
        }?.let { list += it to tr("Pemilih file sistem", "System file picker") }
        // 2) Aplikasi lain yang mendukung pemilihan folder (File Commander, dll.)
        @Suppress("DEPRECATION")
        pm.queryIntentActivities(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), PackageManager.MATCH_ALL)
            .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
            .filter { (pkg, _) -> list.none { it.first == pkg } && pkg != ctx.packageName }
            .distinctBy { it.first }
            .forEach { list += it }
        // 3) Biarkan Android menampilkan semua pilihan
        list += ASK_ANDROID to tr("Pilihan Android lainnya…", "Other Android options…")
        pickerApps = list
    }
    val getFiles = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) scope.launch {
            val target = File(dirPath)
            val n = withContext(Dispatchers.IO) {
                uris.count { u -> runCatching { CloudOps.copyUriToLocal(ctx, u, target) }.isSuccess }
            }
            refresh++
            toast(tr("$n file disimpan ke folder ini", "$n files saved to this folder"))
        }
    }
    val createDoc = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        val src = pendingUpload
        pendingUpload = null
        if (uri != null && src != null) scope.launch {
            val ok = withContext(Dispatchers.IO) { runCatching { CloudOps.writeLocalTo(ctx, File(src), uri) }.isSuccess }
            toast(if (ok) tr("Terunggah", "Uploaded") else tr("Gagal mengunggah", "Upload failed"))
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        granted = Environment.isExternalStorageManager()
        refresh++
    }

    val inCloud = cloudTree != null
    val tree = cloudTree?.let { Uri.parse(it) }
    val cloudDoc = cloudStack.lastOrNull()?.first

    if (!granted && !inCloud) {
        Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
    val selecting = if (inCloud) cloudSel.isNotEmpty() else selected.isNotEmpty()

    BackHandler(enabled = selecting || inCloud || !atRoot) {
        when {
            inCloud && cloudSel.isNotEmpty() -> cloudSel = emptySet()
            inCloud && cloudStack.size > 1 -> cloudStack = cloudStack.dropLast(1)
            inCloud -> cloudTree = null
            selected.isNotEmpty() -> selected = emptySet()
            else -> dirPath = dir.parentFile?.absolutePath?.takeIf { it.startsWith(ROOT) } ?: ROOT
        }
    }

    val files by produceState<List<File>?>(null, dirPath, refresh, p.fmShowHidden, p.fmSort, p.fmAscending, p.fmFoldersFirst) {
        value = withContext(Dispatchers.IO) { FileOps.list(dir, p) }
    }
    val cloudFiles by produceState<List<CloudNode>?>(null, cloudTree, cloudDoc, refresh, p.fmShowHidden) {
        value = null
        val t = tree
        val d = cloudDoc
        value = if (t != null && d != null) withContext(Dispatchers.IO) {
            runCatching { CloudOps.list(ctx, t, d, p.fmShowHidden) }.getOrDefault(emptyList())
        } else emptyList()
    }

    fun go(path: String) {
        cloudTree = null
        dirPath = path; selected = emptySet()
        scope.launch { listState.scrollToItem(0) }
    }

    // --- Arsip ---
    fun runExtract(f: File, here: Boolean, pw: String?) {
        val parent = f.parentFile ?: return
        scope.launch {
            val dest = if (here) parent else FileOps.uniqueTarget(parent, Archive.baseName(f.name))
            val r = withContext(Dispatchers.IO) { Archive.extract(f, dest, pw) }
            fun cleanup() { if (!here) withContextCleanup(dest) }
            refresh++
            when (r) {
                is Archive.Result.Ok -> {
                    toast(tr("${r.files} file diekstrak", "${r.files} files extracted"))
                    if (!here) go(dest.absolutePath)
                }
                Archive.Result.NeedPassword, Archive.Result.WrongPassword -> {
                    cleanup()
                    arcFile = f; arcHere = here; arcWrongPw = r == Archive.Result.WrongPassword
                    dialog = FmDialog.PASSWORD
                }
                is Archive.Result.Failed -> {
                    cleanup()
                    toast(tr("Gagal mengekstrak: ", "Extraction failed: ") + r.msg)
                }
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        // Pintasan lokal + lokasi cloud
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
            ).filter { File(it.first).exists() }.forEach { (path, label) ->
                FilterChip(!inCloud && dirPath == path, { go(path) }, label = { Text(label) })
            }
            roots.forEach { r ->
                FilterChip(
                    cloudTree == r.tree.toString(), { openCloud(r.tree) },
                    label = { Text(r.label, maxLines = 1) },
                    leadingIcon = { Icon(Icons.Rounded.Cloud, null, Modifier.size(18.dp)) },
                )
            }
            FilterChip(false, { dialog = FmDialog.CLOUD }, label = { Text("Cloud") }, leadingIcon = { Icon(Icons.Rounded.Add, null, Modifier.size(18.dp)) })
        }

        // Jejak folder + alat
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                if (inCloud) {
                    Icon(Icons.Rounded.Cloud, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                    cloudStack.forEachIndexed { i, (_, name) ->
                        if (i > 0) Icon(Icons.Rounded.ChevronRight, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        TextButton(onClick = { cloudStack = cloudStack.take(i + 1); cloudSel = emptySet() }) { Text(name, maxLines = 1) }
                    }
                } else {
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
            }
            IconButton(onClick = { id.periyadi.pydroid.Nav.request.value = id.periyadi.pydroid.Tool.PYHIDE }) {
                Icon(Icons.Rounded.Lock, tr("Buka PY-Hide", "Open PY-Hide"), tint = MaterialTheme.colorScheme.primary)
            }
            IconButton(onClick = { dialog = FmDialog.MKDIR }) { Icon(Icons.Rounded.CreateNewFolder, tr("Folder baru", "New folder")) }
            IconButton(onClick = { dialog = FmDialog.SETTINGS }) { Icon(Icons.Rounded.Tune, tr("Pengaturan File Manager", "File Manager settings")) }
        }

        progress?.let { pr ->
            Column(Modifier.padding(horizontal = 16.dp)) {
                if (pr.total > 0) LinearProgressIndicator(progress = { pr.done.toFloat() / pr.total }, modifier = Modifier.fillMaxWidth())
                else LinearProgressIndicator(Modifier.fillMaxWidth())
                Hint("${pr.label} ${pr.done}${if (pr.total > 0) "/${pr.total}" else ""} · ${pr.current}")
            }
        }

        LazyColumn(
            Modifier.weight(1f),
            state = listState,
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 12.dp),
        ) {
            if (inCloud) {
                val cl = cloudFiles
                if (cl == null) item {
                    Column(Modifier.padding(16.dp)) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        Hint(tr("Memuat dari aplikasi cloud…", "Loading from the cloud app…"))
                    }
                } else if (cl.isEmpty()) item { Hint(tr("Folder kosong", "Empty folder")) }
                else {
                    item { Hint(tr("${cl.size} item · tekan lama untuk memilih", "${cl.size} items · long-press to select")) }
                    itemsIndexed(cl, key = { i, n -> "c$i|${n.docId}" }) { _, n ->
                        val isSel = n.docId in cloudSel
                        CloudRow(n, isSel, cloudSel.isNotEmpty(),
                            onClick = {
                                when {
                                    cloudSel.isNotEmpty() -> cloudSel = if (isSel) cloudSel - n.docId else cloudSel + n.docId
                                    n.isDir -> cloudStack = cloudStack + (n.docId to n.name)
                                    else -> CloudOps.open(ctx, n)
                                }
                            },
                            onLongClick = { cloudSel = if (isSel) cloudSel - n.docId else cloudSel + n.docId },
                        )
                    }
                }
            } else {
                val list = files
                if (list == null) item { LinearProgressIndicator(Modifier.fillMaxWidth().padding(16.dp)) }
                else if (list.isEmpty()) item {
                    Hint(tr("Folder kosong", "Empty folder") + if (!p.fmShowHidden) tr(" (file tersembunyi tidak ditampilkan)", " (hidden files are not shown)") else "")
                }
                else {
                    item { Hint(tr("${list.size} item · tekan lama untuk memilih", "${list.size} items · long-press to select")) }
                    itemsIndexed(list, key = { i, f -> "$i|${f.name}" }) { _, f ->
                        val isSel = f.absolutePath in selected
                        FmRow(
                            f = f, selected = isSel, selecting = selected.isNotEmpty(), thumbs = p.fmThumbs,
                            onClick = {
                                when {
                                    selected.isNotEmpty() -> selected = if (isSel) selected - f.absolutePath else selected + f.absolutePath
                                    f.isDirectory -> go(f.absolutePath)
                                    Archive.isArchive(f.name) -> { arcFile = f; dialog = FmDialog.ARCHIVE }
                                    else -> FileOpener.open(ctx, f.absolutePath)
                                }
                            },
                            onLongClick = { selected = if (isSel) selected - f.absolutePath else selected + f.absolutePath },
                        )
                    }
                }
            }
        }

        val selNodes = cloudFiles.orEmpty().filter { it.docId in cloudSel }

        // Bilah aksi
        when {
            selecting -> Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, tonalElevation = 3.dp) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp)) {
                    val count = if (inCloud) cloudSel.size else selected.size
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { selected = emptySet(); cloudSel = emptySet() }) { Icon(Icons.Rounded.Close, tr("Batal", "Cancel")) }
                        Text(tr("$count dipilih", "$count selected"), fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        IconButton(onClick = {
                            if (inCloud) cloudSel = cloudFiles.orEmpty().map { it.docId }.toSet()
                            else selected = files.orEmpty().map { it.absolutePath }.toSet()
                        }) { Icon(Icons.Rounded.Checklist, tr("Pilih semua", "Select all")) }
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        ActionBtn(Icons.Rounded.ContentCopy, if (inCloud) tr("Salin/unduh", "Copy/download") else tr("Salin", "Copy")) {
                            FileOps.clip.value = if (inCloud) FileClip(ClipMode.COPY, emptyList(), selNodes) else FileClip(ClipMode.COPY, selected.toList())
                            selected = emptySet(); cloudSel = emptySet()
                        }
                        ActionBtn(Icons.Rounded.DriveFileMove, tr("Pindah", "Move")) {
                            FileOps.clip.value = if (inCloud) FileClip(ClipMode.MOVE, emptyList(), selNodes) else FileClip(ClipMode.MOVE, selected.toList())
                            selected = emptySet(); cloudSel = emptySet()
                        }
                        if (count == 1) ActionBtn(Icons.Rounded.DriveFileRenameOutline, tr("Ganti nama", "Rename")) { dialog = FmDialog.RENAME }
                        if (!inCloud && selected.all { File(it).isFile }) {
                            ActionBtn(Icons.Rounded.CloudUpload, tr("Upload", "Upload")) {
                                if (selected.size == 1) {
                                    pendingUpload = selected.first()
                                    createDoc.launch(File(selected.first()).name)
                                } else {
                                    toast(tr("Pilih Drive / OneDrive di daftar berikut", "Pick Drive / OneDrive in the next list"))
                                    runCatching { FileOps.share(ctx, selected.toList()) }
                                }
                            }
                            ActionBtn(Icons.Rounded.Share, tr("Bagikan", "Share")) { runCatching { FileOps.share(ctx, selected.toList()) } }
                        }
                        if (inCloud && selNodes.none { it.isDir }) ActionBtn(Icons.Rounded.Share, tr("Bagikan", "Share")) { runCatching { CloudOps.share(ctx, selNodes) } }
                        if (!inCloud && count == 1 && Archive.isArchive(File(selected.first()).name)) {
                            ActionBtn(Icons.Rounded.Unarchive, tr("Ekstrak", "Extract")) {
                                arcFile = File(selected.first()); selected = emptySet(); dialog = FmDialog.ARCHIVE
                            }
                        }
                        if (!inCloud) ActionBtn(Icons.Rounded.Lock, "PY-Hide") {
                            id.periyadi.pydroid.hide.Vault.pendingAdd.value = selected.toList()
                            selected = emptySet()
                            id.periyadi.pydroid.Nav.request.value = id.periyadi.pydroid.Tool.PYHIDE
                        }
                        if (!inCloud) ActionBtn(Icons.Rounded.FolderZip, tr("Kompres ZIP", "Compress ZIP")) { dialog = FmDialog.ZIP }
                        if (!inCloud && count == 1) ActionBtn(Icons.Rounded.Info, tr("Detail", "Details")) { dialog = FmDialog.DETAILS }
                        ActionBtn(Icons.Rounded.Delete, tr("Hapus", "Delete"), danger = true) { dialog = FmDialog.DELETE }
                    }
                }
            }
            clip != null && progress == null -> Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, tonalElevation = 3.dp) {
                val c = clip!!
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (c.mode == ClipMode.COPY) tr("${c.size} item siap disalin", "${c.size} items to copy")
                        else tr("${c.size} item siap dipindah", "${c.size} items to move"),
                        modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
                    )
                    TextButton(onClick = { FileOps.clip.value = null }) { Text(tr("Batal", "Cancel")) }
                    Button(onClick = {
                        scope.launch {
                            val t = tree
                            val d = cloudDoc
                            val (ok, fail) = withContext(Dispatchers.IO) {
                                if (inCloud && t != null && d != null) FileOps.pasteToCloud(ctx, t, d) else FileOps.paste(ctx, dir)
                            }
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
            title = { Text(tr("Hapus ${if (inCloud) cloudSel.size else selected.size} item?", "Delete ${if (inCloud) cloudSel.size else selected.size} items?")) },
            text = {
                Text(
                    if (inCloud) tr("Item akan dihapus dari cloud (biasanya masuk ke sampah layanan cloud-nya).", "Items will be deleted from the cloud (usually moved to that service's trash).")
                    else tr("Folder ikut terhapus beserta isinya. Tidak bisa dikembalikan.", "Folders are deleted with their contents. This cannot be undone."),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    dialog = FmDialog.NONE
                    if (inCloud) {
                        val uris = cloudFiles.orEmpty().filter { it.docId in cloudSel }.map { it.uri }
                        scope.launch {
                            val (ok, fail) = withContext(Dispatchers.IO) { CloudOps.delete(ctx, uris) }
                            cloudSel = emptySet(); refresh++
                            toast(if (fail == 0) tr("$ok item dihapus", "$ok items deleted") else tr("$ok dihapus, $fail gagal", "$ok deleted, $fail failed"))
                        }
                    } else {
                        val paths = selected
                        scope.launch {
                            val (ok, fail) = withContext(Dispatchers.IO) { FileOps.delete(ctx, paths) }
                            selected = emptySet(); refresh++
                            toast(if (fail == 0) tr("$ok item dihapus", "$ok items deleted") else tr("$ok dihapus, $fail gagal", "$ok deleted, $fail failed"))
                        }
                    }
                }) { Text(tr("Hapus", "Delete"), color = Danger) }
            },
            dismissButton = { TextButton(onClick = { dialog = FmDialog.NONE }) { Text(tr("Batal", "Cancel")) } },
        )
        FmDialog.RENAME -> {
            if (inCloud) {
                val n = cloudFiles.orEmpty().firstOrNull { it.docId in cloudSel }
                if (n == null) dialog = FmDialog.NONE
                else NameDialog(tr("Ganti nama", "Rename"), n.name, onDismiss = { dialog = FmDialog.NONE }) { name ->
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) { CloudOps.rename(ctx, n, name) }
                        if (ok) { cloudSel = emptySet(); refresh++ } else toast(tr("Gagal mengganti nama", "Rename failed"))
                    }
                    dialog = FmDialog.NONE
                }
            } else {
                val f = File(selected.first())
                NameDialog(tr("Ganti nama", "Rename"), f.name, onDismiss = { dialog = FmDialog.NONE }) { name ->
                    if (FileOps.rename(ctx, f, name)) {
                        selected = emptySet(); refresh++
                    } else toast(tr("Nama tidak valid atau sudah dipakai", "Invalid name or already exists"))
                    dialog = FmDialog.NONE
                }
            }
        }
        FmDialog.MKDIR -> NameDialog(tr("Folder baru", "New folder"), "", onDismiss = { dialog = FmDialog.NONE }) { name ->
            val t = tree
            val d = cloudDoc
            if (inCloud && t != null && d != null) {
                scope.launch {
                    val ok = withContext(Dispatchers.IO) { CloudOps.mkdir(ctx, t, d, name) }
                    if (ok) refresh++ else toast(tr("Gagal membuat folder", "Could not create folder"))
                }
            } else if (FileOps.mkdir(dir, name)) refresh++ else toast(tr("Nama tidak valid atau sudah dipakai", "Invalid name or already exists"))
            dialog = FmDialog.NONE
        }
        FmDialog.DETAILS -> DetailsDialog(File(selected.first())) { dialog = FmDialog.NONE }
        FmDialog.SETTINGS -> ModalBottomSheet(onDismissRequest = { dialog = FmDialog.NONE }) { FmSettings() }
        FmDialog.CLOUD -> ModalBottomSheet(onDismissRequest = { dialog = FmDialog.NONE }) {
            CloudSheet(
                roots = roots,
                inLocal = !inCloud,
                onOpen = { openCloud(it); dialog = FmDialog.NONE },
                onRemove = { CloudOps.disconnect(ctx, it); if (cloudTree == it.toString()) cloudTree = null; rootsTick++ },
                onConnect = { dialog = FmDialog.NONE; connectCloud() },
                onGetFiles = { dialog = FmDialog.NONE; runCatching { getFiles.launch(arrayOf("*/*")) } },
            )
        }
        FmDialog.ARCHIVE -> {
            val f = arcFile
            if (f == null) dialog = FmDialog.NONE
            else AlertDialog(
                onDismissRequest = { dialog = FmDialog.NONE },
                title = { Text(f.name, maxLines = 2) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Hint(tr("Arsip · ${f.length().bytes()}", "Archive · ${f.length().bytes()}"))
                        TextButton(onClick = { dialog = FmDialog.NONE; runExtract(f, false, null) }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Rounded.Unarchive, null); Spacer(Modifier.width(8.dp))
                            Text(tr("Ekstrak ke folder “${Archive.baseName(f.name)}”", "Extract to folder “${Archive.baseName(f.name)}”"), modifier = Modifier.weight(1f))
                        }
                        TextButton(onClick = { dialog = FmDialog.NONE; runExtract(f, true, null) }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Rounded.Unarchive, null); Spacer(Modifier.width(8.dp))
                            Text(tr("Ekstrak di folder ini", "Extract here"), modifier = Modifier.weight(1f))
                        }
                        TextButton(onClick = { dialog = FmDialog.NONE; FileOpener.open(ctx, f.absolutePath) }, modifier = Modifier.fillMaxWidth()) {
                            Text(tr("Buka dengan aplikasi lain", "Open with another app"), modifier = Modifier.weight(1f))
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { dialog = FmDialog.NONE }) { Text(tr("Batal", "Cancel")) } },
            )
        }
        FmDialog.PASSWORD -> {
            val f = arcFile
            if (f == null) dialog = FmDialog.NONE
            else PasswordDialog(f.name, arcWrongPw, onDismiss = { dialog = FmDialog.NONE }) { pw ->
                dialog = FmDialog.NONE
                runExtract(f, arcHere, pw)
            }
        }
        FmDialog.ZIP -> {
            val paths = selected.toList()
            val def = if (paths.size == 1) File(paths[0]).let { if (it.isDirectory) it.name else it.nameWithoutExtension } else tr("Arsip", "Archive")
            NameDialog(tr("Kompres ${paths.size} item ke ZIP", "Compress ${paths.size} items to ZIP"), def, onDismiss = { dialog = FmDialog.NONE }) { name ->
                dialog = FmDialog.NONE
                val n = name.trim().ifEmpty { def }.let { if (it.lowercase().endsWith(".zip")) it else "$it.zip" }
                val target = FileOps.uniqueTarget(dir, n)
                scope.launch {
                    val r = withContext(Dispatchers.IO) { runCatching { Archive.compressZip(paths, target) } }
                    selected = emptySet(); refresh++
                    r.onSuccess { toast(tr("${target.name} dibuat ($it item)", "${target.name} created ($it items)")) }
                        .onFailure { toast(tr("Gagal mengompres: ", "Compression failed: ") + (it.message ?: "")) }
                }
            }
        }
        FmDialog.NONE -> {}
    }

    pickerApps?.let { apps ->
        AlertDialog(
            onDismissRequest = { pickerApps = null },
            title = { Text(tr("Buka akses folder dengan…", "Open folder access with…")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    apps.forEach { (pkg, label) ->
                        val sys = pkg.contains("documentsui")
                        val ask = pkg == ASK_ANDROID
                        TextButton(onClick = { pickerApps = null; launchTree(pkg) }, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.fillMaxWidth()) {
                                Text(if (sys) tr("Pemilih file sistem (disarankan)", "System file picker (recommended)") else label, fontWeight = FontWeight.SemiBold)
                                Text(
                                    when {
                                        sys -> tr("Menampilkan Drive, OneDrive, Dropbox, dll. di menu ☰", "Shows Drive, OneDrive, Dropbox, etc. in the ☰ menu")
                                        ask -> tr("Daftar dari Android, mengabaikan aplikasi bawaan", "Android's own list, ignoring the default app")
                                        else -> pkg
                                    },
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { pickerApps = null }) { Text(tr("Batal", "Cancel")) } },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CloudRow(n: CloudNode, selected: Boolean, selecting: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val cat = remember(n.name) { FileCategory.of(n.name) }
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
        Box(
            Modifier.size(42.dp).clip(RoundedCornerShape(8.dp)).background(
                if (n.isDir) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f) else catColors.getValue(cat).copy(alpha = 0.18f),
            ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (n.isDir) Icons.Rounded.Folder else catIcon(cat), null,
                tint = if (n.isDir) MaterialTheme.colorScheme.primary else catColors.getValue(cat),
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(n.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(if (n.isDir) null else n.size.bytes(), if (n.modified > 0) ago(n.modified) else null).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
            )
        }
    }
}

@Composable
private fun CloudSheet(
    roots: List<CloudRoot>,
    inLocal: Boolean,
    onOpen: (Uri) -> Unit,
    onRemove: (Uri) -> Unit,
    onConnect: () -> Unit,
    onGetFiles: () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 16.dp).navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(tr("Cloud & penyimpanan jaringan", "Cloud & network storage"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        if (roots.isNotEmpty()) {
            Text(tr("Terhubung", "Connected"), style = MaterialTheme.typography.labelLarge)
            roots.forEach { r ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Cloud, null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(r.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Hint(r.app)
                    }
                    TextButton(onClick = { onOpen(r.tree) }) { Text(tr("Buka", "Open")) }
                    IconButton(onClick = { onRemove(r.tree) }) { Icon(Icons.Rounded.LinkOff, tr("Putuskan", "Disconnect")) }
                }
            }
            HorizontalDivider()
        }
        Button(onClick = onConnect, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Rounded.AddLink, null); Spacer(Modifier.width(8.dp)); Text(tr("Hubungkan folder cloud", "Connect a cloud folder"))
        }
        Hint(
            tr("Pilih OneDrive, Dropbox, Nextcloud, dll. di panel kiri pemilih, lalu buka folder dan ketuk \"Gunakan folder ini\". Aplikasi cloud-nya harus terpasang & sudah login.",
                "Pick OneDrive, Dropbox, Nextcloud, etc. in the picker's side panel, open a folder and tap \"Use this folder\". The cloud app must be installed and signed in."),
        )
        if (inLocal) {
            OutlinedButton(onClick = onGetFiles, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.CloudDownload, null); Spacer(Modifier.width(8.dp)); Text(tr("Ambil file dari cloud ke folder ini", "Get files from cloud into this folder"))
            }
        }
        Hint(
            tr("Google Drive: buka salah satu folder di dalam My Drive (folder utama My Drive tidak boleh dipilih), lalu \"Gunakan folder ini\". Bisa juga \"Create new folder\" khusus untuk PY-Droid.",
                "Google Drive: open a folder inside My Drive (the My Drive root itself can't be chosen), then \"Use this folder\". You can also \"Create new folder\" just for PY-Droid."),
        )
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
private fun PasswordDialog(name: String, wrong: Boolean, onDismiss: () -> Unit, onOk: (String) -> Unit) {
    var pw by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Arsip bersandi", "Password-protected archive")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(name, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                OutlinedTextField(
                    pw, { pw = it }, singleLine = true,
                    label = { Text(tr("Kata sandi", "Password")) },
                    visualTransformation = PasswordVisualTransformation(),
                    isError = wrong,
                    supportingText = if (wrong) ({ Text(tr("Kata sandi salah, coba lagi", "Wrong password, try again")) }) else null,
                )
            }
        },
        confirmButton = { TextButton(onClick = { onOk(pw) }, enabled = pw.isNotEmpty()) { Text(tr("Ekstrak", "Extract")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Batal", "Cancel")) } },
    )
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

/** Hapus folder tujuan yang baru dibuat bila ekstrak gagal / perlu sandi. */
private fun withContextCleanup(dest: File) {
    runCatching { dest.deleteRecursively() }
}
