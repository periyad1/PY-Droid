package id.periyadi.pydroid.tools

import id.periyadi.pydroid.ui.components.StatGrid
import id.periyadi.pydroid.ui.components.Stat
import id.periyadi.pydroid.ui.components.DetailHero
import id.periyadi.pydroid.util.tr
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.util.LruCache
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.periyadi.pydroid.ui.components.Hint
import id.periyadi.pydroid.ui.components.InfoRow
import id.periyadi.pydroid.ui.components.SectionCard
import id.periyadi.pydroid.ui.theme.Danger
import id.periyadi.pydroid.util.ago
import id.periyadi.pydroid.util.bytes
import id.periyadi.pydroid.util.date
import id.periyadi.pydroid.util.duration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class Sort(private val idL: String, private val enL: String) { NAME("Nama", "Name"), SIZE("Ukuran", "Size"), DATA("Data internet", "Data usage"), SCREEN("Waktu layar", "Screen time"), LAST("Terakhir dipakai", "Last used"), UPDATED("Diperbarui", "Updated"); val label: String get() = tr(idL, enL) }

private object IconCache {
    val cache = LruCache<String, ImageBitmap>(400)
}

@Composable
internal fun AppIcon(pkg: String, size: Int = 40) {
    val ctx = LocalContext.current
    val bmp by produceState<ImageBitmap?>(IconCache.cache.get(pkg), pkg) {
        if (value == null) {
            value = withContext(Dispatchers.IO) {
                try {
                    ctx.packageManager.getApplicationIcon(pkg).toBitmap(96, 96).asImageBitmap().also { IconCache.cache.put(pkg, it) }
                } catch (_: Throwable) {
                    null
                }
            }
        }
    }
    val b = bmp
    if (b != null) Image(b, null, Modifier.size(size.dp).clip(RoundedCornerShape(10.dp)))
    else Icon(Icons.Rounded.Android, null, Modifier.size(size.dp))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppManagerScreen() {
    val ctx = LocalContext.current
    val apps by AppRepo.apps.collectAsStateWithLifecycle()
    val loading by AppRepo.loading.collectAsStateWithLifecycle()
    var usage by remember { mutableStateOf(AppRepo.hasUsageAccess(ctx)) }
    var query by remember { mutableStateOf("") }
    var showSystem by remember { mutableStateOf(false) }
    var sort by remember { mutableStateOf(Sort.NAME) }
    var open by remember { mutableStateOf<AppItem?>(null) }

    LaunchedEffect(Unit) { if (apps.isEmpty()) AppRepo.load(ctx) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val now = AppRepo.hasUsageAccess(ctx)
        if (now != usage) {
            usage = now
            AppRepo.load(ctx)
        } else {
            AppRepo.prune(ctx)
            AppRepo.refreshOnResume(ctx, open?.pkg)
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { AppRepo.onPause() }

    val shown = remember(apps, query, showSystem, sort) {
        apps.asSequence()
            .filter { showSystem || !it.system }
            .filter { query.isBlank() || it.label.contains(query, true) || it.pkg.contains(query, true) }
            .let { s ->
                when (sort) {
                    Sort.NAME -> s.sortedBy { it.label.lowercase() }
                    Sort.SIZE -> s.sortedByDescending { it.totalBytes ?: -1 }
                    Sort.DATA -> s.sortedByDescending { it.dataUsage ?: -1 }
                    Sort.SCREEN -> s.sortedByDescending { it.fgTimeMs ?: -1 }
                    Sort.LAST -> s.sortedByDescending { it.lastUsed ?: -1 }
                    Sort.UPDATED -> s.sortedByDescending { it.updated }
                }
            }.toList()
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            val user = apps.count { !it.system }
            val total = apps.filter { !it.system }.mapNotNull { it.totalBytes }.sum()
            DetailHero(
                value = "$user", unit = tr("aplikasi", "apps"),
                title = tr("terpasang oleh Anda", "installed by you"),
                line = if (total > 0) tr("Total ${total.bytes()} · ${apps.size - user} aplikasi sistem", "Total ${total.bytes()} · ${apps.size - user} system apps")
                else tr("${apps.size - user} aplikasi sistem", "${apps.size - user} system apps"),
            )
        }
        if (!usage) item {
            SectionCard(tr("Aktifkan akses penggunaan", "Enable usage access"), Icons.Rounded.QueryStats) {
                Text(tr("Agar ukuran aplikasi, pemakaian data internet, dan waktu layar bisa ditampilkan, izinkan PY-Droid di menu \"Akses data penggunaan\".", "To show app sizes, data usage and screen time, allow PY-Droid under \"Usage data access\"."))
                Button(onClick = {
                    try {
                        ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.parse("package:${ctx.packageName}")))
                    } catch (_: Throwable) {
                        ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                    }
                }) { Text(tr("Buka pengaturan", "Open settings")) }
            }
        }
        item {
            OutlinedTextField(
                value = query, onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                placeholder = { Text(tr("Cari aplikasi atau nama paket", "Search apps or package names")) },
                shape = RoundedCornerShape(16.dp),
            )
        }
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(showSystem, { showSystem = !showSystem }, label = { Text(tr("Tampilkan sistem", "Show system")) })
                Sort.entries.forEach { s ->
                    FilterChip(sort == s, { sort = s }, label = { Text(s.label) })
                }
            }
        }
        item {
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            Hint(tr("${shown.size} aplikasi", "${shown.size} apps") + if (usage) tr(" · data & waktu layar: ${AppRepo.WINDOW_DAYS} hari terakhir", " · data & screen time: last ${AppRepo.WINDOW_DAYS} days") else "")
        }
        items(shown, key = { it.pkg }) { a ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { open = a }
                    .padding(vertical = 6.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppIcon(a.pkg)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(a.label, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        subtitle(a, sort),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                a.totalBytes?.let {
                    Text(it.bytes(), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(start = 8.dp))
                }
            }
        }
    }

    open?.let { a ->
        ModalBottomSheet(onDismissRequest = { open = null }) {
            val live = apps.firstOrNull { it.pkg == a.pkg } ?: a
            AppDetail(ctx, live) { open = null }
        }
    }
}

