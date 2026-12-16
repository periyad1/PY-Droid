package id.periyadi.pydroid.tools

import android.Manifest
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.net.wifi.WifiNetworkSuggestion
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PersistableBundle
import android.provider.ContactsContract
import android.provider.Settings
import android.util.Size
import android.view.HapticFeedbackConstants
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.zxing.BarcodeFormat
import com.google.zxing.Result
import com.google.zxing.client.result.AddressBookParsedResult
import com.google.zxing.client.result.EmailAddressParsedResult
import com.google.zxing.client.result.GeoParsedResult
import com.google.zxing.client.result.ISBNParsedResult
import com.google.zxing.client.result.ParsedResult
import com.google.zxing.client.result.ProductParsedResult
import com.google.zxing.client.result.ResultParser
import com.google.zxing.client.result.SMSParsedResult
import com.google.zxing.client.result.TelParsedResult
import com.google.zxing.client.result.URIParsedResult
import com.google.zxing.client.result.WifiParsedResult
import id.periyadi.pydroid.data.AppSettings
import id.periyadi.pydroid.ui.components.Hint
import id.periyadi.pydroid.ui.components.SectionCard
import id.periyadi.pydroid.ui.components.Segmented
import id.periyadi.pydroid.ui.theme.Danger
import id.periyadi.pydroid.ui.theme.Warn
import id.periyadi.pydroid.util.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** Hasil pindaian yang ditampilkan: teks mentah + format. */
private data class Scan(val text: String, val format: BarcodeFormat) {
    val parsed: ParsedResult get() = ResultParser.parseResult(Result(text, null, null, format))
}

@Composable
fun QrScreen() {
    val ctx = LocalContext.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { QrHistory.load(ctx) }

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), contentAlignment = Alignment.Center) {
            Segmented(listOf(tr("Pindai", "Scan"), tr("Buat QR", "Create QR"), tr("Riwayat", "History")), tab) { tab = it }
        }
        when (tab) {
            0 -> ScanTab()
            1 -> CreateTab()
            else -> HistoryTab()
        }
    }
}

