package id.periyadi.pydroid.tools

import id.periyadi.pydroid.ui.components.StatGrid
import id.periyadi.pydroid.ui.components.Stat
import id.periyadi.pydroid.ui.components.DetailHero
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import id.periyadi.pydroid.data.ActiveApp
import id.periyadi.pydroid.data.ActiveApps
import id.periyadi.pydroid.data.RamCleaner
import id.periyadi.pydroid.data.MemBreakdown
import id.periyadi.pydroid.data.MemInfo
import id.periyadi.pydroid.ui.components.Dot
import id.periyadi.pydroid.ui.components.Hint
import id.periyadi.pydroid.ui.components.InfoRow
import id.periyadi.pydroid.ui.components.SectionCard
import id.periyadi.pydroid.ui.components.StackedBar
import id.periyadi.pydroid.ui.theme.Accent
import id.periyadi.pydroid.ui.theme.Good
import id.periyadi.pydroid.ui.theme.Violet
import id.periyadi.pydroid.ui.theme.Warn
import id.periyadi.pydroid.util.ago
import id.periyadi.pydroid.util.bytes
import id.periyadi.pydroid.util.duration
import id.periyadi.pydroid.util.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun RamScreen() {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    var usage by remember { mutableStateOf(AppRepo.hasUsageAccess(ctx)) }
    var showSystem by rememberSaveable { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { usage = AppRepo.hasUsageAccess(ctx); tick++ }
    LaunchedEffect(Unit) { while (true) { delay(5000); tick++ } }

    val mem by produceState<MemBreakdown?>(null, tick) { value = withContext(Dispatchers.IO) { MemInfo.read() } }
    val apps by produceState<List<ActiveApp>?>(null, tick, usage) {
        value = if (usage) withContext(Dispatchers.IO) { runCatching { ActiveApps.read(ctx) }.getOrNull() } else null
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            val m = mem
            val live = id.periyadi.pydroid.data.LiveMetrics.state.value.snapshot
            val avail = m?.let { it.free + it.cache } ?: live?.ramAvail ?: 0L
            val total = m?.total ?: live?.ramTotal ?: 1L
            val txt = avail.bytes()
            DetailHero(
                value = txt.substringBefore(' '), unit = txt.substringAfter(' '),
                title = tr("tersedia", "available"),
                line = tr("dari ${total.bytes()} · termasuk cache", "of ${total.bytes()} · incl. cache"),
                progress = 1f - avail.toFloat() / total,
                color = (avail.toFloat() / total).let { f -> if (f < 0.12f) id.periyadi.pydroid.ui.theme.Danger else if (f < 0.25f) id.periyadi.pydroid.ui.theme.Warn else id.periyadi.pydroid.ui.theme.Good },
            )
        }
        apps?.let { list ->
            item {
                StatGrid(
                    listOf(
                        Stat(tr("Di latar", "In background"), "${list.count { it.serviceSince != null }}", tr("aplikasi dengan layanan aktif", "apps with a running service")),
                        Stat(tr("Baru dipakai", "Recently used"), "${list.count { it.serviceSince == null }}", tr("dalam 1 jam terakhir", "in the last hour")),
                        Stat(tr("Perlu ditinjau", "To review"), "${list.count { it.advice() != null }}", tr("lama di latar, jarang dibuka", "long in background, rarely opened"), if (list.any { it.advice() != null }) Warn else Good),
                        Stat("RAM Plus", mem?.takeIf { it.swapTotal > 0 }?.swapUsed?.bytes() ?: "–", mem?.takeIf { it.swapTotal > 0 }?.let { tr("dari ${it.swapTotal.bytes()}", "of ${it.swapTotal.bytes()}") }),
                    ),
                )
            }
        }
        item { MemCard(mem) }
        item {
            SectionCard(tr("Bersihkan RAM", "Clear RAM"), Icons.Rounded.Memory) {
                val cleaner = remember { RamCleaner.detect(ctx) }
                if (cleaner != null && !cleaner.devOnly) {
                    Text(
                        tr("Sejak Android 14, hanya aplikasi sistem yang bisa menutup aplikasi lain. Pembersih bawaan HP Anda (${cleaner.name}) bisa benar-benar menutup aplikasi latar dan menampilkan RAM per aplikasi.",
                            "Since Android 14 only system apps can close other apps. Your phone's built-in cleaner (${cleaner.name}) can really close background apps and shows RAM per app."),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Button(onClick = {
                        if (!RamCleaner.open(ctx, cleaner)) Toast.makeText(ctx, tr("${cleaner.name} tidak bisa dibuka", "Couldn't open ${cleaner.name}"), Toast.LENGTH_SHORT).show()
                    }) { Text(tr("Buka ${cleaner.name}", "Open ${cleaner.name}")) }
                } else {
                    Text(
                        tr("HP ini tidak punya pembersih RAM bawaan (umum di Pixel, Motorola, Nokia). Android mengatur RAM sendiri, jadi menutup aplikasi jarang membuat HP lebih cepat. Untuk aplikasi yang boros: geser dari layar Terbaru, atau ketuk \"Paksa berhenti\" pada daftar aplikasi aktif di bawah.",
                            "This phone has no built-in RAM cleaner (common on Pixel, Motorola, Nokia). Android manages RAM itself, so closing apps rarely makes the phone faster. For heavy apps: swipe them away in Recents, or tap \"Force stop\" in the active apps list below."),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (cleaner != null) {
                        OutlinedButton(onClick = {
                            if (!RamCleaner.open(ctx, cleaner)) Toast.makeText(ctx, tr("Aktifkan Opsi pengembang dulu", "Enable Developer options first"), Toast.LENGTH_LONG).show()
                        }) { Text(tr("Lihat Layanan aktif", "View running services")) }
                        Hint(tr("Ada di Opsi pengembang. Belum aktif? Setelan → Tentang ponsel → ketuk \"Nomor build\" 7 kali.",
                            "Part of Developer options. Not enabled? Settings → About phone → tap \"Build number\" 7 times."))
                    }
                }
            }
        }
        if (!usage) item {
            SectionCard(tr("Aplikasi aktif — perlu izin", "Active apps — permission needed"), Icons.Rounded.QueryStats) {
                Text(tr("Untuk melihat aplikasi yang berjalan di latar, izinkan PY-Droid di \"Akses data penggunaan\".",
                    "To see apps running in the background, allow PY-Droid under \"Usage data access\"."))
                Button(onClick = {
                    runCatching { ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.parse("package:${ctx.packageName}"))) }
                        .onFailure { ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
                }) { Text(tr("Buka pengaturan", "Open settings")) }
                Hint(tr("Sakelar abu-abu (\"Controlled by restricted setting\")? Buka Info aplikasi PY-Droid → ⋮ → Izinkan setelan terbatas, lalu coba lagi.",
                    "Switch greyed out (\"Controlled by restricted setting\")? Open PY-Droid's App info → ⋮ → Allow restricted settings, then try again."))
                OutlinedButton(onClick = {
                    ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")))
                }) { Text(tr("Info aplikasi PY-Droid", "PY-Droid app info")) }
            }
        }
        val list = apps
        if (usage) {
            val shown = list.orEmpty().filter { showSystem || !it.system }
            item {
                SectionCard(tr("Aplikasi aktif", "Active apps"), Icons.Rounded.Apps) {
                    if (list == null) Hint(tr("Membaca…", "Reading…"))
                    else {
                        val bg = shown.count { it.serviceSince != null }
                        Text(
                            tr("$bg berjalan di latar · ${shown.size - bg} baru dipakai (1 jam terakhir)",
                                "$bg running in background · ${shown.size - bg} recently used (last hour)"),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        FilterChip(showSystem, { showSystem = !showSystem }, label = { Text(tr("Tampilkan sistem", "Show system")) })
                        Hint(tr("Angka MB per aplikasi hanya tersedia untuk aplikasi sistem (lihat pembersih bawaan HP). Di sini ditampilkan siapa yang aktif & berapa lama.",
                            "Per-app MB is only available to system apps (see the phone's built-in cleaner). Here you see who is active & for how long."))
                    }
                }
            }
            items(shown, key = { it.pkg }) { a -> ActiveRow(a) }
        }
    }
}

@Composable
private fun MemCard(m: MemBreakdown?) {
    SectionCard(tr("Rincian RAM", "RAM breakdown"), Icons.Rounded.Memory) {
        if (m == null) {
            Hint(tr("Sistem HP ini tidak mengizinkan rincian memori dibaca aplikasi.",
                "This phone's system doesn't let apps read the memory breakdown."))
            return@SectionCard
        }
        val parts = listOf(
            Triple(tr("Aplikasi & proses aktif", "Apps & running processes"), m.apps, Accent),
            Triple(tr("Cache (dilepas otomatis bila perlu)", "Cache (released automatically when needed)"), m.cache, Good),
            Triple(tr("Sistem & kernel", "System & kernel"), m.kernel, Violet),
            Triple(tr("Grafis, driver & cadangan perangkat keras", "Graphics, drivers & hardware reserved"), m.other, Warn),
            Triple(tr("Kosong", "Free"), m.free, Color(0xFF6B7380)),
        )
        StackedBar(parts.map { it.second.toFloat() / m.total to it.third })
        parts.forEach { (label, v, c) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Dot(c, 8.dp); Spacer(Modifier.width(8.dp))
                Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                Text(v.bytes(), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
            }
        }
        InfoRow(tr("Tersedia sebenarnya (kosong + cache)", "Actually available (free + cache)"), (m.free + m.cache).bytes())
        if (m.swapTotal > 0) InfoRow(tr("RAM Plus / terkompresi", "RAM Plus / compressed"), "${m.swapUsed.bytes()} / ${m.swapTotal.bytes()}")
        Hint(tr("RAM \"terpakai\" yang tinggi itu normal: Android menyimpan aplikasi & cache di RAM agar cepat dibuka, lalu melepasnya sendiri saat dibutuhkan.",
            "High \"used\" RAM is normal: Android keeps apps & cache in RAM so they open fast, and frees it by itself when needed."))
    }
}

@Composable
private fun ActiveRow(a: ActiveApp) {
    val ctx = LocalContext.current
    SectionCard(a.label, null, trailing = { AppIcon(a.pkg, 32) }) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            if (a.serviceSince != null) Meta(tr("Di latar", "In background"), duration(a.backgroundMs), Warn)
            a.lastUsed?.let { Meta(tr("Terakhir dibuka", "Last opened"), ago(it), null) }
            Meta(tr("Layar hari ini", "Screen today"), duration(a.screenTodayMs), null)
        }
        a.advice()?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Warn) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = {
                ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${a.pkg}")))
                Toast.makeText(ctx, tr("Ketuk \"Paksa berhenti\" di bawah", "Tap \"Force stop\" at the bottom"), Toast.LENGTH_SHORT).show()
            }) { Text(tr("Paksa berhenti", "Force stop")) }
            OutlinedButton(onClick = {
                ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${a.pkg}")))
                Toast.makeText(ctx, tr("Buka Baterai → pilih \"Dibatasi\"", "Open Battery → choose \"Restricted\""), Toast.LENGTH_LONG).show()
            }) { Text(tr("Batasi di latar", "Restrict background")) }
        }
        Text(a.pkg, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Meta(label: String, value: String, color: Color?) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = color ?: MaterialTheme.colorScheme.onSurface)
    }
}

