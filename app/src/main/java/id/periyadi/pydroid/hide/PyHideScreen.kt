package id.periyadi.pydroid.hide

import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.Settings
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.periyadi.pydroid.Nav
import id.periyadi.pydroid.Tool
import id.periyadi.pydroid.ui.components.Hint
import id.periyadi.pydroid.ui.components.InfoRow
import id.periyadi.pydroid.ui.components.SectionCard
import id.periyadi.pydroid.ui.theme.Danger
import id.periyadi.pydroid.ui.theme.Good
import id.periyadi.pydroid.ui.theme.Warn
import id.periyadi.pydroid.util.bytes
import id.periyadi.pydroid.util.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private const val AUTO_LOCK_MS = 60_000L

private fun Context.fragmentActivity(): FragmentActivity? {
    var c: Context = this
    while (c is ContextWrapper) {
        if (c is FragmentActivity) return c
        c = c.baseContext
    }
    return null
}

@Composable
fun PyHideScreen() {
    val ctx = LocalContext.current
    val unlocked by Vault.unlocked.collectAsStateWithLifecycle()
    var exists by remember { mutableStateOf(Vault.exists()) }
    var granted by remember { mutableStateOf(Environment.isExternalStorageManager()) }
    // Alur pembuatan: kode disiapkan dulu, brankas baru dibuat setelah kode dikonfirmasi
    var draftPw by remember { mutableStateOf<String?>(null) }
    var draftCode by remember { mutableStateOf<String?>(null) }
    var offerBio by remember { mutableStateOf(false) }

    // Kunci otomatis: saat PY-Droid ke latar (kecuali sedang membuka file di aplikasi lain) dan saat menganggur
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, ev ->
            when (ev) {
                Lifecycle.Event.ON_START -> {
                    granted = Environment.isExternalStorageManager()
                    exists = Vault.exists()
                    if (Vault.viewing) { Vault.viewing = false; Vault.lastUse = System.currentTimeMillis() }
                }
                Lifecycle.Event.ON_STOP -> if (!Vault.viewing && Vault.progress.value == null) Vault.lock(ctx)
                else -> {}
            }
        }
        owner.lifecycle.addObserver(obs)
        onDispose {
            owner.lifecycle.removeObserver(obs)
            if (Vault.progress.value == null) Vault.lock(ctx)
        }
    }
    LaunchedEffect(unlocked) {
        while (unlocked) {
            delay(5_000)
            if (!Vault.viewing && Vault.progress.value == null && System.currentTimeMillis() - Vault.lastUse > AUTO_LOCK_MS) {
                Vault.lock(ctx)
                Toast.makeText(ctx, tr("PY-Hide dikunci otomatis", "PY-Hide locked automatically"), Toast.LENGTH_SHORT).show()
            }
        }
    }

    when {
        !granted -> GrantPane()
        draftCode != null -> CodePane(
            code = draftCode!!,
            onBack = { draftCode = null; draftPw = null },
            onConfirmed = { done ->
                val pw = draftPw!!.toCharArray()
                val code = draftCode!!
                runCatching { Vault.create(pw, code) }
                    .onSuccess {
                        pw.fill(' ')
                        draftCode = null; draftPw = null; exists = true
                        offerBio = BioLock.available(ctx)
                    }
                    .onFailure { done(it.message ?: "error") }
            },
        )
        offerBio -> BioOffer(onDone = { offerBio = false })
        !exists -> SetupPane(onNext = { pw -> draftPw = pw; draftCode = Vault.newRecoveryCode() })
        !unlocked -> UnlockPane()
        else -> BrowserPane()
    }
}

// ---------------- Izin ----------------

@Composable
private fun GrantPane() {
    val ctx = LocalContext.current
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionCard(tr("Akses penyimpanan diperlukan", "Storage access needed"), Icons.Rounded.Shield) {
            Text(tr("PY-Hide menyimpan file terenkripsi di folder \"PY-Hide\" dan perlu izin \"Akses semua file\" untuk memindahkan file Anda ke sana.",
                "PY-Hide stores encrypted files in the \"PY-Hide\" folder and needs \"All files access\" to move your files there."))
            Button(onClick = {
                runCatching {
                    ctx.startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${ctx.packageName}")))
                }.onFailure { ctx.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) }
            }) { Text(tr("Beri izin", "Grant access")) }
        }
    }
}

// ---------------- Pembuatan ----------------

