package id.periyadi.pydroid.tools

import id.periyadi.pydroid.ui.components.StatGrid
import id.periyadi.pydroid.ui.components.Stat
import id.periyadi.pydroid.ui.components.DetailHero
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.periyadi.pydroid.ui.components.Hint
import id.periyadi.pydroid.ui.components.SectionCard
import id.periyadi.pydroid.ui.theme.Danger
import id.periyadi.pydroid.util.ago
import id.periyadi.pydroid.util.tr

private fun portName(p: Int) = when (p) {
    80 -> "HTTP"; 443 -> "HTTPS"; 22 -> "SSH"; 445 -> "SMB"; 139 -> "NetBIOS"; 554 -> "RTSP"; 8080 -> "HTTP-alt"
    8008, 8009 -> "Cast"; 9100 -> "Print"; 631 -> "IPP"; 62078 -> "iOS"; 5555 -> "ADB"; 53 -> "DNS"; 21 -> "FTP"
    23 -> "Telnet"; 3389 -> "RDP"; 5000 -> "UPnP/NAS"; 1900 -> "UPnP"; else -> "$p"
}

@Composable
fun LanScreen() {
    val ctx = LocalContext.current
    val s by LanScan.state.collectAsStateWithLifecycle()

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (s.finishedAt > 0 || s.running) item {
            DetailHero(
                value = "${s.hosts.size}", unit = tr("perangkat", "devices"),
                title = if (s.running) tr("memindai…", "scanning…") else tr("terdeteksi", "detected"),
                line = s.subnet,
                progress = if (s.running) s.progress else null,
            )
        }
        item {
            SectionCard(tr("Perangkat di jaringan ini", "Devices on this network"), Icons.Rounded.Lan) {
                s.subnet?.let { Text(tr("Jaringan: $it", "Network: $it"), style = MaterialTheme.typography.bodyMedium) }
                if (s.running) {
                    LinearProgressIndicator(progress = { s.progress }, modifier = Modifier.fillMaxWidth())
                    Hint(tr("Memindai… ${s.hosts.size} perangkat ditemukan", "Scanning… ${s.hosts.size} devices found"))
                    Button(onClick = { LanScan.stop() }, colors = ButtonDefaults.buttonColors(containerColor = Danger)) { Text(tr("Hentikan", "Stop")) }
                } else {
                    if (s.finishedAt > 0) Hint(tr("${s.hosts.size} perangkat · dipindai ${ago(s.finishedAt)}", "${s.hosts.size} devices · scanned ${ago(s.finishedAt)}"))
                    Button(onClick = { LanScan.start(ctx) }) { Text(if (s.finishedAt > 0) tr("Pindai ulang", "Scan again") else tr("Mulai pindai", "Start scan")) }
                }
                s.error?.let { Text(it, color = Danger) }
                Hint(tr("Memeriksa 254 alamat (±30 detik). Perangkat dihitung hanya bila membalas ping atau punya layanan terbuka. Perangkat yang sedang tidur/hemat daya bisa tidak muncul. Android menyembunyikan alamat MAC, jadi jenis perangkat ditebak dari nama & layanan.",
                    "Checks 254 addresses (~30 s). A device counts only if it answers ping or has an open service. Sleeping/power-saving devices may not show. Android hides MAC addresses, so device types are guessed from names & services."))
            }
        }
        if (s.finishedAt > 0) item { BlockCard(s.hosts.firstOrNull { it.isGateway }) { h -> open(ctx, h) } }
        items(s.hosts, key = { it.ip }) { h -> HostRow(h) { open(ctx, h) } }
    }
}

private fun open(ctx: android.content.Context, h: LanHost) {
    val url = when {
        443 in h.ports -> "https://${h.ip}"
        80 in h.ports -> "http://${h.ip}"
        8080 in h.ports -> "http://${h.ip}:8080"
        h.isGateway -> "http://${h.ip}"
        else -> null
    } ?: return
    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

@Composable
private fun BlockCard(gw: LanHost?, onOpen: (LanHost) -> Unit) {
    SectionCard(tr("Blokir perangkat asing", "Block unknown devices"), Icons.Rounded.Block) {
        Text(
            tr("Android tidak mengizinkan aplikasi memutus perangkat lain dari Wi-Fi — hanya router yang bisa. Cara yang berhasil:",
                "Android doesn't let apps disconnect other devices from Wi-Fi — only the router can. What works:"),
            style = MaterialTheme.typography.bodySmall,
        )
        Text(
            tr("1. Buka panel router → menu WLAN / Wi-Fi → Access Control / MAC Filter / Daftar Hitam, lalu blokir perangkat yang tidak dikenal (lihat daftar \"Connected devices\" di router untuk alamat MAC-nya).\n" +
                "2. Cara tercepat menendang semua penumpang: ganti kata sandi Wi-Fi (WPA2/WPA3), lalu sambungkan ulang perangkat Anda sendiri.\n" +
                "3. Matikan WPS di router agar tidak bisa dibobol lewat tombol/PIN.",
                "1. Open the router panel → WLAN / Wi-Fi → Access Control / MAC Filter / Blacklist and block unknown devices (check the router's \"Connected devices\" list for their MAC).\n" +
                    "2. Fastest way to kick everyone out: change the Wi-Fi password (WPA2/WPA3), then reconnect your own devices.\n" +
                    "3. Turn off WPS on the router so it can't be cracked via button/PIN."),
            style = MaterialTheme.typography.bodySmall,
        )
        if (gw != null) Button(onClick = { onOpen(gw) }) { Text(tr("Buka panel router (${gw.ip})", "Open router panel (${gw.ip})")) }
        Hint(tr("Login router IndiHome biasanya tertera di stiker bawah modem.", "Router login is usually printed on the sticker under the modem."))
    }
}

@Composable
private fun HostRow(h: LanHost, onOpen: () -> Unit) {
    val hasWeb = 80 in h.ports || 443 in h.ports || 8080 in h.ports || h.isGateway
    SectionCard(
        h.upnp?.substringBefore(" · ")?.ifBlank { null } ?: h.name ?: h.ip,
        when {
            h.isSelf -> Icons.Rounded.PhoneAndroid
            h.isGateway -> Icons.Rounded.Router
            else -> Icons.Rounded.Devices
        },
        modifier = if (hasWeb && !h.isSelf) Modifier.clickable(onClick = onOpen) else Modifier,
        trailing = { h.latencyMs?.let { Text("$it ms", style = MaterialTheme.typography.labelMedium, fontFamily = FontFamily.Monospace) } },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(h.ip, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.width(10.dp))
            Text(h.kind(), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
        }
        val extra = listOfNotNull(
            h.name?.takeIf { it != h.ip && !h.isSelf },
            h.upnp?.substringAfter(" · ", "")?.ifBlank { null },
        )
        if (extra.isNotEmpty()) Text(extra.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (h.ports.isNotEmpty()) Text(
            tr("Layanan: ", "Services: ") + h.ports.joinToString("  ") { portName(it) },
            style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace,
        )
        if (hasWeb && !h.isSelf) Hint(tr("Ketuk untuk membuka panel web", "Tap to open its web panel"))
    }
}
