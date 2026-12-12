package id.periyadi.pydroid.tools

import id.periyadi.pydroid.ui.components.StatGrid
import id.periyadi.pydroid.ui.components.Stat
import id.periyadi.pydroid.ui.components.DetailHero
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.periyadi.pydroid.ui.components.Hint
import id.periyadi.pydroid.ui.components.SectionCard
import id.periyadi.pydroid.ui.theme.Danger
import id.periyadi.pydroid.ui.theme.Good
import id.periyadi.pydroid.ui.theme.Warn
import id.periyadi.pydroid.util.tr

private fun riskColor(score: Int) = when {
    score >= 9 -> Danger
    score >= 5 -> Warn
    else -> Good
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PermScreen() {
    val ctx = LocalContext.current
    val apps by PermAudit.apps.collectAsStateWithLifecycle()
    val loading by PermAudit.loading.collectAsStateWithLifecycle()
    var showSystem by rememberSaveable { mutableStateOf(false) }
    var onlySideload by rememberSaveable { mutableStateOf(false) }
    var filter by remember { mutableStateOf<PermGroup?>(null) }

    LaunchedEffect(Unit) { PermAudit.load(ctx) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { if (apps.isNotEmpty()) PermAudit.load(ctx) }

    val base = apps.filter { (showSystem || !it.system) && (!onlySideload || it.sideloaded) }
    val shown = base.filter { filter == null || filter in it.groups }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (apps.isNotEmpty()) item {
            val high = base.count { it.score >= 9 }
            DetailHero(
                value = "$high", unit = tr("aplikasi", "apps"),
                title = tr("berisiko tinggi", "high risk"),
                line = tr("dari ${base.size} aplikasi · ${base.count { it.sideloaded }} dari luar toko", "of ${base.size} apps · ${base.count { it.sideloaded }} sideloaded"),
                color = if (high > 0) Danger else Good,
            )
        }
        item {
            SectionCard(tr("Ringkasan izin berisiko", "Sensitive permission summary"), Icons.Rounded.Security) {
                if (loading && apps.isEmpty()) LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(
                    tr("${base.size} aplikasi · ${base.count { it.sideloaded }} dari luar toko resmi",
                        "${base.size} apps · ${base.count { it.sideloaded }} from outside official stores"),
                    style = MaterialTheme.typography.bodyMedium,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    PermGroup.entries.forEach { g ->
                        val n = base.count { g in it.groups }
                        if (n > 0) FilterChip(filter == g, { filter = if (filter == g) null else g }, label = { Text("${g.label} ($n)") })
                    }
                }
                Hint(tr("Ketuk kategori untuk menyaring. Aksesibilitas, admin perangkat, baca notifikasi, dan SMS adalah izin paling kuat — pastikan hanya aplikasi yang Anda percaya.",
                    "Tap a category to filter. Accessibility, device admin, notification access and SMS are the most powerful — make sure only trusted apps have them."))
            }
        }
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(onlySideload, { onlySideload = !onlySideload }, label = { Text(tr("Hanya dari luar toko", "Sideloaded only")) })
                FilterChip(showSystem, { showSystem = !showSystem }, label = { Text(tr("Tampilkan sistem", "Show system")) })
            }
        }
        items(shown, key = { it.pkg }) { a ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .clickable {
                        runCatching {
                            ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${a.pkg}")))
                        }
                    }
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(44.dp)) { AppIcon(a.pkg, 36) }
                    Column(Modifier.weight(1f)) {
                        Text(a.label, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            a.pkg + if (a.sideloaded) tr(" · dari luar toko", " · sideloaded") else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (a.sideloaded) Warn else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "${a.score}", color = riskColor(a.score), fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                if (a.groups.isEmpty()) Hint(tr("Tidak ada izin sensitif yang aktif", "No sensitive permissions granted"))
                else FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    a.groups.sortedByDescending { it.weight }.forEach { g ->
                        Text(
                            g.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (g.weight >= 4) Danger else if (g.weight >= 3) Warn else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }
        }
        if (shown.isNotEmpty()) item {
            Hint(tr("Angka = skor risiko (jumlah bobot izin). Ketuk aplikasi untuk membuka pengaturannya dan mencabut izin.",
                "Number = risk score (sum of permission weights). Tap an app to open its settings and revoke permissions."))
        }
    }
}