@Composable
private fun PasswordField(value: String, onChange: (String) -> Unit, label: String, isError: Boolean = false, support: String? = null) {
    OutlinedTextField(
        value, onChange, singleLine = true, label = { Text(label) },
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        isError = isError,
        supportingText = support?.let { s -> { Text(s) } },
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun SetupPane(onNext: (String) -> Unit) {
    var pw1 by remember { mutableStateOf("") }
    var pw2 by remember { mutableStateOf("") }
    var agree by remember { mutableStateOf(false) }
    val short = pw1.isNotEmpty() && pw1.length < 8
    val mismatch = pw2.isNotEmpty() && pw1 != pw2
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            SectionCard("PY-Hide", Icons.Rounded.Shield) {
                Text(tr("Brankas terenkripsi untuk file pribadi. Isi file dan namanya diacak (AES-256) sehingga tidak bisa dibuka aplikasi lain, galeri, atau komputer tanpa kata sandi Anda.",
                    "An encrypted vault for private files. File contents and names are scrambled (AES-256), so other apps, the gallery or a computer can't open them without your password."))
                Hint(tr("Semua proses terjadi di HP ini. Tidak ada server dan tidak ada data yang dikirim.", "Everything happens on this phone. No server, nothing is sent."))
            }
        }
        item {
            SectionCard(tr("Buat kata sandi", "Create a password"), Icons.Rounded.Key) {
                PasswordField(pw1, { pw1 = it }, tr("Kata sandi (min. 8 karakter)", "Password (min. 8 characters)"), short,
                    if (short) tr("Terlalu pendek", "Too short") else null)
                PasswordField(pw2, { pw2 = it }, tr("Ulangi kata sandi", "Repeat password"), mismatch,
                    if (mismatch) tr("Tidak sama", "Doesn't match") else null)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(agree, { agree = it })
                    Text(
                        tr("Saya mengerti: jika kata sandi DAN kode pemulihan hilang, isi PY-Hide tidak bisa dibuka siapa pun, termasuk pengembang.",
                            "I understand: if both the password AND the recovery code are lost, nobody can open PY-Hide — not even the developer."),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Button(onClick = { onNext(pw1) }, enabled = pw1.length >= 8 && pw1 == pw2 && agree, modifier = Modifier.fillMaxWidth()) {
                    Text(tr("Lanjut", "Next"))
                }
            }
        }
    }
}

@Composable
private fun CodePane(code: String, onBack: () -> Unit, onConfirmed: (onErr: (String) -> Unit) -> Unit) {
    val ctx = LocalContext.current
    var typed by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val last = code.substringAfterLast('-')
    BackHandler(onBack = onBack)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            SectionCard(tr("Kode pemulihan Anda", "Your recovery code"), Icons.Rounded.Key) {
                Text(
                    code, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 22.sp,
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                )
                Text(tr("Tulis kode ini di kertas dan simpan di tempat aman. Kode ini satu-satunya cara membuka PY-Hide jika Anda lupa kata sandi, dan TIDAK akan ditampilkan lagi.",
                    "Write this code on paper and keep it somewhere safe. It's the only way to open PY-Hide if you forget your password, and it will NOT be shown again."),
                    color = Warn, style = MaterialTheme.typography.bodySmall)
                Hint(tr("Hindari menyimpannya di galeri atau catatan HP yang sama.", "Avoid storing it in this phone's gallery or notes."))
            }
        }
        item {
            SectionCard(tr("Konfirmasi", "Confirm"), null) {
                Text(tr("Ketik 5 karakter terakhir kode di atas:", "Type the last 5 characters of the code above:"), style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(typed, { typed = it.uppercase() }, singleLine = true, label = { Text(tr("Kelompok terakhir", "Last group")) },
                    modifier = Modifier.fillMaxWidth())
                Button(
                    onClick = {
                        busy = true
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                onConfirmed { msg -> scope.launch { Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show() } }
                            }
                            busy = false
                        }
                    },
                    enabled = !busy && Vault.normCode(typed) == last,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(if (busy) tr("Membuat…", "Creating…") else tr("Sudah saya catat — buat PY-Hide", "I've written it down — create PY-Hide")) }
                TextButton(onClick = onBack) { Text(tr("Kembali", "Back")) }
            }
        }
    }
}