private fun subtitle(a: AppItem, sort: Sort): String = when (sort) {
    Sort.DATA -> tr("Data: ${a.dataUsage?.bytes() ?: "–"}  (Wi-Fi ${a.wifiBytes?.bytes() ?: "–"} · Seluler ${a.mobileBytes?.bytes() ?: "–"})", "Data: ${a.dataUsage?.bytes() ?: "–"}  (Wi-Fi ${a.wifiBytes?.bytes() ?: "–"} · Mobile ${a.mobileBytes?.bytes() ?: "–"})")
    Sort.SCREEN -> tr("Waktu layar: ${a.fgTimeMs?.let { duration(it) } ?: "–"}", "Screen time: ${a.fgTimeMs?.let { duration(it) } ?: "–"}")
    Sort.LAST -> tr("Terakhir dipakai: ${a.lastUsed?.let { ago(it) } ?: "–"}", "Last used: ${a.lastUsed?.let { ago(it) } ?: "–"}")
    Sort.UPDATED -> tr("Diperbarui ${ago(a.updated)} · v${a.versionName ?: a.versionCode}", "Updated ${ago(a.updated)} · v${a.versionName ?: a.versionCode}")
    else -> "${a.pkg} · v${a.versionName ?: a.versionCode}"
}

@Composable
private fun AppDetail(ctx: Context, a: AppItem, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var exporting by remember { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 16.dp)
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppIcon(a.pkg, 52)
            Spacer(Modifier.width(14.dp))
            Column {
                Text(a.label, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Text(a.pkg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        HorizontalDivider()
        InfoRow(tr("Versi", "Version"), "${a.versionName ?: "–"} (${a.versionCode})")
        InfoRow("Target / min SDK", "${a.targetSdk} / ${a.minSdk}")
        InfoRow(tr("Jenis", "Type"), (if (a.system) tr("Sistem", "System") else tr("Pengguna", "User")) + if (!a.enabled) tr(" · nonaktif", " · disabled") else "")
        a.installer?.let { InfoRow(tr("Dipasang lewat", "Installed via"), installerName(it)) }
        InfoRow(tr("Dipasang", "Installed"), date(a.installed))
        InfoRow(tr("Diperbarui", "Updated"), date(a.updated))
        if (a.appBytes != null) {
            InfoRow(tr("Aplikasi", "App"), a.appBytes.bytes())
            InfoRow("Data", (a.dataBytes ?: 0).bytes())
            InfoRow("Cache", (a.cacheBytes ?: 0).bytes())
            InfoRow("Total", (a.totalBytes ?: 0).bytes())
        }
        if (a.dataUsage != null) {
            InfoRow(tr("Data Wi-Fi (${AppRepo.WINDOW_DAYS} hr)", "Wi-Fi data (${AppRepo.WINDOW_DAYS} d)"), (a.wifiBytes ?: 0).bytes())
            InfoRow(tr("Data seluler (${AppRepo.WINDOW_DAYS} hr)", "Mobile data (${AppRepo.WINDOW_DAYS} d)"), (a.mobileBytes ?: 0).bytes())
        }
        a.fgTimeMs?.let { InfoRow(tr("Waktu layar (${AppRepo.WINDOW_DAYS} hr)", "Screen time (${AppRepo.WINDOW_DAYS} d)"), duration(it)) }
        a.lastUsed?.let { InfoRow(tr("Terakhir dipakai", "Last used"), ago(it)) }
        if (a.splitDirs.isNotEmpty()) InfoRow("Split APK", tr("${a.splitDirs.size + 1} bagian", "${a.splitDirs.size + 1} parts"))

        Spacer(Modifier.size(4.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val launch = remember(a.pkg) { ctx.packageManager.getLaunchIntentForPackage(a.pkg) }
            if (launch != null) FilledTonalButton(onClick = { ctx.startActivity(launch); onClose() }) {
                Icon(Icons.Rounded.PlayArrow, null); Spacer(Modifier.width(4.dp)); Text(tr("Buka", "Open"))
            }
            FilledTonalButton(onClick = {
                AppRepo.markTouched(a.pkg)
                ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${a.pkg}")))
            }) { Icon(Icons.Rounded.Info, null); Spacer(Modifier.width(4.dp)); Text("Info app") }
            OutlinedButton(enabled = !exporting, onClick = {
                exporting = true
                scope.launch {
                    val msg = withContext(Dispatchers.IO) {
                        try {
                            tr("Disimpan ke ", "Saved to ") + AppRepo.exportApk(ctx, a)
                        } catch (e: Throwable) {
                            tr("Gagal ekspor: ${e.message}", "Export failed: ${e.message}")
                        }
                    }
                    exporting = false
                    Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
                }
            }) { Icon(Icons.Rounded.Download, null); Spacer(Modifier.width(4.dp)); Text(if (exporting) tr("Menyimpan…", "Saving…") else tr("Ekspor APK", "Export APK")) }
            if (!a.system) OutlinedButton(onClick = {
                ctx.startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${a.pkg}")))
                onClose()
            }) { Icon(Icons.Rounded.Delete, null, tint = Danger); Spacer(Modifier.width(4.dp)); Text(tr("Copot", "Uninstall"), color = Danger) }
        }
        Box(Modifier.size(4.dp))
    }
}

private fun installerName(p: String): String = when (p) {
    "com.android.vending" -> "Google Play Store"
    "com.sec.android.app.samsungapps" -> "Galaxy Store"
    "com.google.android.packageinstaller", "com.android.packageinstaller", "com.samsung.android.packageinstaller" -> tr("Pemasang paket (sideload)", "Package installer (sideload)")
    "com.android.shell" -> "ADB"
    else -> p
}
