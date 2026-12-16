package id.periyadi.pydroid

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.SpaceDashboard
import androidx.compose.material3.FilterChip
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import id.periyadi.pydroid.ui.screens.HomeScreen
import id.periyadi.pydroid.battery.BatteryScreen
import id.periyadi.pydroid.battery.BatteryService
import id.periyadi.pydroid.tools.LanScreen
import id.periyadi.pydroid.tools.PermScreen
import id.periyadi.pydroid.tools.RamScreen
import id.periyadi.pydroid.widget.WidgetUpdater
import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.remember
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp
import id.periyadi.pydroid.util.CrashLog
import android.graphics.Color as AColor
import androidx.activity.SystemBarStyle
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.periyadi.pydroid.data.AppSettings
import id.periyadi.pydroid.data.Prefs
import id.periyadi.pydroid.ui.screens.AboutScreen
import id.periyadi.pydroid.ui.screens.UpdateDialog
import id.periyadi.pydroid.ui.screens.SettingsScreen
import id.periyadi.pydroid.ui.theme.isDark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import id.periyadi.pydroid.util.tr
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import id.periyadi.pydroid.data.LiveMetrics
import id.periyadi.pydroid.data.Sampler
import id.periyadi.pydroid.tools.AppManagerScreen
import id.periyadi.pydroid.tools.CleanerScreen
import id.periyadi.pydroid.tools.PingScreen
import id.periyadi.pydroid.tools.ApkDialog
import id.periyadi.pydroid.tools.WifiScreen
import id.periyadi.pydroid.tools.FileManagerScreen
import id.periyadi.pydroid.tools.SpeedTestScreen
import id.periyadi.pydroid.ui.screens.DashboardScreen
import id.periyadi.pydroid.ui.screens.InfoScreen
import id.periyadi.pydroid.ui.screens.NetworkScreen
import id.periyadi.pydroid.ui.screens.ToolsScreen
import id.periyadi.pydroid.ui.theme.PYTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Permintaan navigasi dari layar mana pun ke sebuah Tool. */
object Nav {
    val request = kotlinx.coroutines.flow.MutableStateFlow<Tool?>(null)
    /** Pindah tab dari layar lain (indeks Tab.entries). */
    val tab = kotlinx.coroutines.flow.MutableStateFlow<Int?>(null)
    /** Tab Monitor: tampilkan bagian Jaringan. */
    val monitorNet = kotlinx.coroutines.flow.MutableStateFlow(false)
}

enum class Tab(private val idL: String, private val enL: String, val icon: ImageVector) {
    HOME("Beranda", "Home", Icons.Rounded.SpaceDashboard),
    TOOLS("Tools", "Tools", Icons.Rounded.Build),
    MONITOR("Monitor", "Monitor", Icons.Rounded.MonitorHeart),
    INFO("Perangkat", "Device", Icons.Rounded.PhoneAndroid);

    val label: String get() = tr(idL, enL)
}

enum class Tool(private val idL: String, private val enL: String) {
    CLEANER("Pembersih & Analisis File", "Cleaner & File Analysis"),
    APPS("Manajer Aplikasi", "App Manager"),
    SPEED("Speed Test", "Speed Test"),
    PING("Ping & DNS", "Ping & DNS"),
    WIFI("Wi-Fi Analyzer", "Wi-Fi Analyzer"),
    FILES("File Manager", "File Manager"),
    BATTERY("Riwayat Baterai", "Battery History"),
    LAN("Pemindai Jaringan", "Network Scanner"),
    PERMS("Audit Izin Aplikasi", "App Permission Audit"),
    RAM("RAM & Aplikasi Aktif", "RAM & Active Apps"),
    PYHIDE("PY-Hide", "PY-Hide"),
    THERMAL("Penjaga Suhu", "Thermal Guard"),
    QR("Pemindai & Pembuat QR", "QR Scanner & Maker"),
    SETTINGS("Pengaturan", "Settings"),
    ABOUT("Tentang PY-Droid", "About PY-Droid");

    val title: String get() = tr(idL, enL)
}

class MainActivity : androidx.fragment.app.FragmentActivity() {
    companion object {
        /** Notifikasi dapat membuka alat tertentu (mis. Penjaga Suhu). Hanya nama Tool yang dikenal yang diterima. */
        const val EXTRA_TOOL = "id.periyadi.pydroid.OPEN_TOOL"
    }

