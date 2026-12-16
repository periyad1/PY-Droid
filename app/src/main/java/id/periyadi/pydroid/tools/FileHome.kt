package id.periyadi.pydroid.tools

import android.os.Environment
import android.os.StatFs
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.SdCard
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.periyadi.pydroid.util.bytes
import id.periyadi.pydroid.util.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Tujuan yang bisa dibuka dari dashboard. */
sealed class HomeTarget {
    class Path(val path: String) : HomeTarget()
    class Coll(val c: MediaIndex.Coll) : HomeTarget()
    object PyHide : HomeTarget()
}

private data class Tile(val key: String, val icon: ImageVector, val color: Color, val label: String, val target: HomeTarget, val coll: MediaIndex.Coll?)

/**
 * Dashboard File Manager (seperti beranda File Commander): kartu memori dengan bilah pemakaian,
 * folder cloud, dan ubin kategori dengan jumlah & ukuran file.
 */
@Composable
fun FileHome(
    modifier: Modifier,
    vols: List<Volumes.Vol>,
    clouds: List<CloudRoot>,
    refresh: Int,
    onOpen: (HomeTarget) -> Unit,
    onCloud: (CloudRoot) -> Unit,
    onAddCloud: () -> Unit,
    onClean: () -> Unit,
) {
    val ctx = LocalContext.current
    val dl = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS).absolutePath
    val tiles = listOf(
        Tile("recent", Icons.Rounded.History, Color(0xFF4FC3F7), MediaIndex.Coll.RECENT.label, HomeTarget.Coll(MediaIndex.Coll.RECENT), null),
        Tile("hide", Icons.Rounded.Lock, Color(0xFFB39DDB), "PY-Hide", HomeTarget.PyHide, null),
        Tile("img", Icons.Rounded.Image, Color(0xFF4DB6AC), MediaIndex.Coll.IMAGES.label, HomeTarget.Coll(MediaIndex.Coll.IMAGES), MediaIndex.Coll.IMAGES),
        Tile("shot", Icons.Rounded.Screenshot, Color(0xFFFF8A80), MediaIndex.Coll.SCREENSHOTS.label, HomeTarget.Coll(MediaIndex.Coll.SCREENSHOTS), MediaIndex.Coll.SCREENSHOTS),
        Tile("video", Icons.Rounded.VideoLibrary, Color(0xFFCE93D8), MediaIndex.Coll.VIDEO.label, HomeTarget.Coll(MediaIndex.Coll.VIDEO), MediaIndex.Coll.VIDEO),
        Tile("audio", Icons.Rounded.MusicNote, Color(0xFFF48FB1), MediaIndex.Coll.AUDIO.label, HomeTarget.Coll(MediaIndex.Coll.AUDIO), MediaIndex.Coll.AUDIO),
        Tile("docs", Icons.Rounded.Description, Color(0xFF64B5F6), MediaIndex.Coll.DOCS.label, HomeTarget.Coll(MediaIndex.Coll.DOCS), MediaIndex.Coll.DOCS),
        Tile("dl", Icons.Rounded.Download, Color(0xFF4DD0E1), tr("Unduhan", "Downloads"), HomeTarget.Path(dl), null),
        Tile("arc", Icons.Rounded.FolderZip, Color(0xFFFFB74D), MediaIndex.Coll.ARCHIVES.label, HomeTarget.Coll(MediaIndex.Coll.ARCHIVES), MediaIndex.Coll.ARCHIVES),
        Tile("apk", Icons.Rounded.Android, Color(0xFFAED581), MediaIndex.Coll.APK.label, HomeTarget.Coll(MediaIndex.Coll.APK), MediaIndex.Coll.APK),
    )
    // Statistik kategori dihitung di latar
    val stats by produceState<Map<MediaIndex.Coll, MediaIndex.Stat>>(emptyMap(), refresh) {
        val m = HashMap<MediaIndex.Coll, MediaIndex.Stat>()
        for (t in tiles) {
            val c = t.coll ?: continue
            m[c] = withContext(Dispatchers.IO) { runCatching { MediaIndex.stat(ctx, c) }.getOrDefault(MediaIndex.Stat(0, 0)) }
            value = m.toMap()
        }
    }
    val dlStat by produceState<MediaIndex.Stat?>(null, refresh) {
        value = withContext(Dispatchers.IO) {
            File(dl).listFiles()?.filter { it.isFile }?.let { l -> MediaIndex.Stat(l.size, l.sumOf { it.length() }) }
        }
    }

    LazyVerticalGrid(
        GridCells.Fixed(2), modifier,
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(vols, key = { "v:" + it.path }, span = { GridItemSpan(maxLineSpan) }) { v ->
            StorageCard(v, onClick = { onOpen(HomeTarget.Path(v.path)) }, onClean = if (!v.removable) onClean else null)
        }
        items(clouds, key = { "c:" + it.tree }, span = { GridItemSpan(maxLineSpan) }) { c ->
            HomeCard(onClick = { onCloud(c) }) {
                IconBox(Icons.Rounded.Cloud, Color(0xFF81D4FA))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(c.label, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(tr("Folder cloud", "Cloud folder"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        items(tiles, key = { "t:" + it.key }) { t ->
            val st = when {
                t.coll != null -> stats[t.coll]
                t.key == "dl" -> dlStat
                else -> null
            }
            HomeCard(onClick = { onOpen(t.target) }) {
                IconBox(t.icon, t.color)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(t.label, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val sub = when {
                        st != null -> "${st.count} · ${st.bytes.bytes()}"
                        t.key == "recent" -> tr("Diubah terakhir", "Latest changes")
                        t.key == "hide" -> tr("Brankas terenkripsi", "Encrypted vault")
                        else -> "…"
                    }
                    Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
            }
        }
        item(key = "addcloud", span = { GridItemSpan(maxLineSpan) }) {
            HomeCard(onClick = onAddCloud) {
                IconBox(Icons.Rounded.Add, MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(tr("Hubungkan folder cloud", "Connect a cloud folder"), fontWeight = FontWeight.SemiBold)
                    Text(tr("Google Drive, OneDrive, dll. lewat aplikasinya", "Google Drive, OneDrive, etc. via their apps"),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun HomeCard(onClick: () -> Unit, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
private fun IconBox(icon: ImageVector, color: Color) {
    Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(color.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = color, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun StorageCard(v: Volumes.Vol, onClick: () -> Unit, onClean: (() -> Unit)?) {
    val space by produceState<Pair<Long, Long>?>(null, v.path) {
        value = withContext(Dispatchers.IO) {
            runCatching { StatFs(v.path).let { it.totalBytes to it.availableBytes } }.getOrNull()
        }
    }
    HomeCard(onClick = onClick) {
        IconBox(
            when { v.usb -> Icons.Rounded.Usb; v.removable -> Icons.Rounded.SdCard; else -> Icons.Rounded.Smartphone },
            if (v.removable) Color(0xFF64B5F6) else MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (v.removable) v.label else tr("Memori internal", "Internal storage"),
                    fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                )
                if (v.readOnly) Text(tr("  baca saja", "  read-only"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            val s = space
            val used = s?.let { it.first - it.second } ?: 0L
            val frac = s?.let { if (it.first > 0) used.toFloat() / it.first else 0f } ?: 0f
            LinearProgressIndicator(
                progress = { frac }, modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                color = when { frac >= 0.9f -> id.periyadi.pydroid.ui.theme.Danger; frac >= 0.75f -> id.periyadi.pydroid.ui.theme.Warn; else -> id.periyadi.pydroid.ui.theme.Good },
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            )
            Text(
                s?.let { tr("${used.bytes()} terpakai dari ${it.first.bytes()} · sisa ${it.second.bytes()}", "${used.bytes()} used of ${it.first.bytes()} · ${it.second.bytes()} free") }
                    ?: tr("Menghitung…", "Calculating…"),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
            )
        }
        if (onClean != null) IconButton(onClick = onClean) {
            Icon(Icons.Rounded.CleaningServices, tr("Pembersih", "Cleaner"), tint = Color(0xFFFF8A65))
        }
    }
}