// =================== PINDAI ===================
@Composable
private fun ScanTab() {
    val ctx = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val p by AppSettings.prefs.collectAsStateWithLifecycle()
    fun granted() = ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    var camOk by remember { mutableStateOf(granted()) }
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { camOk = it }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { camOk = granted() }
    LaunchedEffect(Unit) { if (!camOk) perm.launch(Manifest.permission.CAMERA) }

    var scan by remember { mutableStateOf<Scan?>(null) }
    val gate = remember { AtomicBoolean(false) } // true = hasil sudah ada, analisis berhenti
    // Setelah "pindai lagi", kode yang sama diabaikan sebentar agar tidak langsung terbaca ulang (tampak macet).
    val repeat = remember { RepeatGuard() }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var torch by remember { mutableStateOf(false) }
    var zoom by remember { mutableFloatStateOf(0f) }
    var busyImg by remember { mutableStateOf(false) }

    fun deliver(r: Scan) {
        scan = r
        view.performHapticFeedback(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.LONG_PRESS)
        if (p.qrSaveHistory) QrHistory.add(ctx, QrCore.formatName(r.format), r.text)
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busyImg = true
        scope.launch {
            val r = withContext(Dispatchers.Default) { runCatching { QrCore.decodeImage(ctx, uri) }.getOrNull() }
            busyImg = false
            if (r == null) Toast.makeText(ctx, tr("Tidak ada QR/barcode yang terbaca di gambar ini", "No QR/barcode found in this image"), Toast.LENGTH_LONG).show()
            else { gate.set(true); repeat.last = r.text; deliver(Scan(r.text, r.barcodeFormat)) }
        }
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Box(
                Modifier.fillMaxWidth().aspectRatio(if (scan == null) 0.85f else 1.6f).clip(RoundedCornerShape(24.dp)).background(Color.Black),
                contentAlignment = Alignment.Center,
            ) {
                if (camOk) {
                    CameraScanner(gate, repeat, onCamera = { camera = it }) { r -> deliver(r) }
                    ScanFrame(active = scan == null)
                    Row(Modifier.align(Alignment.TopEnd).padding(8.dp)) {
                        if (camera?.cameraInfo?.hasFlashUnit() == true) IconButton(onClick = {
                            torch = !torch; camera?.cameraControl?.enableTorch(torch)
                        }) { Icon(if (torch) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff, tr("Senter", "Torch"), tint = Color.White) }
                    }
                    if (scan != null) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)).clickable {
                        scan = null; repeat.resumedAt = android.os.SystemClock.elapsedRealtime(); gate.set(false)
                    }, contentAlignment = Alignment.Center) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Refresh, null, tint = Color.White)
                            Spacer(Modifier.width(6.dp))
                            Text(tr("Ketuk untuk memindai lagi", "Tap to scan again"), color = Color.White)
                        }
                    }
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                        Icon(Icons.Rounded.CameraAlt, null, tint = Color.White, modifier = Modifier.size(40.dp))
                        Spacer(Modifier.size(8.dp))
                        Text(tr("Izin kamera diperlukan untuk memindai.", "Camera permission is needed to scan."), color = Color.White)
                        Spacer(Modifier.size(8.dp))
                        Button(onClick = {
                            perm.launch(Manifest.permission.CAMERA)
                            // Bila sudah ditolak permanen, dialog tidak muncul → arahkan ke Info aplikasi.
                            if (!granted()) Handler(Looper.getMainLooper()).postDelayed({
                                if (!granted()) runCatching {
                                    ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")))
                                }
                            }, 1500)
                        }) { Text(tr("Izinkan kamera", "Allow camera")) }
                    }
                }
            }
        }
        if (camOk && scan == null) item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Zoom", "Zoom"), style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(44.dp))
                Slider(zoom, { zoom = it; camera?.cameraControl?.setLinearZoom(it) }, Modifier.weight(1f))
            }
        }
        item {
            OutlinedButton(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                enabled = !busyImg, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.Image, null); Spacer(Modifier.width(6.dp))
                Text(if (busyImg) tr("Membaca gambar…", "Reading image…") else tr("Pindai dari gambar / screenshot", "Scan from image / screenshot"))
            }
        }
        scan?.let { s -> item { ResultCard(s) } }
        if (scan == null) item {
            Hint(tr("Arahkan kamera ke QR Code atau barcode. Semua diproses di HP — tidak ada yang dikirim ke internet. Tautan tidak dibuka otomatis; PY-Droid memeriksanya dulu.",
                "Point the camera at a QR code or barcode. Everything is processed on the phone — nothing is sent online. Links are never opened automatically; PY-Droid checks them first."))
        }
    }
}

@Composable
private fun ScanFrame(active: Boolean) {
    val c = if (active) Color.White else Color.White.copy(alpha = 0.3f)
    Canvas(Modifier.fillMaxSize().padding(48.dp)) {
        val s = minOf(size.width, size.height)
        val l = (size.width - s) / 2; val t = (size.height - s) / 2
        val k = s * 0.16f; val w = 4.dp.toPx()
        fun corner(x: Float, y: Float, dx: Float, dy: Float) {
            drawLine(c, Offset(x, y), Offset(x + dx * k, y), w, StrokeCap.Round)
            drawLine(c, Offset(x, y), Offset(x, y + dy * k), w, StrokeCap.Round)
        }
        corner(l, t, 1f, 1f); corner(l + s, t, -1f, 1f); corner(l, t + s, 1f, -1f); corner(l + s, t + s, -1f, -1f)
    }
}