@Composable
private fun BioOffer(onDone: () -> Unit) {
    val ctx = LocalContext.current
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        SectionCard(tr("Buka dengan sidik jari?", "Unlock with fingerprint?"), Icons.Rounded.Fingerprint) {
            Text(tr("Kunci disimpan di chip keamanan HP dan hanya bisa dipakai setelah sidik jari Anda cocok. Kata sandi tetap berlaku.",
                "The key is kept in the phone's security chip and only works after your fingerprint matches. Your password still works."))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    val act = ctx.fragmentActivity() ?: return@Button onDone()
                    BioLock.enable(act, onDone = {
                        Toast.makeText(ctx, tr("Sidik jari aktif", "Fingerprint enabled"), Toast.LENGTH_SHORT).show(); onDone()
                    }, onErr = { Toast.makeText(ctx, it, Toast.LENGTH_LONG).show() })
                }) { Text(tr("Aktifkan", "Enable")) }
                TextButton(onClick = onDone) { Text(tr("Nanti", "Later")) }
            }
        }
    }
}

// ---------------- Buka kunci ----------------

@Composable
private fun UnlockPane() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var pw by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var recover by remember { mutableStateOf(false) }
    var wait by remember { mutableStateOf(Vault.waitMs(ctx)) }
    val bio = remember { BioLock.enabled(ctx) && BioLock.available(ctx) }
    LaunchedEffect(wait) { if (wait > 0) { delay(1000); wait = Vault.waitMs(ctx) } }

    fun tryBio() {
        val act = ctx.fragmentActivity() ?: return
        BioLock.unlock(act, onDone = { Vault.onSuccess(ctx) }, onErr = { err = it })
    }
    LaunchedEffect(Unit) { if (bio && !recover) tryBio() }

    if (recover) { RecoverPane(onBack = { recover = false }); return }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionCard(tr("PY-Hide terkunci", "PY-Hide is locked"), Icons.Rounded.Lock) {
            PasswordField(pw, { pw = it; err = null }, tr("Kata sandi", "Password"), err != null, err)
            if (wait > 0) Hint(tr("Terlalu banyak percobaan. Tunggu ${wait / 1000 + 1} detik.", "Too many attempts. Wait ${wait / 1000 + 1} s."))
            Button(
                onClick = {
                    busy = true
                    val chars = pw.toCharArray()
                    scope.launch {
                        val r = withContext(Dispatchers.IO) { runCatching { Vault.unlockPassword(chars) } }
                        chars.fill(' ')
                        busy = false
                        r.onSuccess { Vault.onSuccess(ctx); pw = "" }
                            .onFailure {
                                if (it is Vault.WrongSecret) { Vault.onFail(ctx); err = tr("Kata sandi salah", "Wrong password") }
                                else err = it.message ?: it.javaClass.simpleName
                                wait = Vault.waitMs(ctx)
                            }
                    }
                },
                enabled = !busy && pw.isNotEmpty() && wait == 0L,
                modifier = Modifier.fillMaxWidth(),
            ) { Icon(Icons.Rounded.LockOpen, null); Spacer(Modifier.width(8.dp)); Text(if (busy) tr("Membuka…", "Unlocking…") else tr("Buka", "Unlock")) }
            if (bio) OutlinedButton(onClick = { tryBio() }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.Fingerprint, null); Spacer(Modifier.width(8.dp)); Text(tr("Pakai sidik jari", "Use fingerprint"))
            }
            TextButton(onClick = { recover = true }) { Text(tr("Lupa kata sandi? Pakai kode pemulihan", "Forgot password? Use recovery code")) }
        }
    }
}