    private fun openToolFrom(i: android.content.Intent?) {
        val name = i?.getStringExtra(EXTRA_TOOL) ?: return
        Tool.entries.firstOrNull { it.name == name }?.let { Nav.request.value = it }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        openToolFrom(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CrashLog.install(this)
        id.periyadi.pydroid.hide.Vault.wipeTemp(this)
        AppSettings.init(this)
        if (BatteryService.needed(this) && !BatteryService.running.value) runCatching { BatteryService.start(this) }
        openToolFrom(intent)
        enableEdgeToEdge()
        val sampler = Sampler(this)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (isActive) {
                    LiveMetrics.tick(sampler)
                    runCatching { WidgetUpdater.maybeUpdate(this@MainActivity, LiveMetrics.state.value.snapshot) }
                    delay(1000)
                }
            }
        }
        setContent {
            val prefs by AppSettings.prefs.collectAsStateWithLifecycle()
            PYTheme(prefs) {
                val dark = isDark(prefs)
                LaunchedEffect(dark) {
                    val t = AColor.TRANSPARENT
                    enableEdgeToEdge(
                        statusBarStyle = if (dark) SystemBarStyle.dark(t) else SystemBarStyle.light(t, t),
                        navigationBarStyle = if (dark) SystemBarStyle.dark(t) else SystemBarStyle.light(t, t),
                    )
                }
                AppBackground(prefs, dark)
                // Ganti bahasa/aksen → susun ulang seluruh UI agar semua teks & warna ikut berubah
                key(prefs.lang, prefs.accent) { AppRoot() }
                CrashDialog()
                UpdateDialog()
                ApkDialog()
            }
        }
    }
}

@Composable
private fun AppBackground(p: Prefs, dark: Boolean) {
    val ctx = LocalContext.current
    val base = if (dark) Color(0xFF0E1116) else Color(0xFFF3F5F8)
    val bmp by produceState<ImageBitmap?>(null, p.bgVersion) {
        value = if (p.hasBackground) withContext(Dispatchers.IO) { AppSettings.loadBackground(ctx)?.asImageBitmap() } else null
    }
    Box(Modifier.fillMaxSize().background(base)) {
        val b = bmp
        if (b != null) {
            Image(
                b, null,
                modifier = Modifier.fillMaxSize().then(if (p.bgBlur) Modifier.blur(20.dp) else Modifier),
                contentScale = ContentScale.Crop,
            )
            Box(Modifier.fillMaxSize().background(base.copy(alpha = p.bgDim)))
        }
    }
}