@Composable
private fun CameraScanner(gate: AtomicBoolean, repeat: RepeatGuard, onCamera: (Camera?) -> Unit, onResult: (Scan) -> Unit) {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val cb by rememberUpdatedState(onResult)
    val camCb by rememberUpdatedState(onCamera)
    val previewView = remember {
        PreviewView(ctx).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    DisposableEffect(owner) {
        val exec = Executors.newSingleThreadExecutor()
        val main = Handler(Looper.getMainLooper())
        val future = ProcessCameraProvider.getInstance(ctx)
        var provider: ProcessCameraProvider? = null
        var disposed = false
        future.addListener({
            if (disposed) return@addListener
            val pr = runCatching { future.get() }.getOrNull() ?: return@addListener
            provider = pr
            val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
            val analysis = ImageAnalysis.Builder()
                .setResolutionSelector(
                    ResolutionSelector.Builder().setResolutionStrategy(
                        ResolutionStrategy(Size(1280, 720), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER),
                    ).build(),
                )
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
            val reader = QrCore.newReader()
            var n = 0
            analysis.setAnalyzer(exec) { img ->
                try {
                    if (!gate.get()) {
                        val pl = img.planes[0]
                        val buf = pl.buffer
                        val data = ByteArray(buf.remaining()).also { buf.get(it) }
                        val r = QrCore.decodeFrame(reader, data, img.width, img.height, pl.rowStride, n++ % 3)
                        val again = r != null && r.text == repeat.last &&
                            android.os.SystemClock.elapsedRealtime() - repeat.resumedAt < 2_500
                        if (r != null && !r.text.isNullOrBlank() && !again && gate.compareAndSet(false, true)) {
                            repeat.last = r.text
                            val s = Scan(r.text, r.barcodeFormat)
                            main.post { cb(s) }
                        }
                    }
                } catch (_: Throwable) {
                } finally {
                    img.close()
                }
            }
            runCatching {
                pr.unbindAll()
                camCb(pr.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis))
            }.onFailure {
                Toast.makeText(ctx, tr("Kamera tidak bisa dibuka", "Camera could not be opened"), Toast.LENGTH_LONG).show()
            }
        }, ContextCompat.getMainExecutor(ctx))
        onDispose {
            disposed = true
            runCatching { provider?.unbindAll() }
            camCb(null)
            exec.shutdown()
        }
    }
    AndroidView({ previewView }, Modifier.fillMaxSize())
}

// =================== HASIL ===================
private fun copy(ctx: Context, text: String, sensitive: Boolean = false) {
    val cm = ctx.getSystemService(ClipboardManager::class.java)
    val clip = ClipData.newPlainText("PY-Droid", text)
    if (sensitive && Build.VERSION.SDK_INT >= 33) clip.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
    cm.setPrimaryClip(clip)
    if (Build.VERSION.SDK_INT < 33) Toast.makeText(ctx, tr("Disalin", "Copied"), Toast.LENGTH_SHORT).show()
}

private fun shareText(ctx: Context, text: String) = runCatching {
    ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null))
}

private fun launch(ctx: Context, i: Intent) {
    runCatching { ctx.startActivity(i) }.onFailure {
        Toast.makeText(ctx, tr("Tidak ada aplikasi yang bisa membukanya", "No app can open this"), Toast.LENGTH_SHORT).show()
    }
}

private fun connectWifi(ctx: Context, w: WifiParsedResult) {
    val enc = (w.networkEncryption ?: "").uppercase()
    val pass = w.password ?: ""
    val ok = Build.VERSION.SDK_INT >= 30 && runCatching {
        val b = WifiNetworkSuggestion.Builder().setSsid(w.ssid)
        when {
            enc == "" || enc == "NOPASS" -> Unit
            enc == "SAE" || enc == "WPA3" -> b.setWpa3Passphrase(pass)
            enc.startsWith("WPA") -> b.setWpa2Passphrase(pass)
            else -> error("unsupported")
        }
        if (w.isHidden) b.setIsHiddenSsid(true)
        ctx.startActivity(
            Intent(Settings.ACTION_WIFI_ADD_NETWORKS)
                .putParcelableArrayListExtra(Settings.EXTRA_WIFI_NETWORK_LIST, arrayListOf(b.build())),
        )
    }.isSuccess
    if (!ok) {
        if (pass.isNotEmpty()) copy(ctx, pass, sensitive = true)
        Toast.makeText(ctx, tr("Sandi disalin. Pilih \"${w.ssid}\" lalu tempel sandinya.", "Password copied. Pick \"${w.ssid}\" and paste it."), Toast.LENGTH_LONG).show()
        launch(ctx, Intent(Settings.Panel.ACTION_WIFI))
    }
}