@Composable
private fun RecoverPane(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var code by remember { mutableStateOf("") }
    var pw1 by remember { mutableStateOf("") }
    var pw2 by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var wait by remember { mutableStateOf(Vault.waitMs(ctx)) }
    LaunchedEffect(wait) { if (wait > 0) { delay(1000); wait = Vault.waitMs(ctx) } }
    BackHandler(onBack = onBack)
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionCard(tr("Pulihkan dengan kode", "Recover with code"), Icons.Rounded.Key) {
            OutlinedTextField(code, { code = it.uppercase(); err = null }, singleLine = true,
                label = { Text(tr("Kode pemulihan", "Recovery code")) }, isError = err != null,
                supportingText = err?.let { e -> { Text(e) } }, modifier = Modifier.fillMaxWidth())
            PasswordField(pw1, { pw1 = it }, tr("Kata sandi baru (min. 8)", "New password (min. 8)"))
            PasswordField(pw2, { pw2 = it }, tr("Ulangi kata sandi baru", "Repeat new password"), pw2.isNotEmpty() && pw1 != pw2)
            if (wait > 0) Hint(tr("Terlalu banyak percobaan. Tunggu ${wait / 1000 + 1} detik.", "Too many attempts. Wait ${wait / 1000 + 1} s."))
            Button(
                onClick = {
                    busy = true
                    val chars = pw1.toCharArray()
                    scope.launch {
                        val r = withContext(Dispatchers.IO) { runCatching { Vault.recover(code, chars) } }
                        chars.fill(' ')
                        busy = false
                        r.onSuccess {
                            Vault.onSuccess(ctx)
                            BioLock.disable(ctx)
                            Toast.makeText(ctx, tr("Kata sandi baru tersimpan. Aktifkan sidik jari lagi di pengaturan PY-Hide.",
                                "New password saved. Re-enable fingerprint in PY-Hide settings."), Toast.LENGTH_LONG).show()
                        }.onFailure {
                            if (it is Vault.WrongSecret) { Vault.onFail(ctx); err = tr("Kode pemulihan salah", "Wrong recovery code") }
                            else err = it.message ?: it.javaClass.simpleName
                            wait = Vault.waitMs(ctx)
                        }
                    }
                },
                enabled = !busy && wait == 0L && Vault.normCode(code).length == 20 && pw1.length >= 8 && pw1 == pw2,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(tr("Pulihkan & buka", "Recover & unlock")) }
            TextButton(onClick = onBack) { Text(tr("Kembali", "Back")) }
        }
    }
}

