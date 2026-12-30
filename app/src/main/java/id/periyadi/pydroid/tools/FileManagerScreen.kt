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
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.SdCard
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.ViewHeadline
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Slider
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import id.periyadi.pydroid.data.FmView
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.foundation.clickable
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
    // Dashboard (beranda) & tampilan kategori (Terbaru, Gambar, Video, …)
    var home by rememberSaveable { mutableStateOf(true) }
    var collName by rememberSaveable { mutableStateOf<String?>(null) }
    val coll = collName?.let { n -> MediaIndex.Coll.entries.firstOrNull { it.name == n } }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var refresh by remember { mutableIntStateOf(0) }
    var dialog by remember { mutableStateOf(FmDialog.NONE) }
    val listState = rememberLazyListState()
    val gridState = rememberLazyGridState()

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
    // Penampil foto & video bawaan: (daftar file, posisi awal)
    var viewer by remember { mutableStateOf<Pair<List<File>, Int>?>(null) }
    // Menu tekan-lama (drop-down) untuk satu file/folder lokal
    var menuFor by remember { mutableStateOf<String?>(null) }
    // Menu drop-down aksi untuk file-file yang sedang dipilih (muncul di item yang ditekan lama)
    var selMenuAt by remember { mutableStateOf<String?>(null) }

    fun toast(msg: String) = Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
    fun failMsg(ok: Int, fail: Int, verbId: String, verbEn: String) =
        tr("$ok $verbId, $fail gagal", "$ok $verbEn, $fail failed") + (FileOps.lastError?.let { " — $it" } ?: "")

    // Izin sekali untuk kartu SD / flashdisk USB (Android menolak menulis lewat jalur biasa di banyak HP)
    var grantVol by remember { mutableStateOf<Volumes.Vol?>(null) }
    var grantAsk by remember { mutableStateOf(false) }
    var grantRetry by remember { mutableStateOf<(() -> Unit)?>(null) }
    val grantLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val v = grantVol
        val uri = r.data?.data
        val retry = grantRetry
        grantRetry = null
        when {
            v == null || uri == null -> Unit
            VolAccess.onGranted(ctx, v, uri) -> { toast(tr("Akses ke ${v.label} diizinkan", "Access to ${v.label} granted")); retry?.invoke() }
            else -> Toast.makeText(ctx, tr("Pilih akar ${v.label} (paling atas), bukan folder di dalamnya", "Select the top of ${v.label}, not a folder inside it"), Toast.LENGTH_LONG).show()
        }
    }
    fun askGrant(v: Volumes.Vol, retry: () -> Unit) { grantVol = v; grantRetry = retry; grantAsk = true }

    fun openCloud(tree: Uri) {
        cloudTree = tree.toString()
        cloudStack = listOf(CloudOps.rootDocId(tree) to (roots.firstOrNull { it.tree == tree }?.label ?: "Cloud"))
        cloudSel = emptySet(); selected = emptySet(); home = false; collName = null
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

    // Memori eksternal (kartu SD / flashdisk USB): diperbarui saat dipasang/dilepas dan saat layar kembali aktif
    var vols by remember { mutableStateOf(Volumes.list(ctx)) }
    DisposableEffect(Unit) {
        val rcv = object : android.content.BroadcastReceiver() {
            override fun onReceive(c: android.content.Context, i: android.content.Intent) { vols = Volumes.list(ctx); refresh++ }
        }
        val f = android.content.IntentFilter().apply {
            addAction(android.content.Intent.ACTION_MEDIA_MOUNTED)
            addAction(android.content.Intent.ACTION_MEDIA_UNMOUNTED)
            addAction(android.content.Intent.ACTION_MEDIA_EJECT)
            addAction(android.content.Intent.ACTION_MEDIA_REMOVED)
            addAction(android.content.Intent.ACTION_MEDIA_BAD_REMOVAL)
            addDataScheme("file")
        }
        androidx.core.content.ContextCompat.registerReceiver(ctx, rcv, f, androidx.core.content.ContextCompat.RECEIVER_EXPORTED)
        onDispose { runCatching { ctx.unregisterReceiver(rcv) } }
    }
    val lifeOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(lifeOwner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) vols = Volumes.list(ctx) }
        lifeOwner.lifecycle.addObserver(obs)
        onDispose { lifeOwner.lifecycle.removeObserver(obs) }
    }
    val curVol = Volumes.of(dirPath, vols)
    val curRoot = curVol?.path ?: ROOT
    // Memori dilepas saat sedang dibuka → kembali ke Internal
    LaunchedEffect(curVol, dirPath) {
        if (!inCloud && (curVol == null || !File(dirPath).exists())) {
            if (curVol?.removable == true || curVol == null) {
                if (dirPath != ROOT) {
                    Toast.makeText(ctx, tr("Memori eksternal dilepas", "External storage removed"), Toast.LENGTH_SHORT).show()
                    dirPath = ROOT
                }
            }
        }
    }

    val dir = File(dirPath)
    val atRoot = dirPath == curRoot
    val selecting = if (inCloud) cloudSel.isNotEmpty() else selected.isNotEmpty()

    val showHome = home && coll == null && !inCloud
    BackHandler(enabled = !showHome && (selecting || inCloud || !atRoot || coll != null || !home)) {
        when {
            inCloud && cloudSel.isNotEmpty() -> cloudSel = emptySet()
            inCloud && cloudStack.size > 1 -> cloudStack = cloudStack.dropLast(1)
            inCloud -> { cloudTree = null; home = true }
            selected.isNotEmpty() -> selected = emptySet()
            coll != null -> { collName = null; home = true }
            atRoot -> home = true
            else -> dirPath = dir.parentFile?.absolutePath?.takeIf { it == curRoot || it.startsWith("$curRoot/") } ?: curRoot
        }
    }

    val files by produceState<List<File>?>(null, dirPath, collName, refresh, p.fmShowHidden, p.fmSort, p.fmAscending, p.fmFoldersFirst) {
        value = null
        value = withContext(Dispatchers.IO) { coll?.let { MediaIndex.list(ctx, it) } ?: FileOps.list(dir, p) }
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
        cloudTree = null; home = false; collName = null
        dirPath = path; selected = emptySet()
        scope.launch { listState.scrollToItem(0); runCatching { gridState.scrollToItem(0) } }
    }

    // Permintaan dari layar lain: buka folder tertentu
    val openAt by FileOps.openAt.collectAsStateWithLifecycle()
    LaunchedEffect(openAt) { openAt?.let { go(it); FileOps.openAt.value = null } }

    // --- Menu tekan-lama ---
    fun handleMenu(f: File, act: String) {
        val path = f.absolutePath
        when (act) {
            "open" -> when {
                f.isDirectory -> go(path)
                Archive.isArchive(f.name) -> { arcFile = f; dialog = FmDialog.ARCHIVE }
                p.fmInternalViewer && isViewable(f) -> {
                    val media = files.orEmpty().filter { isViewable(it) }
                    viewer = media to media.indexOfFirst { it.absolutePath == path }.coerceAtLeast(0)
                }
                else -> FileOpener.open(ctx, path)
            }
            "openwith" -> FileOpener.openExternal(ctx, path)
            "select" -> selected = setOf(path)
            "copy" -> FileOps.clip.value = FileClip(ClipMode.COPY, listOf(path))
            "move" -> FileOps.clip.value = FileClip(ClipMode.MOVE, listOf(path))
            "rename" -> { selected = setOf(path); dialog = FmDialog.RENAME }
            "share" -> runCatching { FileOps.share(ctx, listOf(path)) }
            "extract" -> { arcFile = f; dialog = FmDialog.ARCHIVE }
            "zip" -> { selected = setOf(path); dialog = FmDialog.ZIP }
            "hide" -> {
                id.periyadi.pydroid.hide.Vault.pendingAdd.value = listOf(path)
                id.periyadi.pydroid.Nav.request.value = id.periyadi.pydroid.Tool.PYHIDE
            }
            "upload" -> { pendingUpload = path; createDoc.launch(f.name) }
            "details" -> { selected = setOf(path); dialog = FmDialog.DETAILS }
            "delete" -> { selected = setOf(path); dialog = FmDialog.DELETE }
        }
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

    // Aksi untuk item yang dipilih — dipakai menu tekan-lama & tombol "Aksi"
    fun selActs(): List<FmAct> {
        val count = if (inCloud) cloudSel.size else selected.size
        val selNodes = cloudFiles.orEmpty().filter { it.docId in cloudSel }
        return buildList {
            add(FmAct("copy", Icons.Rounded.ContentCopy, if (inCloud) tr("Salin/unduh", "Copy/download") else tr("Salin", "Copy")) {
                FileOps.clip.value = if (inCloud) FileClip(ClipMode.COPY, emptyList(), selNodes) else FileClip(ClipMode.COPY, selected.toList())
                selected = emptySet(); cloudSel = emptySet()
            })
            add(FmAct("move", Icons.Rounded.DriveFileMove, tr("Pindah", "Move")) {
                FileOps.clip.value = if (inCloud) FileClip(ClipMode.MOVE, emptyList(), selNodes) else FileClip(ClipMode.MOVE, selected.toList())
                selected = emptySet(); cloudSel = emptySet()
            })
            if (!inCloud && selected.all { File(it).isFile }) add(FmAct("share", Icons.Rounded.Share, tr("Bagikan", "Share")) { runCatching { FileOps.share(ctx, selected.toList()) } })
            if (inCloud && selNodes.none { it.isDir }) add(FmAct("share", Icons.Rounded.Share, tr("Bagikan", "Share")) { runCatching { CloudOps.share(ctx, selNodes) } })
            if (count == 1) add(FmAct("rename", Icons.Rounded.DriveFileRenameOutline, tr("Ganti nama", "Rename")) { dialog = FmDialog.RENAME })
            if (!inCloud && count == 1 && Archive.isArchive(File(selected.first()).name)) add(FmAct("extract", Icons.Rounded.Unarchive, tr("Ekstrak", "Extract")) {
                arcFile = File(selected.first()); selected = emptySet(); dialog = FmDialog.ARCHIVE
            })
            if (!inCloud) add(FmAct("zip", Icons.Rounded.FolderZip, tr("Kompres ZIP", "Compress ZIP")) { dialog = FmDialog.ZIP })
            if (!inCloud) add(FmAct("hide", Icons.Rounded.Lock, "PY-Hide") {
                id.periyadi.pydroid.hide.Vault.pendingAdd.value = selected.toList()
                selected = emptySet()
                id.periyadi.pydroid.Nav.request.value = id.periyadi.pydroid.Tool.PYHIDE
            })
            if (!inCloud && selected.all { File(it).isFile }) add(FmAct("upload", Icons.Rounded.CloudUpload, tr("Upload ke cloud", "Upload to cloud")) {
                if (selected.size == 1) {
                    pendingUpload = selected.first()
                    createDoc.launch(File(selected.first()).name)
                } else {
                    toast(tr("Pilih Drive / OneDrive di daftar berikut", "Pick Drive / OneDrive in the next list"))
                    runCatching { FileOps.share(ctx, selected.toList()) }
                }
            })
            if (!inCloud && count == 1) add(FmAct("details", Icons.Rounded.Info, tr("Detail", "Details")) { dialog = FmDialog.DETAILS })
            add(FmAct("delete", Icons.Rounded.Delete, tr("Hapus", "Delete"), danger = true) { dialog = FmDialog.DELETE })
        }
    }

    // --- Tekan lama + seret: pilih rentang file berurutan ---
    var dragAnchor by remember { mutableIntStateOf(-1) }
    var dragBase by remember { mutableStateOf(setOf<String>()) }
    var edgePos by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Unspecified) }
    var areaH by remember { mutableIntStateOf(0) }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val useGrid = !inCloud && (p.fmView == FmView.GRID || p.fmView == FmView.GALLERY)
    val gridNow = androidx.compose.runtime.rememberUpdatedState(useGrid)
    fun hitAt(o: androidx.compose.ui.geometry.Offset): Int? = if (gridNow.value) gridState.fileIndexAt(o) else listState.fileIndexAt(o)
    fun dragOver(i: Int) {
        val l = files ?: return
        if (dragAnchor !in l.indices || i !in l.indices) return
        selected = dragBase + (minOf(dragAnchor, i)..maxOf(dragAnchor, i)).map { l[it].absolutePath }
    }
    fun dragEnd(moved: Boolean) {
        val f = files?.getOrNull(dragAnchor)
        dragAnchor = -1
        if (moved || f == null) return
        // Tanpa seret = tekan lama biasa → menu aksi
        if (selected.isEmpty()) menuFor = f.absolutePath
        else { if (f.absolutePath !in selected) selected = selected + f.absolutePath; selMenuAt = f.absolutePath }
    }
    val dragMod = Modifier
        .onSizeChanged { areaH = it.height }
        .longPressDragSelect(
            enabled = !inCloud,
            hit = { hitAt(it) },
            onStart = { dragAnchor = it; dragBase = selected },
            onOver = { dragOver(it) },
            onEnd = { dragEnd(it) },
            onEdge = { edgePos = it },
            haptic = { haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress) },
        )
    // Gulir otomatis saat jari di dekat tepi atas/bawah ketika menyeret
    LaunchedEffect(useGrid) {
        val edge = 72f * ctx.resources.displayMetrics.density
        while (true) {
            androidx.compose.runtime.withFrameNanos { }
            val pos = edgePos
            if (pos == androidx.compose.ui.geometry.Offset.Unspecified || dragAnchor < 0 || areaH == 0) continue
            val dy = when {
                pos.y < edge -> -(edge - pos.y) / edge * 28f
                pos.y > areaH - edge -> (pos.y - (areaH - edge)) / edge * 28f
                else -> 0f
            }
            if (dy != 0f) {
                if (useGrid) gridState.scrollBy(dy) else listState.scrollBy(dy)
                hitAt(pos)?.let { dragOver(it) }
            }
        }
    }

    // --- Tempel: berjalan di latar (notifikasi + pop-up proses), hasil ditangani di sini ---
    val opRunning by FileOps.running.collectAsStateWithLifecycle()
    val opPaused by FileOps.paused.collectAsStateWithLifecycle()
    val opResult by FileOps.result.collectAsStateWithLifecycle()
    val opConflict by FileOps.conflict.collectAsStateWithLifecycle()
    var progHidden by remember { mutableStateOf(false) }
    fun startPaste() {
        val t = tree
        val d = cloudDoc
        val target = dir
        val cloudDest = inCloud && t != null && d != null
        progHidden = false
        if (!FileOps.start(ctx) { if (cloudDest) FileOps.pasteToCloud(ctx, t!!, d!!) else FileOps.paste(ctx, target) })
            toast(tr("Tunggu proses yang sedang berjalan selesai", "Wait for the current operation to finish"))
    }
    LaunchedEffect(opResult) {
        val r = opResult ?: return@LaunchedEffect
        FileOps.result.value = null
        refresh++
        val e = r.error
        when {
            e is VolAccess.NeedGrant -> askGrant(e.vol) { startPaste() }
            r.cancelled -> toast(tr("Dibatalkan · ${r.ok} item sudah selesai", "Cancelled · ${r.ok} items finished"))
            e != null -> Toast.makeText(ctx, tr("Gagal: ", "Failed: ") + (e.message ?: e.javaClass.simpleName), Toast.LENGTH_LONG).show()
            r.fail == 0 -> toast(
                tr("${r.ok} item ditempel", "${r.ok} items pasted") +
                    (if (FileOps.skipped > 0) tr(", ${FileOps.skipped} dilewati", ", ${FileOps.skipped} skipped") else ""),
            )
            else -> Toast.makeText(ctx, failMsg(r.ok, r.fail, "berhasil", "done"), Toast.LENGTH_LONG).show()
        }
    }

    Column(Modifier.fillMaxSize()) {
        // Pintasan lokal + lokasi cloud (disembunyikan di dashboard)
        if (!showHome) Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(false, { home = true; collName = null; cloudTree = null; selected = emptySet() },
                label = { Text(tr("Beranda", "Home")) }, leadingIcon = { Icon(Icons.Rounded.Home, null, Modifier.size(18.dp)) })
            listOf(
                ROOT to tr("Internal", "Internal"),
                "$ROOT/${Environment.DIRECTORY_DOWNLOADS}" to "Download",
                "$ROOT/${Environment.DIRECTORY_DCIM}" to "DCIM",
                "$ROOT/${Environment.DIRECTORY_DOCUMENTS}" to "Documents",
                "$ROOT/${Environment.DIRECTORY_PICTURES}" to "Pictures",
            ).filter { File(it.first).exists() }.forEach { (path, label) ->
                FilterChip(!inCloud && dirPath == path, { go(path) }, label = { Text(label) })
            }
            vols.filter { it.removable }.forEach { v ->
                FilterChip(
                    !inCloud && curVol?.path == v.path, { go(v.path) },
                    label = { Text(v.label + if (v.readOnly) tr(" (baca saja)", " (read-only)") else "", maxLines = 1) },
                    leadingIcon = { Icon(if (v.usb) Icons.Rounded.Usb else Icons.Rounded.SdCard, null, Modifier.size(18.dp)) },
                )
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
                } else if (showHome) {
                    Text(tr("File", "Files"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 4.dp, top = 6.dp, bottom = 6.dp))
                } else if (coll != null) {
                    TextButton(onClick = { home = true; collName = null; selected = emptySet() }) { Text(tr("Beranda", "Home")) }
                    Icon(Icons.Rounded.ChevronRight, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(onClick = {}) { Text(coll.label, maxLines = 1) }
                } else {
                    val parts = dirPath.removePrefix(curRoot).split('/').filter { it.isNotEmpty() }
                    val rootLabel = curVol?.label ?: tr("Internal", "Internal")
                    TextButton(onClick = { go(curRoot) }) {
                        if (curVol?.removable == true) { Icon(if (curVol.usb) Icons.Rounded.Usb else Icons.Rounded.SdCard, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)) }
                        Text(rootLabel, maxLines = 1)
                    }
                    var acc = curRoot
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
            if (!showHome && coll == null) IconButton(onClick = { dialog = FmDialog.MKDIR }) { Icon(Icons.Rounded.CreateNewFolder, tr("Folder baru", "New folder")) }
            if (!inCloud && !showHome) ViewMenu()
            IconButton(onClick = { dialog = FmDialog.SETTINGS }) { Icon(Icons.Rounded.Tune, tr("Pengaturan File Manager", "File Manager settings")) }
        }

        val gridMode = !inCloud && (p.fmView == FmView.GRID || p.fmView == FmView.GALLERY)
        if (showHome) {
            FileHome(
                Modifier.weight(1f), vols = vols, clouds = roots, refresh = refresh,
                onOpen = { t ->
                    when (t) {
                        is HomeTarget.Path -> go(t.path)
                        is HomeTarget.Coll -> { collName = t.c.name; home = false; selected = emptySet(); scope.launch { listState.scrollToItem(0); runCatching { gridState.scrollToItem(0) } } }
                        HomeTarget.PyHide -> id.periyadi.pydroid.Nav.request.value = id.periyadi.pydroid.Tool.PYHIDE
                    }
                },
                onCloud = { c -> openCloud(c.tree) },
                onAddCloud = { dialog = FmDialog.CLOUD },
                onClean = { id.periyadi.pydroid.Nav.request.value = id.periyadi.pydroid.Tool.CLEANER },
            )
        } else if (gridMode) {
            val gallery = p.fmView == FmView.GALLERY
            val tile = p.fmThumbSize.dp
            val cell = if (gallery) (tile * 1.6f).coerceIn(72.dp, 260.dp) else (tile + 28.dp).coerceAtLeast(72.dp)
            val list = files
            LazyVerticalGrid(
                GridCells.Adaptive(cell),
                Modifier.weight(1f).then(dragMod),
                state = gridState,
                contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = 12.dp),
            ) {
                if (list == null) item(span = { GridItemSpan(maxLineSpan) }) { LinearProgressIndicator(Modifier.fillMaxWidth().padding(16.dp)) }
                else if (list.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                    Hint(tr("Folder kosong", "Empty folder") + if (!p.fmShowHidden) tr(" (file tersembunyi tidak ditampilkan)", " (hidden files are not shown)") else "")
                } else {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Box(Modifier.padding(horizontal = 4.dp)) { Hint(tr("${list.size} item · tekan lama: menu aksi · tekan lama lalu seret: pilih berurutan", "${list.size} items · long-press: actions · long-press & drag: select a range")) }
                    }
                    items(list.size, key = { i -> "$i|${list[i].name}" }) { i ->
                        val f = list[i]
                        val isSel = f.absolutePath in selected
                        FmTile(
                            f = f, selected = isSel, selecting = selected.isNotEmpty(), thumbs = p.fmThumbs,
                            size = if (gallery) cell else tile, gallery = gallery,
                            onClick = {
                                when {
                                    selected.isNotEmpty() -> selected = if (isSel) selected - f.absolutePath else selected + f.absolutePath
                                    f.isDirectory -> go(f.absolutePath)
                                    Archive.isArchive(f.name) -> { arcFile = f; dialog = FmDialog.ARCHIVE }
                                    p.fmInternalViewer && isViewable(f) -> {
                                        val media = files.orEmpty().filter { isViewable(it) }
                                        viewer = media to media.indexOfFirst { it.absolutePath == f.absolutePath }.coerceAtLeast(0)
                                    }
                                    else -> FileOpener.open(ctx, f.absolutePath)
                                }
                            },
                            onLongClick = null, // ditangani tekan lama + seret di tingkat daftar
                        )
                        if (menuFor == f.absolutePath) Box { FileMenu(f, onDismiss = { menuFor = null }, onAction = { act -> menuFor = null; handleMenu(f, act) }) }
                        if (selMenuAt == f.absolutePath && selected.isNotEmpty()) Box { SelMenu(selActs(), selected.size) { selMenuAt = null } }
                    }
                }
            }
        } else LazyColumn(
            Modifier.weight(1f).then(dragMod),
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
                            onLongClick = {
                                if (cloudSel.isEmpty()) cloudSel = setOf(n.docId)
                                else { if (!isSel) cloudSel = cloudSel + n.docId; selMenuAt = "cloud:" + n.docId }
                            },
                        )
                        if (selMenuAt == "cloud:" + n.docId && cloudSel.isNotEmpty()) Box { SelMenu(selActs(), cloudSel.size) { selMenuAt = null } }
                    }
                }
            } else {
                val list = files
                if (list == null) item { LinearProgressIndicator(Modifier.fillMaxWidth().padding(16.dp)) }
                else if (list.isEmpty()) item {
                    Hint(tr("Folder kosong", "Empty folder") + if (!p.fmShowHidden) tr(" (file tersembunyi tidak ditampilkan)", " (hidden files are not shown)") else "")
                }
                else {
                    item { Hint(tr("${list.size} item · tekan lama: menu aksi · tekan lama lalu seret: pilih berurutan", "${list.size} items · long-press: actions · long-press & drag: select a range")) }
                    itemsIndexed(list, key = { i, f -> "$i|${f.name}" }) { _, f ->
                        val isSel = f.absolutePath in selected
                        FmRow(
                            f = f, selected = isSel, selecting = selected.isNotEmpty(), thumbs = p.fmThumbs,
                            thumbSize = p.fmThumbSize.coerceIn(32, 96).dp, compact = p.fmView == FmView.COMPACT, showParent = coll != null,
                            onClick = {
                                when {
                                    selected.isNotEmpty() -> selected = if (isSel) selected - f.absolutePath else selected + f.absolutePath
                                    f.isDirectory -> go(f.absolutePath)
                                    Archive.isArchive(f.name) -> { arcFile = f; dialog = FmDialog.ARCHIVE }
                                    p.fmInternalViewer && isViewable(f) -> {
                                        val media = files.orEmpty().filter { isViewable(it) }
                                        viewer = media to media.indexOfFirst { it.absolutePath == f.absolutePath }.coerceAtLeast(0)
                                    }
                                    else -> FileOpener.open(ctx, f.absolutePath)
                                }
                            },
                            onLongClick = null, // ditangani tekan lama + seret di tingkat daftar
                        )
                        if (menuFor == f.absolutePath) Box { FileMenu(f, onDismiss = { menuFor = null }, onAction = { act -> menuFor = null; handleMenu(f, act) }) }
                        if (selMenuAt == f.absolutePath && selected.isNotEmpty()) Box { SelMenu(selActs(), selected.size) { selMenuAt = null } }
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
                        Box {
                            var open by remember { mutableStateOf(false) }
                            FilledTonalButton(onClick = { open = true }) {
                                Text(tr("Aksi", "Actions")); Spacer(Modifier.width(4.dp)); Icon(Icons.Rounded.ArrowDropDown, null)
                            }
                            if (open) SelMenu(selActs(), count) { open = false }
                        }
                    }
                }
            }
            progress != null && progHidden -> progress?.let { pr ->
                Surface(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp).clip(RoundedCornerShape(24.dp)).clickable { progHidden = false },
                    color = MaterialTheme.colorScheme.primaryContainer, tonalElevation = 3.dp,
                ) {
                    Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        val f = pr.fraction
                        if (f != null) CircularProgressIndicator(progress = { f }, modifier = Modifier.size(22.dp), strokeWidth = 3.dp)
                        else CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 3.dp)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            (if (opPaused) tr("Dijeda", "Paused") else pr.label) + (f?.let { " ${(it * 100).toInt()}%" } ?: "") +
                                (if (pr.total > 0) " · ${pr.done}/${pr.total}" else ""),
                            Modifier.weight(1f), fontWeight = FontWeight.SemiBold, maxLines = 1,
                        )
                        if (opRunning) {
                            IconButton(onClick = { FileOps.togglePause() }) {
                                Icon(if (opPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause, if (opPaused) tr("Lanjutkan", "Resume") else tr("Jeda", "Pause"))
                            }
                            IconButton(onClick = { FileOps.cancel() }) { Icon(Icons.Rounded.Close, tr("Batal", "Cancel")) }
                        }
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
                    Button(onClick = { startPaste() }, enabled = !opRunning) {
                        Icon(Icons.Rounded.ContentPaste, null); Spacer(Modifier.width(6.dp)); Text(tr("Tempel di sini", "Paste here"))
                    }
                }
            }
        }
    }

    val askC = opConflict
    if (askC != null) ConflictDialog(askC)
    else if (!progHidden) progress?.let { pr -> CopyProgressDialog(pr, opPaused, opRunning) { progHidden = true } }

    if (grantAsk) grantVol?.let { v ->
        AlertDialog(
            onDismissRequest = { grantAsk = false; grantRetry = null },
            icon = { Icon(if (v.usb) Icons.Rounded.Usb else Icons.Rounded.SdCard, null) },
            title = { Text(tr("Izinkan akses ke ${v.label}", "Allow access to ${v.label}")) },
            text = {
                Text(tr(
                    "Android hanya mengizinkan PY-Droid menulis ke ${v.label} (salin, pindah, hapus, ganti nama) setelah Anda memberi izin sekali.\n\nDi layar berikutnya pastikan yang terbuka adalah ${v.label} paling atas (bukan folder di dalamnya), lalu ketuk \"Gunakan folder ini\" → \"Izinkan\".",
                    "Android only lets PY-Droid write to ${v.label} (copy, move, delete, rename) after you grant access once.\n\nOn the next screen make sure the top of ${v.label} is open (not a folder inside it), then tap \"Use this folder\" → \"Allow\".",
                ))
            },
            confirmButton = {
                TextButton(onClick = {
                    grantAsk = false
                    runCatching { grantLauncher.launch(VolAccess.grantIntent(ctx, v)) }
                        .onFailure { toast(tr("Pemilih folder sistem tidak tersedia", "System folder picker unavailable")) }
                }) { Text(tr("Lanjut", "Continue")) }
            },
            dismissButton = { TextButton(onClick = { grantAsk = false; grantRetry = null }) { Text(tr("Batal", "Cancel")) } },
        )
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
                        fun doDelete() {
                            scope.launch {
                                val res = runCatching { withContext(Dispatchers.IO) { FileOps.delete(ctx, paths) } }
                                val e = res.exceptionOrNull()
                                if (e is VolAccess.NeedGrant) { askGrant(e.vol) { doDelete() }; return@launch }
                                val (ok, fail) = res.getOrDefault(0 to paths.size)
                                selected = emptySet(); refresh++
                                if (fail == 0) toast(tr("$ok item dihapus", "$ok items deleted"))
                                else Toast.makeText(ctx, failMsg(ok, fail, "dihapus", "deleted"), Toast.LENGTH_LONG).show()
                            }
                        }
                        doDelete()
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
                    fun doRename() {
                        val r = runCatching { FileOps.rename(ctx, f, name) }
                        val e = r.exceptionOrNull()
                        when {
                            e is VolAccess.NeedGrant -> askGrant(e.vol) { doRename() }
                            r.getOrDefault(false) -> { selected = emptySet(); refresh++ }
                            else -> toast(tr("Nama tidak valid atau sudah dipakai", "Invalid name or already exists"))
                        }
                    }
                    doRename()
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
            } else {
                val target = dir
                fun doMkdir() {
                    val r = runCatching { FileOps.mkdir(ctx, target, name) }
                    val e = r.exceptionOrNull()
                    when {
                        e is VolAccess.NeedGrant -> askGrant(e.vol) { doMkdir() }
                        r.getOrDefault(false) -> refresh++
                        else -> toast(tr("Nama tidak valid atau sudah dipakai", "Invalid name or already exists"))
                    }
                }
                doMkdir()
            }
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
    viewer?.let { (list, i) -> if (list.isNotEmpty()) MediaViewer(list, i) { viewer = null } else viewer = null }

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
        if (n.isDir) Box(
            Modifier.size(42.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Folder, null, tint = MaterialTheme.colorScheme.primary)
        } else FileTypeGlyph(n.name, 42.dp)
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
private fun FmRow(
    f: File, selected: Boolean, selecting: Boolean, thumbs: Boolean,
    thumbSize: Dp = 42.dp, compact: Boolean = false, showParent: Boolean = false,
    onClick: () -> Unit, onLongClick: (() -> Unit)?,
) {
    val box = if (compact) 26.dp else thumbSize
    val cat = remember(f.path) { FileCategory.of(f.name) }
    val isDir = remember(f.path) { f.isDirectory }
    val info by produceState("", f.path) {
        value = withContext(Dispatchers.IO) {
            if (isDir) tr("${f.list()?.size ?: 0} item", "${f.list()?.size ?: 0} items") + " · " + ago(f.lastModified())
            else f.length().bytes() + " · " + ago(f.lastModified()) + if (showParent) " · " + (f.parentFile?.name ?: "") else ""
        }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else androidx.compose.ui.graphics.Color.Transparent)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(vertical = if (compact) 2.dp else 6.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selecting) Checkbox(selected, { onClick() })
        if (isDir) {
            Box(
                Modifier.size(box).clip(RoundedCornerShape(if (compact) 6.dp else 8.dp)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.Folder, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size((box * 0.55f).coerceIn(16.dp, 48.dp))) }
        } else if (thumbs && !compact) {
            FileThumb(f.absolutePath, cat, size = box)
        } else {
            FileTypeGlyph(f.name, box, radius = if (compact) 6.dp else 8.dp)
        }
        Spacer(Modifier.width(10.dp))
        val nameColor = if (f.name.startsWith(".")) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
        if (compact) {
            Text(f.name, maxLines = 1, overflow = TextOverflow.Ellipsis, color = nameColor, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            Text(info.substringBefore(" · "), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        } else Column(Modifier.weight(1f)) {
            Text(f.name, maxLines = 1, overflow = TextOverflow.Ellipsis, color = nameColor)
            Text(info, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

/** Ubin untuk mode Grid (ikon + nama) dan Galeri (kotak besar). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FmTile(
    f: File, selected: Boolean, selecting: Boolean, thumbs: Boolean, size: Dp, gallery: Boolean,
    onClick: () -> Unit, onLongClick: (() -> Unit)?,
) {
    val cat = remember(f.path) { FileCategory.of(f.name) }
    val isDir = remember(f.path) { f.isDirectory }
    Column(
        Modifier
            .padding(3.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f) else androidx.compose.ui.graphics.Color.Transparent)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(if (gallery) 2.dp else 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box {
            val boxMod = if (gallery) Modifier.fillMaxWidth().aspectRatio(1f) else Modifier.size(size)
            when {
                isDir -> Box(
                    boxMod.clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Folder, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size((size * 0.45f).coerceIn(20.dp, 72.dp))) }
                thumbs -> FileThumb(f.absolutePath, cat, size = size, modifier = boxMod, radius = 10.dp)
                else -> FileTypeGlyph(f.name, size, boxMod, radius = 10.dp)
            }
            if (selecting) Icon(
                if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(22.dp)
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.7f), RoundedCornerShape(50)),
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            f.name, maxLines = if (gallery) 1 else 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            style = MaterialTheme.typography.labelSmall,
            color = if (f.name.startsWith(".")) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
        )
    }
}

private fun viewIcon(v: FmView) = when (v) {
    FmView.LIST -> Icons.AutoMirrored.Rounded.ViewList
    FmView.COMPACT -> Icons.Rounded.ViewHeadline
    FmView.GRID -> Icons.Rounded.GridView
    FmView.GALLERY -> Icons.Rounded.PhotoLibrary
}

private fun viewLabel(v: FmView) = when (v) {
    FmView.LIST -> tr("Daftar", "List")
    FmView.COMPACT -> tr("Ringkas", "Compact")
    FmView.GRID -> tr("Grid / ikon", "Grid / icons")
    FmView.GALLERY -> tr("Galeri", "Gallery")
}

/** Penggeser ukuran thumbnail; disimpan saat jari dilepas agar tidak menulis pengaturan terus-menerus. */
@Composable
private fun ThumbSizeSlider() {
    val ctx = LocalContext.current
    val p by AppSettings.prefs.collectAsStateWithLifecycle()
    var v by remember(p.fmThumbSize) { mutableStateOf(p.fmThumbSize.toFloat()) }
    val enabled = p.fmView != FmView.COMPACT
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(tr("Ukuran thumbnail", "Thumbnail size"), style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            Text(if (enabled) "${v.toInt()} dp" else tr("tetap di mode Ringkas", "fixed in Compact"), style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Slider(
            v, { v = it }, enabled = enabled, valueRange = 32f..160f,
            onValueChangeFinished = { val n = v.toInt(); AppSettings.update(ctx) { it.copy(fmThumbSize = n) } },
        )
        Hint(
            when (p.fmView) {
                FmView.LIST -> tr("Daftar: ukuran ikon/foto di kiri (maks. 96 dp)", "List: size of the icon/photo on the left (max 96 dp)")
                FmView.GRID -> tr("Grid: ukuran ikon tiap ubin — makin besar, makin sedikit kolom", "Grid: icon size per tile — bigger means fewer columns")
                FmView.GALLERY -> tr("Galeri: ukuran kotak foto — makin besar, makin sedikit kolom", "Gallery: photo tile size — bigger means fewer columns")
                FmView.COMPACT -> tr("Ringkas: ikon kecil satu baris, cocok untuk folder berisi banyak file", "Compact: small one-line icons, good for folders with many files")
            },
        )
    }
}

/** Tombol di bilah atas: pilih mode tampilan + ukuran thumbnail. */
@Composable
private fun ViewMenu() {
    val ctx = LocalContext.current
    val p by AppSettings.prefs.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(viewIcon(p.fmView), tr("Tampilan", "View")) }
        DropdownMenu(open, { open = false }) {
            FmView.entries.forEach { v ->
                DropdownMenuItem(
                    text = { Text(viewLabel(v), fontWeight = if (v == p.fmView) FontWeight.SemiBold else FontWeight.Normal) },
                    leadingIcon = { Icon(viewIcon(v), null, tint = if (v == p.fmView) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant) },
                    trailingIcon = { if (v == p.fmView) Icon(Icons.Rounded.CheckCircle, null, tint = MaterialTheme.colorScheme.primary) },
                    onClick = { AppSettings.update(ctx) { it.copy(fmView = v) } },
                )
            }
            HorizontalDivider()
            Box(Modifier.width(260.dp).padding(horizontal = 16.dp, vertical = 8.dp)) { ThumbSizeSlider() }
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
internal fun NameDialog(title: String, initial: String, onDismiss: () -> Unit, onOk: (String) -> Unit) {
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
internal fun DetailsDialog(f: File, onDismiss: () -> Unit) {
    val stats by produceState<FileOps.Stats?>(null, f.path) { value = withContext(Dispatchers.IO) { FileOps.stats(f) } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(f.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                InfoRow(tr("Lokasi", "Location"), f.parent?.let { par ->
                    val v = Volumes.of(par, Volumes.list(LocalContext.current))
                    (v?.label ?: "") + (if (v != null) par.removePrefix(v.path) else par).ifEmpty { "/" }
                } ?: "/")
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
        SwitchRow(
            tr("Buka foto & video di PY-Droid", "Open photos & videos in PY-Droid"),
            tr("Matikan untuk selalu memakai aplikasi lain. Di penampil tetap ada tombol \"Buka dengan\".", "Turn off to always use another app. The viewer still has an \"Open with\" button."),
            p.fmInternalViewer,
        ) { v -> AppSettings.update(ctx) { it.copy(fmInternalViewer = v) } }
        SwitchRow(tr("Pratinjau foto & video", "Photo & video previews"), tr("Matikan untuk menghemat baterai di folder besar", "Turn off to save battery in big folders"), p.fmThumbs) { v ->
            AppSettings.update(ctx) { it.copy(fmThumbs = v) }
        }
        HorizontalDivider()
        Text(tr("Tampilan", "View"), style = MaterialTheme.typography.labelLarge)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FmView.entries.forEach { v ->
                FilterChip(p.fmView == v, { AppSettings.update(ctx) { it.copy(fmView = v) } }, label = { Text(viewLabel(v)) },
                    leadingIcon = { Icon(viewIcon(v), null, Modifier.size(18.dp)) })
            }
        }
        ThumbSizeSlider()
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

/** Satu aksi di bilah bawah File Manager. */
private class FmAct(val key: String, val icon: ImageVector, val label: String, val danger: Boolean = false, val onClick: () -> Unit)

/** Menu drop-down saat file/folder ditekan lama. */
@Composable
internal fun FileMenu(
    f: File,
    onDismiss: () -> Unit,
    only: Set<String>? = null,
    extra: List<Triple<String, ImageVector, String>> = emptyList(),
    onAction: (String) -> Unit,
) {
    val isDir = remember(f.path) { f.isDirectory }
    val all = buildList {
        add(Triple("open", Icons.AutoMirrored.Rounded.OpenInNew, if (isDir) tr("Buka folder", "Open folder") else tr("Buka", "Open")))
        if (!isDir) add(Triple("openwith", Icons.Rounded.Apps, tr("Buka dengan…", "Open with…")))
        addAll(extra)
        add(Triple("select", Icons.Rounded.Checklist, tr("Pilih beberapa", "Select multiple")))
        add(Triple("copy", Icons.Rounded.ContentCopy, tr("Salin", "Copy")))
        add(Triple("move", Icons.Rounded.DriveFileMove, tr("Pindahkan", "Move")))
        add(Triple("rename", Icons.Rounded.DriveFileRenameOutline, tr("Ganti nama", "Rename")))
        if (!isDir) add(Triple("share", Icons.Rounded.Share, tr("Bagikan", "Share")))
        if (!isDir && Archive.isArchive(f.name)) add(Triple("extract", Icons.Rounded.Unarchive, tr("Ekstrak", "Extract")))
        add(Triple("zip", Icons.Rounded.FolderZip, tr("Kompres ZIP", "Compress ZIP")))
        add(Triple("hide", Icons.Rounded.Lock, tr("Pindah ke PY-Hide", "Move to PY-Hide")))
        if (!isDir) add(Triple("upload", Icons.Rounded.CloudUpload, tr("Upload ke cloud", "Upload to cloud")))
        add(Triple("details", Icons.Rounded.Info, tr("Detail", "Details")))
        add(Triple("delete", Icons.Rounded.Delete, tr("Hapus", "Delete")))
    }
    val items = all.filter { (k, _, _) -> only == null || k in only || extra.any { it.first == k } }
    DropdownMenu(expanded = true, onDismissRequest = onDismiss) {
        Text(f.name, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).widthIn(max = 240.dp))
        HorizontalDivider()
        items.forEach { (key, icon, label) ->
            val danger = key == "delete"
            DropdownMenuItem(
                text = { Text(label, color = if (danger) Danger else MaterialTheme.colorScheme.onSurface) },
                leadingIcon = { Icon(icon, null, tint = if (danger) Danger else MaterialTheme.colorScheme.onSurfaceVariant) },
                onClick = { onAction(key) },
            )
        }
    }
}

/** Menu drop-down aksi untuk item yang dipilih (satu atau beberapa). */
@Composable
private fun SelMenu(acts: List<FmAct>, count: Int, onDismiss: () -> Unit) {
    DropdownMenu(expanded = true, onDismissRequest = onDismiss) {
        Text(tr("$count dipilih", "$count selected"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        HorizontalDivider()
        acts.forEach { a ->
            DropdownMenuItem(
                text = { Text(a.label, color = if (a.danger) Danger else MaterialTheme.colorScheme.onSurface) },
                leadingIcon = { Icon(a.icon, null, tint = if (a.danger) Danger else MaterialTheme.colorScheme.onSurfaceVariant) },
                onClick = { onDismiss(); a.onClick() },
            )
        }
    }
}

/** Pop-up proses salin/pindah (mirip My Files): progres, jumlah, persen, ukuran & kecepatan; Batal · Jeda · Sembunyikan. */
@Composable
private fun CopyProgressDialog(pr: OpProgress, paused: Boolean, running: Boolean, onHide: () -> Unit) {
    // Kecepatan dari perubahan byte
    var lastB by remember { mutableStateOf(pr.bytesDone) }
    var lastT by remember { mutableStateOf(System.currentTimeMillis()) }
    var speed by remember { mutableStateOf(0L) }
    LaunchedEffect(pr.bytesDone) {
        val now = System.currentTimeMillis()
        val dt = now - lastT
        if (dt >= 700) {
            speed = if (paused) 0 else ((pr.bytesDone - lastB).coerceAtLeast(0) * 1000 / dt)
            lastB = pr.bytesDone; lastT = now
        }
    }
    androidx.compose.ui.window.Dialog(onDismissRequest = onHide) {
        Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, tonalElevation = 6.dp) {
            Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 8.dp)) {
                Text(
                    if (paused) tr("Dijeda", "Paused") else pr.label + tr(" file…", " files…"),
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold,
                )
                if (pr.current.isNotBlank()) Text(
                    pr.current, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp),
                )
                Spacer(Modifier.height(18.dp))
                val f = pr.fraction
                if (f != null) LinearProgressIndicator(progress = { f }, modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)))
                else LinearProgressIndicator(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)))
                Spacer(Modifier.height(10.dp))
                Row {
                    Text(if (pr.total > 0) "${pr.done}/${pr.total}" else "${pr.done}", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                    f?.let { Text("${(it * 100).toInt()}%", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                if (pr.bytesTotal > 0) Text(
                    "${pr.bytesDone.bytes()} / ${pr.bytesTotal.bytes()}" +
                        (if (speed > 0 && !paused) " · ${speed.bytes()}/s" else "") +
                        (if (speed > 0 && !paused) " · " + tr("sisa ±", "~") + eta((pr.bytesTotal - pr.bytesDone) / speed) + tr("", " left") else ""),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp),
                )
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    if (running) {
                        TextButton(onClick = { FileOps.cancel() }) { Text(tr("Batal", "Cancel"), color = Danger) }
                        TextButton(onClick = { FileOps.togglePause() }) { Text(if (paused) tr("Lanjutkan", "Resume") else tr("Jeda", "Pause")) }
                    }
                    TextButton(onClick = onHide) { Text(tr("Sembunyikan", "Hide")) }
                }
            }
        }
    }
}

private fun eta(sec: Long): String = when {
    sec < 60 -> tr("$sec dtk", "${sec}s")
    sec < 3600 -> tr("${sec / 60} mnt", "${sec / 60} min")
    else -> tr("${sec / 3600} j ${sec % 3600 / 60} mnt", "${sec / 3600} h ${sec % 3600 / 60} min")
}

/** Nama yang sama sudah ada di tujuan: Ganti · Simpan keduanya · Lewati, dengan "Terapkan ke semua"; Batal menghentikan semua. */
@Composable
private fun ConflictDialog(ask: ConflictAsk) {
    var all by remember(ask) { mutableStateOf(false) }
    val fmt = remember { java.text.SimpleDateFormat("d MMM yyyy HH:mm", java.util.Locale.getDefault()) }
    fun answer(c: Conflict) { ask.answer.complete(c to all) }
    androidx.compose.ui.window.Dialog(onDismissRequest = { }) {
        Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, tonalElevation = 6.dp) {
            Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 12.dp)) {
                Text(
                    if (ask.isDir) tr("Folder sudah ada", "Folder already exists") else tr("File sudah ada", "File already exists"),
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold,
                )
                Text(ask.name, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                Spacer(Modifier.height(10.dp))
                val same = !ask.isDir && ask.srcSize == ask.dstSize
                Text(
                    tr("Yang baru: ", "New: ") + "${ask.srcSize.bytes()} · ${fmt.format(java.util.Date(ask.srcTime))}\n" +
                        tr("Yang ada: ", "Existing: ") + "${ask.dstSize.bytes()} · ${fmt.format(java.util.Date(ask.dstTime))}" +
                        (if (same) tr("\nUkurannya sama — kemungkinan file yang sama.", "\nSame size — probably the same file.") else ""),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (ask.isDir) Text(
                    tr("Ganti = isi digabung; file bernama sama di dalamnya ditimpa.", "Replace = contents are merged; files with the same name inside are overwritten."),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp),
                )
                if (ask.remaining > 1) Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(12.dp)).clickable { all = !all },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    androidx.compose.material3.Checkbox(all, { all = it })
                    Text(tr("Terapkan ke semua (${ask.remaining} item tersisa)", "Apply to all (${ask.remaining} items left)"))
                }
                Spacer(Modifier.height(8.dp))
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
                    TextButton(onClick = { answer(Conflict.REPLACE) }) { Text(if (ask.isDir) tr("Gabung & ganti", "Merge & replace") else tr("Ganti", "Replace")) }
                    TextButton(onClick = { answer(Conflict.KEEP_BOTH) }) { Text(tr("Simpan keduanya (nama baru)", "Keep both (new name)")) }
                    TextButton(onClick = { answer(Conflict.SKIP) }) { Text(tr("Lewati", "Skip")) }
                    TextButton(onClick = { FileOps.cancel() }) { Text(tr("Batalkan semua", "Cancel all"), color = Danger) }
                }
            }
        }
    }
}