@Composable
private fun ResultCard(s: Scan) {
    val ctx = LocalContext.current
    val parsed = remember(s) { runCatching { s.parsed }.getOrNull() }
    val qris = remember(s) { runCatching { QrCore.parseQris(s.text) }.getOrNull() }
    var confirmUrl by remember { mutableStateOf<String?>(null) }

    SectionCard(
        if (qris != null) (if (qris.isQris) "QRIS" else tr("Kode pembayaran", "Payment code")) else when (parsed) {
            is URIParsedResult -> tr("Tautan", "Link")
            is WifiParsedResult -> "Wi-Fi"
            is AddressBookParsedResult -> tr("Kontak", "Contact")
            is TelParsedResult -> tr("Nomor telepon", "Phone number")
            is SMSParsedResult -> "SMS"
            is EmailAddressParsedResult -> "Email"
            is GeoParsedResult -> tr("Lokasi", "Location")
            is ProductParsedResult, is ISBNParsedResult -> tr("Kode produk", "Product code")
            else -> tr("Teks", "Text")
        },
        Icons.Rounded.QrCodeScanner,
        trailing = { Text(QrCore.formatName(s.format), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) },
    ) {
        @Composable
        fun Actions(content: @Composable () -> Unit) =
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }

        if (qris != null) QrisBlock(qris, s.text) else when (parsed) {
            is URIParsedResult -> {
                val url = parsed.uri
                val chk = remember(url) { QrCore.checkUrl(url) }
                if (chk.host.isNotEmpty()) Text(chk.host, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(url, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, maxLines = 6, overflow = TextOverflow.Ellipsis)
                if (chk.warnings.isEmpty()) Text(tr("✓ Tidak ditemukan tanda mencurigakan. Tetap periksa nama situsnya.", "✓ No suspicious signs found. Still check the site name."),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                chk.warnings.forEach { w ->
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(Icons.Rounded.Warning, null, tint = Warn, modifier = Modifier.size(16.dp).padding(top = 2.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(w, style = MaterialTheme.typography.bodySmall, color = Warn)
                    }
                }
                Actions {
                    if (chk.safeScheme) Button(onClick = {
                        if (chk.warnings.isEmpty()) launch(ctx, Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE))
                        else confirmUrl = url
                    }) { Text(tr("Buka", "Open")) }
                    FilledTonalButton(onClick = { copy(ctx, url) }) { Text(tr("Salin", "Copy")) }
                    OutlinedButton(onClick = { shareText(ctx, url) }) { Text(tr("Bagikan", "Share")) }
                }
            }
            is WifiParsedResult -> {
                var show by remember { mutableStateOf(false) }
                InfoLine(tr("Nama jaringan", "Network"), parsed.ssid ?: "–")
                InfoLine(tr("Keamanan", "Security"), when ((parsed.networkEncryption ?: "").uppercase()) {
                    "", "NOPASS" -> tr("Terbuka (tanpa sandi)", "Open (no password)")
                    else -> parsed.networkEncryption
                } + if (parsed.isHidden) tr(" · tersembunyi", " · hidden") else "")
                if (!parsed.password.isNullOrEmpty()) Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Sandi", "Password"), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(110.dp))
                    Text(if (show) parsed.password else "•".repeat(parsed.password.length.coerceAtMost(12)),
                        fontFamily = FontFamily.Monospace, modifier = Modifier.weight(1f))
                    IconButton(onClick = { show = !show }) { Icon(if (show) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, null) }
                }
                Actions {
                    Button(onClick = { connectWifi(ctx, parsed) }) { Text(tr("Sambungkan", "Connect")) }
                    if (!parsed.password.isNullOrEmpty()) FilledTonalButton(onClick = { copy(ctx, parsed.password, sensitive = true) }) { Text(tr("Salin sandi", "Copy password")) }
                }
            }
            is AddressBookParsedResult -> {
                parsed.names?.firstOrNull()?.let { InfoLine(tr("Nama", "Name"), it) }
                parsed.org?.let { InfoLine(tr("Organisasi", "Organization"), it) }
                parsed.title?.let { InfoLine(tr("Jabatan", "Title"), it) }
                parsed.phoneNumbers?.forEach { InfoLine(tr("Telepon", "Phone"), it) }
                parsed.emails?.forEach { InfoLine("Email", it) }
                parsed.getURLs()?.forEach { InfoLine("Web", it) }
                parsed.addresses?.forEach { InfoLine(tr("Alamat", "Address"), it) }
                Actions {
                    Button(onClick = {
                        launch(ctx, Intent(ContactsContract.Intents.Insert.ACTION).apply {
                            type = ContactsContract.RawContacts.CONTENT_TYPE
                            parsed.names?.firstOrNull()?.let { putExtra(ContactsContract.Intents.Insert.NAME, it) }
                            parsed.phoneNumbers?.getOrNull(0)?.let { putExtra(ContactsContract.Intents.Insert.PHONE, it) }
                            parsed.phoneNumbers?.getOrNull(1)?.let { putExtra(ContactsContract.Intents.Insert.SECONDARY_PHONE, it) }
                            parsed.emails?.getOrNull(0)?.let { putExtra(ContactsContract.Intents.Insert.EMAIL, it) }
                            parsed.org?.let { putExtra(ContactsContract.Intents.Insert.COMPANY, it) }
                            parsed.title?.let { putExtra(ContactsContract.Intents.Insert.JOB_TITLE, it) }
                            parsed.note?.let { putExtra(ContactsContract.Intents.Insert.NOTES, it) }
                        })
                    }) { Text(tr("Simpan kontak", "Save contact")) }
                    FilledTonalButton(onClick = { copy(ctx, parsed.displayResult) }) { Text(tr("Salin", "Copy")) }
                }
            }
            is TelParsedResult -> {
                Text(parsed.number, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Actions {
                    Button(onClick = { launch(ctx, Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(parsed.number)))) }) { Text(tr("Panggil", "Call")) }
                    FilledTonalButton(onClick = { copy(ctx, parsed.number) }) { Text(tr("Salin", "Copy")) }
                }
            }
            is SMSParsedResult -> {
                InfoLine(tr("Ke", "To"), parsed.numbers?.joinToString() ?: "–")
                parsed.body?.let { InfoLine(tr("Pesan", "Message"), it) }
                Actions {
                    Button(onClick = {
                        launch(ctx, Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + (parsed.numbers?.joinToString(",") ?: "")))
                            .putExtra("sms_body", parsed.body ?: ""))
                    }) { Text(tr("Tulis SMS", "Write SMS")) }
                    FilledTonalButton(onClick = { copy(ctx, parsed.displayResult) }) { Text(tr("Salin", "Copy")) }
                }
            }
            is EmailAddressParsedResult -> {
                InfoLine(tr("Ke", "To"), parsed.tos?.joinToString() ?: "–")
                parsed.subject?.let { InfoLine(tr("Subjek", "Subject"), it) }
                parsed.body?.let { InfoLine(tr("Isi", "Body"), it) }
                Actions {
                    Button(onClick = {
                        launch(ctx, Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).apply {
                            putExtra(Intent.EXTRA_EMAIL, parsed.tos ?: emptyArray())
                            parsed.subject?.let { putExtra(Intent.EXTRA_SUBJECT, it) }
                            parsed.body?.let { putExtra(Intent.EXTRA_TEXT, it) }
                        })
                    }) { Text(tr("Tulis email", "Write email")) }
                    FilledTonalButton(onClick = { copy(ctx, parsed.tos?.joinToString() ?: "") }) { Text(tr("Salin", "Copy")) }
                }
            }
            is GeoParsedResult -> {
                InfoLine(tr("Koordinat", "Coordinates"), "${parsed.latitude}, ${parsed.longitude}")
                Actions {
                    Button(onClick = { launch(ctx, Intent(Intent.ACTION_VIEW, Uri.parse("geo:${parsed.latitude},${parsed.longitude}?q=${parsed.latitude},${parsed.longitude}"))) }) {
                        Text(tr("Buka peta", "Open map"))
                    }
                    FilledTonalButton(onClick = { copy(ctx, "${parsed.latitude}, ${parsed.longitude}") }) { Text(tr("Salin", "Copy")) }
                }
            }
            else -> {
                val code = (parsed as? ProductParsedResult)?.productID ?: (parsed as? ISBNParsedResult)?.isbn
                Text(code ?: s.text, style = if (code != null) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
                    fontFamily = if (code != null) FontFamily.Monospace else FontFamily.Default, fontWeight = if (code != null) FontWeight.Bold else null,
                    maxLines = 20, overflow = TextOverflow.Ellipsis)
                Actions {
                    FilledTonalButton(onClick = { copy(ctx, s.text) }) { Icon(Icons.Rounded.ContentCopy, null); Spacer(Modifier.width(4.dp)); Text(tr("Salin", "Copy")) }
                    OutlinedButton(onClick = { shareText(ctx, s.text) }) { Text(tr("Bagikan", "Share")) }
                    OutlinedButton(onClick = { launch(ctx, Intent(Intent.ACTION_WEB_SEARCH).putExtra(android.app.SearchManager.QUERY, s.text)) }) {
                        Text(tr("Cari di web", "Web search"))
                    }
                }
            }
        }
    }

    confirmUrl?.let { url ->
        AlertDialog(
            onDismissRequest = { confirmUrl = null },
            icon = { Icon(Icons.Rounded.Warning, null, tint = Warn) },
            title = { Text(tr("Tetap buka tautan ini?", "Open this link anyway?")) },
            text = { Text(tr("Ada tanda yang perlu diwaspadai. Jangan memasukkan sandi, PIN, atau OTP di situs yang tidak Anda kenal.\n\n$url",
                "There are warning signs. Don't enter passwords, PINs or OTPs on a site you don't recognise.\n\n$url")) },
            confirmButton = {
                TextButton(onClick = { confirmUrl = null; launch(ctx, Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE)) }) {
                    Text(tr("Tetap buka", "Open anyway"), color = Danger)
                }
            },
            dismissButton = { TextButton(onClick = { confirmUrl = null }) { Text(tr("Batal", "Cancel")) } },
        )
    }
}