// ---------------- Isi brankas ----------------

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun BrowserPane() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val all by Vault.entries.collectAsStateWithLifecycle()
    val progress by Vault.progress.collectAsStateWithLifecycle()
    val pending by Vault.pendingAdd.collectAsStateWithLifecycle()
    var cwd by rememberSaveable { mutableStateOf("") }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var confirmDelete by remember { mutableStateOf(false) }
    var settings by remember { mutableStateOf(false) }

    fun touch() { Vault.lastUse = System.currentTimeMillis() }
    fun toast(s: String) = Toast.makeText(ctx, s, Toast.LENGTH_LONG).show()

    BackHandler(enabled = cwd.isNotEmpty() || selected.isNotEmpty()) {
        if (selected.isNotEmpty()) selected = emptySet() else cwd = cwd.substringBeforeLast('/', "")
    }

    val list = all.orEmpty()
    val files = list.filter { it.dir == cwd }.sortedBy { it.name.lowercase() }
    val prefix = if (cwd.isEmpty()) "" else "$cwd/"
    val folders = list.map { it.dir }.filter { it.startsWith(prefix) && it.length > prefix.length }
        .map { it.removePrefix(prefix).substringBefore('/') }.distinct().sortedBy { it.lowercase() }
    // Item terpilih (file & seluruh isi folder terpilih)
    fun chosen(): List<Vault.Entry> = list.filter { e ->
        e.id in selected || selected.any { s -> s.startsWith("dir:") && (e.dir == s.removePrefix("dir:") || e.dir.startsWith(s.removePrefix("dir:") + "/")) }
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { cwd = ""; selected = emptySet(); touch() }) { Icon(Icons.Rounded.Shield, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("PY-Hide") }
                var acc = ""
                cwd.split('/').filter { it.isNotEmpty() }.forEach { part ->
                    acc = if (acc.isEmpty()) part else "$acc/$part"
                    val target = acc
                    Icon(Icons.Rounded.ChevronRight, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(onClick = { cwd = target; selected = emptySet(); touch() }) { Text(part, maxLines = 1) }
                }
            }
            IconButton(onClick = { settings = true; touch() }) { Icon(Icons.Rounded.Tune, tr("Pengaturan PY-Hide", "PY-Hide settings")) }
            IconButton(onClick = { Vault.lock(ctx) }) { Icon(Icons.Rounded.Lock, tr("Kunci", "Lock")) }
        }

        progress?.let { p ->
            Column(Modifier.padding(horizontal = 16.dp)) {
                LinearProgressIndicator(progress = { if (p.total > 0) p.done.toFloat() / p.total else 0f }, modifier = Modifier.fillMaxWidth())
                Hint("${p.label} ${p.done + 1}/${p.total} · ${p.current}")
            }
        }

        if (pending.isNotEmpty() && progress == null) {
            SectionCard(tr("Pindahkan ${pending.size} item ke sini?", "Move ${pending.size} items here?"), Icons.Rounded.Lock, Modifier.padding(horizontal = 12.dp)) {
                Text(tr("File akan dienkripsi ke folder \"${cwd.ifEmpty { "PY-Hide" }}\", diperiksa ulang, lalu file aslinya dihapus.",
                    "Files are encrypted into \"${cwd.ifEmpty { "PY-Hide" }}\", verified, then the originals are deleted."), style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        val paths = pending
                        Vault.pendingAdd.value = emptyList()
                        val base = cwd
                        scope.launch {
                            val r = withContext(Dispatchers.IO) { Vault.add(paths, base, tr("Mengenkripsi", "Encrypting")) }
                            toast(
                                if (r.failed == 0 && r.firstError == null) tr("${r.ok} file aman di PY-Hide", "${r.ok} files secured in PY-Hide")
                                else tr("${r.ok} berhasil, ${r.failed} gagal. ${r.firstError ?: ""}", "${r.ok} done, ${r.failed} failed. ${r.firstError ?: ""}"),
                            )
                        }
                    }) { Text(tr("Pindahkan", "Move")) }
                    TextButton(onClick = { Vault.pendingAdd.value = emptyList() }) { Text(tr("Batal", "Cancel")) }
                }
            }
        }

        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 12.dp)) {
            if (list.isEmpty() && pending.isEmpty()) item {
                SectionCard(tr("PY-Hide masih kosong", "PY-Hide is empty"), Icons.Rounded.Shield) {
                    Text(tr("Buka File Manager, tekan lama file atau folder, lalu ketuk \"PY-Hide\".",
                        "Open File Manager, long-press files or folders, then tap \"PY-Hide\"."))
                    OutlinedButton(onClick = { Nav.request.value = Tool.FILES }) { Text(tr("Buka File Manager", "Open File Manager")) }
                }
            }
            items(folders, key = { "d:$it" }) { name ->
                val full = prefix + name
                val key = "dir:$full"
                val isSel = key in selected
                val count = list.count { it.dir == full || it.dir.startsWith("$full/") }
                Row(
                    Modifier.fillMaxWidth()
                        .combinedClickable(
                            onClick = { touch(); if (selected.isNotEmpty()) selected = if (isSel) selected - key else selected + key else { cwd = full } },
                            onLongClick = { touch(); selected = if (isSel) selected - key else selected + key },
                        )
                        .padding(vertical = 10.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Folder, null, tint = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(name, fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal)
                        Hint(tr("$count file", "$count files"))
                    }
                }
            }
            items(files, key = { it.id }) { e ->
                val isSel = e.id in selected
                Row(
                    Modifier.fillMaxWidth()
                        .combinedClickable(
                            onClick = {
                                touch()
                                if (selected.isNotEmpty()) selected = if (isSel) selected - e.id else selected + e.id
                                else scope.launch {
                                    val f = withContext(Dispatchers.IO) { runCatching { Vault.openTemp(ctx, e) } }
                                    f.onSuccess { openWith(ctx, it, e.name) }
                                        .onFailure { toast(tr("Gagal membuka: ${it.message}", "Could not open: ${it.message}")) }
                                }
                            },
                            onLongClick = { touch(); selected = if (isSel) selected - e.id else selected + e.id },
                        )
                        .padding(vertical = 10.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.InsertDriveFile, null, tint = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(e.name, maxLines = 2, fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal)
                        Hint(e.size.bytes())
                    }
                }
            }
        }

        if (selected.isNotEmpty() && progress == null) Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, tonalElevation = 3.dp) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { selected = emptySet() }) { Icon(Icons.Rounded.Close, tr("Batal", "Cancel")) }
                Text(tr("${chosen().size} file dipilih", "${chosen().size} files selected"), Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                TextButton(onClick = {
                    val items = chosen()
                    selected = emptySet()
                    val dest = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "PY-Hide")
                    scope.launch {
                        val r = withContext(Dispatchers.IO) { Vault.extract(items, dest, tr("Mendekripsi", "Decrypting")) }
                        toast(
                            if (r.failed == 0) tr("${r.ok} file dikeluarkan ke Download/PY-Hide", "${r.ok} files moved out to Download/PY-Hide")
                            else tr("${r.ok} berhasil, ${r.failed} gagal. ${r.firstError ?: ""}", "${r.ok} done, ${r.failed} failed. ${r.firstError ?: ""}"),
                        )
                    }
                }) { Icon(Icons.Rounded.Unarchive, null); Spacer(Modifier.width(4.dp)); Text(tr("Keluarkan", "Move out")) }
                TextButton(onClick = { confirmDelete = true }) { Icon(Icons.Rounded.Delete, null, tint = Danger); Spacer(Modifier.width(4.dp)); Text(tr("Hapus", "Delete"), color = Danger) }
            }
        }
    }

    if (confirmDelete) {
        val items = chosen()
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(tr("Hapus permanen ${items.size} file?", "Permanently delete ${items.size} files?")) },
            text = { Text(tr("File terenkripsi dihapus dari PY-Hide dan tidak bisa dikembalikan.", "The encrypted files are removed from PY-Hide and cannot be restored.")) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false; selected = emptySet()
                    scope.launch {
                        val n = withContext(Dispatchers.IO) { runCatching { Vault.delete(items) }.getOrDefault(0) }
                        toast(tr("$n file dihapus", "$n files deleted"))
                    }
                }) { Text(tr("Hapus", "Delete"), color = Danger) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(tr("Batal", "Cancel")) } },
        )
    }

    if (settings) ModalBottomSheet(onDismissRequest = { settings = false }) { VaultSettings() }
}