@Composable
private fun CrashDialog() {
    val ctx = LocalContext.current
    var log by remember { mutableStateOf(CrashLog.read(ctx)) }
    val text = log ?: return
    AlertDialog(
        onDismissRequest = { CrashLog.clear(ctx); log = null },
        title = { Text(tr("PY-Droid sempat tertutup", "PY-Droid closed unexpectedly")) },
        text = {
            Column {
                Text(tr("Salin laporan ini dan kirim ke pengembang agar bisa diperbaiki.", "Copy this report and send it to the developer so it can be fixed."))
                Text(
                    text, fontFamily = FontFamily.Monospace, fontSize = 10.sp,
                    modifier = Modifier.padding(top = 8.dp).heightIn(max = 320.dp).verticalScroll(rememberScrollState()),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                ctx.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("PY-Droid crash", text))
                Toast.makeText(ctx, tr("Laporan disalin", "Report copied"), Toast.LENGTH_SHORT).show()
                CrashLog.clear(ctx); log = null
            }) { Text(tr("Salin & tutup", "Copy & close")) }
        },
        dismissButton = { TextButton(onClick = { CrashLog.clear(ctx); log = null }) { Text(tr("Tutup", "Close")) } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppRoot() {
    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    var tool by rememberSaveable { mutableStateOf<Tool?>(null) }

    // Riwayat halaman: gesek kembali mengikuti jejak (tab/alat) yang dibuka sebelumnya
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val history = remember { mutableStateListOf<Pair<Tab, Tool?>>() }
    var lastBackAt by remember { mutableStateOf(0L) }
    fun go(newTab: Tab, newTool: Tool?) {
        if (newTab == tab && newTool == tool) return
        history.add(tab to tool)
        if (history.size > 30) history.removeAt(0)
        tab = newTab; tool = newTool
    }
    fun back() {
        if (history.isNotEmpty()) {
            val (t, tl) = history.removeAt(history.lastIndex)
            tab = t; tool = tl
        } else if (tool != null || tab != Tab.HOME) {
            tab = Tab.HOME; tool = null
        } else {
            // Di Beranda tanpa riwayat: tekan kembali dua kali untuk keluar
            val now = System.currentTimeMillis()
            if (now - lastBackAt < 2_000) (ctx as? android.app.Activity)?.finish()
            else {
                lastBackAt = now
                android.widget.Toast.makeText(ctx, tr("Gesek kembali sekali lagi untuk keluar", "Go back once more to exit"), android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }
    BackHandler(enabled = true) { back() }
    val navReq by Nav.request.collectAsStateWithLifecycle()
    LaunchedEffect(navReq) { navReq?.let { go(tab, it); Nav.request.value = null } }
    val tabReq by Nav.tab.collectAsStateWithLifecycle()
    LaunchedEffect(tabReq) { tabReq?.let { go(Tab.entries[it], null); Nav.tab.value = null } }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            if (tool != null || tab != Tab.HOME) TopAppBar(
                title = { Text(tool?.title ?: tab.label, style = MaterialTheme.typography.headlineSmall) },
                navigationIcon = {
                    if (tool != null) {
                        IconButton(onClick = { back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, tr("Kembali", "Back")) }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    scrolledContainerColor = Color.Transparent,
                ),
            ) else Spacer(Modifier.statusBarsPadding())
        },
        bottomBar = { if (tool == null) FloatingNav(tab) { go(it, null) } },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when (tool) {
                Tool.CLEANER -> CleanerScreen()
                Tool.APPS -> AppManagerScreen()
                Tool.SPEED -> SpeedTestScreen()
                Tool.PING -> PingScreen()
                Tool.WIFI -> WifiScreen()
                Tool.FILES -> FileManagerScreen()
                Tool.BATTERY -> BatteryScreen()
                Tool.LAN -> LanScreen()
                Tool.PERMS -> PermScreen()
                Tool.RAM -> RamScreen()
                Tool.PYHIDE -> id.periyadi.pydroid.hide.PyHideScreen()
                Tool.THERMAL -> id.periyadi.pydroid.thermal.ThermalScreen()
                Tool.QR -> id.periyadi.pydroid.tools.QrScreen()
                Tool.SETTINGS -> SettingsScreen()
                Tool.ABOUT -> AboutScreen()
                null -> when (tab) {
                    Tab.HOME -> HomeScreen()
                    Tab.TOOLS -> ToolsScreen(onOpen = { go(tab, it) })
                    Tab.MONITOR -> MonitorScreen()
                    Tab.INFO -> InfoScreen()
                }
            }
        }
    }
}

/** Navigasi bawah mengambang (desain baru). */
@Composable
private fun FloatingNav(current: Tab, onSelect: (Tab) -> Unit) {
    Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 10.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(68.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .border(BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), RoundedCornerShape(24.dp)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Tab.entries.forEach { t ->
                val sel = t == current
                val color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable { onSelect(t) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box(
                        Modifier
                            .size(width = 52.dp, height = 30.dp)
                            .clip(RoundedCornerShape(15.dp))
                            .background(if (sel) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else Color.Transparent),
                        contentAlignment = Alignment.Center,
                    ) { Icon(t.icon, t.label, tint = color, modifier = Modifier.size(22.dp)) }
                    Text(t.label, color = color, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

/** Tab Monitor: detail sistem (CPU, memori, baterai, suhu) atau jaringan. */
@Composable
private fun MonitorScreen() {
    val net by Nav.monitorNet.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(!net, { Nav.monitorNet.value = false }, label = { Text(tr("Sistem", "System")) })
            FilterChip(net, { Nav.monitorNet.value = true }, label = { Text(tr("Jaringan", "Network")) })
        }
        Box(Modifier.weight(1f)) { if (net) NetworkScreen() else DashboardScreen() }
    }
}