@Composable
private fun QrisBlock(q: QrCore.Qris, raw: String) {
    val ctx = LocalContext.current
    Text(q.merchant ?: tr("(nama penerima tidak tercantum)", "(no merchant name)"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    q.city?.let { InfoLine(tr("Kota", "City"), it + (q.postal?.let { p -> " $p" } ?: "")) }
    q.nmid?.let { InfoLine("NMID", it) }
    q.criteria?.let { InfoLine(tr("Jenis usaha", "Business"), it) }
    if (q.providers.isNotEmpty()) InfoLine(tr("Penyedia", "Provider"), q.providers.joinToString())
    InfoLine(tr("Nominal", "Amount"), q.amount ?: tr("Diisi saat membayar", "Entered when paying"))
    InfoLine(tr("Jenis QR", "QR type"), if (q.dynamic) tr("Dinamis (sekali bayar)", "Dynamic (single payment)") else tr("Statis (bisa dipakai berulang)", "Static (reusable)"))
    q.tip?.let { InfoLine("Tip", it) }
    q.bill?.let { InfoLine(tr("No. tagihan", "Bill no."), it) }
    when (q.crcOk) {
        true -> Text(tr("✓ Kode utuh (checksum cocok)", "✓ Code intact (checksum OK)"), style = MaterialTheme.typography.bodySmall, color = id.periyadi.pydroid.ui.theme.Good)
        false -> Row(verticalAlignment = Alignment.Top) {
            Icon(Icons.Rounded.Warning, null, tint = Danger, modifier = Modifier.size(16.dp).padding(top = 2.dp))
            Spacer(Modifier.width(6.dp))
            Text(tr("Checksum tidak cocok — kode rusak atau telah diubah. Jangan dipakai membayar.", "Checksum mismatch — code is damaged or altered. Don't pay with it."),
                style = MaterialTheme.typography.bodySmall, color = Danger)
        }
        null -> Unit
    }
    Hint(tr("PY-Droid tidak memproses pembayaran. Untuk membayar, pindai dengan aplikasi e-wallet / m-banking, atau simpan gambar QR ini lalu pilih \"unggah QR dari galeri\" di aplikasi pembayaran. Pastikan nama penerima di aplikasi pembayaran sama dengan di atas.",
        "PY-Droid does not process payments. To pay, scan with your e-wallet / banking app, or save this QR image and use \"upload QR from gallery\" in that app. Make sure the payee name there matches the one above."))
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = {
            val ok = runCatching {
                QrCore.saveToGallery(ctx, QrCore.generate(raw), "QRIS-" + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date()))
            }.getOrDefault(false)
            Toast.makeText(ctx, if (ok) tr("Disimpan di Gambar/PY-Droid", "Saved to Pictures/PY-Droid") else tr("Gagal menyimpan", "Save failed"), Toast.LENGTH_SHORT).show()
        }) { Icon(Icons.Rounded.Save, null); Spacer(Modifier.width(4.dp)); Text(tr("Simpan gambar QR", "Save QR image")) }
        FilledTonalButton(onClick = {
            runCatching {
                val f = QrCore.shareFile(ctx, QrCore.generate(raw))
                val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
                ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("image/png")
                    .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null))
            }
        }) { Icon(Icons.Rounded.Share, null); Spacer(Modifier.width(4.dp)); Text(tr("Bagikan gambar", "Share image")) }
        OutlinedButton(onClick = { copy(ctx, raw) }) { Text(tr("Salin kode", "Copy code")) }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(110.dp), style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
    }
}