private fun openWith(ctx: Context, f: File, name: String) {
    val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
    val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(f.extension.lowercase()) ?: "*/*"
    val i = Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    Vault.viewing = true
    try {
        ctx.startActivity(Intent.createChooser(i, name).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
    } catch (_: Throwable) {
        Vault.viewing = false
        Toast.makeText(ctx, tr("Tidak ada aplikasi untuk membuka file ini", "No app can open this file"), Toast.LENGTH_SHORT).show()
    }
}

@Composable
private fun VaultSettings() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var bioOn by remember { mutableStateOf(BioLock.enabled(ctx)) }
    var old by remember { mutableStateOf("") }
    var n1 by remember { mutableStateOf("") }
    var n2 by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(tr("Pengaturan PY-Hide", "PY-Hide settings"), style = MaterialTheme.typography.titleMedium)
        if (BioLock.available(ctx)) Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(tr("Buka dengan sidik jari", "Unlock with fingerprint"))
                Hint(tr("Kunci tersimpan di chip keamanan HP ini", "Key kept in this phone's security chip"))
            }
            Switch(bioOn, { on ->
                if (on) {
                    val act = ctx.fragmentActivity() ?: return@Switch
                    BioLock.enable(act, onDone = { bioOn = true }, onErr = { msg = it })
                } else { BioLock.disable(ctx); bioOn = false }
            })
        }
        Text(tr("Ganti kata sandi", "Change password"), fontWeight = FontWeight.SemiBold)
        PasswordField(old, { old = it }, tr("Kata sandi lama", "Current password"))
        PasswordField(n1, { n1 = it }, tr("Kata sandi baru (min. 8)", "New password (min. 8)"))
        PasswordField(n2, { n2 = it }, tr("Ulangi kata sandi baru", "Repeat new password"), n2.isNotEmpty() && n1 != n2)
        Button(onClick = {
            val a = old.toCharArray(); val b = n1.toCharArray()
            scope.launch {
                val r = withContext(Dispatchers.IO) { runCatching { Vault.changePassword(a, b) } }
                a.fill(' '); b.fill(' ')
                msg = if (r.isSuccess) { old = ""; n1 = ""; n2 = ""; tr("Kata sandi diganti", "Password changed") }
                else if (r.exceptionOrNull() is Vault.WrongSecret) tr("Kata sandi lama salah", "Current password is wrong")
                else r.exceptionOrNull()?.message
                Vault.lastUse = System.currentTimeMillis()
            }
        }, enabled = old.isNotEmpty() && n1.length >= 8 && n1 == n2) { Text(tr("Simpan", "Save")) }
        msg?.let { Text(it, color = if (it.contains("salah") || it.contains("wrong")) Danger else Good) }
        InfoRow(tr("Lokasi", "Location"), "PY-Hide/")
        Hint(tr("Folder ini aman disalin ke PC atau cloud sebagai cadangan karena isinya terenkripsi. Kode pemulihan tidak bisa ditampilkan ulang.",
            "This folder is safe to copy to a PC or cloud as a backup since it's encrypted. The recovery code can't be shown again."))
    }
}