// =================== BUAT QR ===================
@Composable
private fun CreateTab() {
    val ctx = LocalContext.current
    var kind by rememberSaveable { mutableIntStateOf(0) }
    var text by rememberSaveable { mutableStateOf("") }
    var ssid by rememberSaveable { mutableStateOf("") }
    var pass by rememberSaveable { mutableStateOf("") }
    var sec by rememberSaveable { mutableStateOf("WPA") }
    var hidden by rememberSaveable { mutableStateOf(false) }
    var showPass by remember { mutableStateOf(false) }

    val payload = if (kind == 0) text.trim() else if (ssid.isBlank()) "" else QrCore.wifiPayload(ssid, pass, sec, hidden)
    val qr by produceState<Pair<Bitmap?, Boolean>>(null to false, payload) {
        if (payload.isEmpty()) { value = null to false; return@produceState }
        delay(250)
        value = withContext(Dispatchers.Default) {
            runCatching { QrCore.generate(payload) }.fold({ Pair<Bitmap?, Boolean>(it, false) }, { Pair<Bitmap?, Boolean>(null, true) })
        }
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            SectionCard(tr("Isi QR", "QR content"), Icons.Rounded.QrCode2) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(kind == 0, { kind = 0 }, label = { Text(tr("Teks / tautan", "Text / link")) })
                    FilterChip(kind == 1, { kind = 1 }, label = { Text("Wi-Fi") })
                }
                if (kind == 0) {
                    OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), label = { Text(tr("Teks atau alamat web", "Text or web address")) },
                        minLines = 2, maxLines = 6, shape = RoundedCornerShape(14.dp))
                } else {
                    OutlinedTextField(ssid, { ssid = it }, Modifier.fillMaxWidth(), singleLine = true,
                        label = { Text(tr("Nama Wi-Fi (SSID)", "Wi-Fi name (SSID)")) }, shape = RoundedCornerShape(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(sec == "WPA", { sec = "WPA" }, label = { Text("WPA/WPA2/WPA3") })
                        FilterChip(sec == "WEP", { sec = "WEP" }, label = { Text("WEP") })
                        FilterChip(sec == "nopass", { sec = "nopass" }, label = { Text(tr("Tanpa sandi", "Open")) })
                    }
                    if (sec != "nopass") OutlinedTextField(pass, { pass = it }, Modifier.fillMaxWidth(), singleLine = true,
                        label = { Text(tr("Sandi", "Password")) }, shape = RoundedCornerShape(14.dp),
                        visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        trailingIcon = { IconButton(onClick = { showPass = !showPass }) { Icon(if (showPass) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, null) } })
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(tr("Jaringan tersembunyi", "Hidden network"), modifier = Modifier.weight(1f))
                        Switch(hidden, { hidden = it })
                    }
                }
            }
        }
        item {
            val (bmp, tooLong) = qr
            when {
                tooLong -> Text(tr("Isi terlalu panjang untuk satu QR Code.", "Content is too long for one QR code."), color = Danger)
                bmp != null -> Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.widthIn(max = 320.dp).fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(20.dp)).background(Color.White).padding(10.dp)) {
                        Image(bmp.asImageBitmap(), tr("QR Code", "QR code"), Modifier.fillMaxSize())
                    }
                    if (kind == 1) Hint(tr("Orang lain cukup memindai QR ini dengan kamera untuk tersambung ke Wi-Fi Anda.", "Others just scan this with their camera to join your Wi-Fi."))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            runCatching {
                                val f = QrCore.shareFile(ctx, bmp)
                                val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
                                ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("image/png")
                                    .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null))
                            }
                        }) { Icon(Icons.Rounded.Share, null); Spacer(Modifier.width(4.dp)); Text(tr("Bagikan", "Share")) }
                        FilledTonalButton(onClick = {
                            val name = "QR-" + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
                            val ok = runCatching { QrCore.saveToGallery(ctx, bmp, name) }.getOrDefault(false)
                            Toast.makeText(ctx, if (ok) tr("Disimpan di Gambar/PY-Droid", "Saved to Pictures/PY-Droid") else tr("Gagal menyimpan", "Save failed"), Toast.LENGTH_SHORT).show()
                        }) { Icon(Icons.Rounded.Save, null); Spacer(Modifier.width(4.dp)); Text(tr("Simpan", "Save")) }
                    }
                }
                else -> Hint(tr("QR Code muncul di sini begitu isi diketik.", "The QR code appears here as you type."))
            }
        }
    }
}

// =================== RIWAYAT ===================
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HistoryTab() {
    val ctx = LocalContext.current
    val list by QrHistory.items.collectAsStateWithLifecycle()
    val p by AppSettings.prefs.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf<QrEntry?>(null) }
    var askClear by remember { mutableStateOf(false) }
    val fmt = remember { SimpleDateFormat("d MMM yyyy HH:mm", Locale.getDefault()) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(tr("Simpan riwayat pindaian", "Save scan history"), fontWeight = FontWeight.SemiBold)
                    Text(tr("Hanya di HP ini, maks. 100 entri.", "On this phone only, max 100 entries."),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(p.qrSaveHistory, { on -> AppSettings.update(ctx) { it.copy(qrSaveHistory = on) } })
            }
        }
        if (list.isEmpty()) item { Hint(tr("Belum ada riwayat.", "No history yet.")) }
        else item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("${list.size} pindaian", "${list.size} scans"), style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                TextButton(onClick = { askClear = true }) { Text(tr("Hapus semua", "Clear all"), color = Danger) }
            }
        }
        items(list, key = { it.time.toString() + it.text.hashCode() }) { e ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainer)
                    .clickable { open = e }.padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(e.text, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                    Text("${e.format} · ${fmt.format(Date(e.time))}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { QrHistory.remove(ctx, e) }) { Icon(Icons.Rounded.Close, tr("Hapus", "Delete"), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
    }

    open?.let { e ->
        ModalBottomSheet(onDismissRequest = { open = null }) {
            val fmtEnum = BarcodeFormat.values().firstOrNull { QrCore.formatName(it) == e.format } ?: BarcodeFormat.QR_CODE
            Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp)) { ResultCard(Scan(e.text, fmtEnum)) }
        }
    }
    if (askClear) AlertDialog(
        onDismissRequest = { askClear = false },
        icon = { Icon(Icons.Rounded.Delete, null) },
        title = { Text(tr("Hapus semua riwayat?", "Clear all history?")) },
        confirmButton = { TextButton(onClick = { QrHistory.clear(ctx); askClear = false }) { Text(tr("Hapus", "Delete"), color = Danger) } },
        dismissButton = { TextButton(onClick = { askClear = false }) { Text(tr("Batal", "Cancel")) } },
    )
}

/** Mencegah kode yang sama terbaca ulang seketika setelah "pindai lagi". */
private class RepeatGuard {
    @Volatile var last: String? = null
    @Volatile var resumedAt: Long = 0L
}
