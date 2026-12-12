package id.periyadi.pydroid.tools

import id.periyadi.pydroid.util.tr
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.periyadi.pydroid.ui.components.Hint
import id.periyadi.pydroid.ui.components.InfoRow
import id.periyadi.pydroid.ui.components.SectionCard
import id.periyadi.pydroid.ui.components.Sparkline
import id.periyadi.pydroid.ui.theme.Accent
import id.periyadi.pydroid.ui.theme.Danger
import id.periyadi.pydroid.ui.theme.Good
import id.periyadi.pydroid.ui.theme.Violet
import id.periyadi.pydroid.ui.theme.Warn
import id.periyadi.pydroid.util.dateTime
import id.periyadi.pydroid.util.f1
import id.periyadi.pydroid.util.mbps
import java.util.Locale
import kotlin.math.ln
import kotlin.math.sqrt

/** Skala logaritmik untuk jarum: 0–1000 Mbps. */
private fun gaugeFrac(mbps: Double): Float = (ln(1 + mbps) / ln(1001.0)).toFloat().coerceIn(0f, 1f)

@Composable
fun SpeedTestScreen() {
    val s by SpeedTest.state.collectAsStateWithLifecycle()
    val busy = s.phase in setOf(Phase.META, Phase.PING, Phase.DOWNLOAD, Phase.UPLOAD)
    val color = if (s.phase == Phase.UPLOAD) Violet else Accent

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SectionCard(tr("Uji Kecepatan Internet", "Internet Speed Test"), Icons.Rounded.Speed) {
                val track = MaterialTheme.colorScheme.surfaceVariant
                Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.size(200.dp)) {
                        val stroke = 14.dp.toPx()
                        val arc = Size(this.size.width - stroke, this.size.height - stroke)
                        val tl = Offset(stroke / 2, stroke / 2)
                        drawArc(track, 150f, 240f, false, tl, arc, style = Stroke(stroke, cap = StrokeCap.Round))
                        val shown = if (busy) s.liveMbps else (s.downMbps ?: 0.0)
                        drawArc(color, 150f, 240f * gaugeFrac(shown), false, tl, arc, style = Stroke(stroke, cap = StrokeCap.Round))
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        val v = when {
                            busy && (s.phase == Phase.DOWNLOAD || s.phase == Phase.UPLOAD) -> s.liveMbps
                            s.phase == Phase.DONE -> s.downMbps ?: 0.0
                            else -> null
                        }
                        Text(
                            v?.let { String.format(Locale.US, if (it >= 100) "%.0f" else "%.1f", it) } ?: "–",
                            fontSize = 44.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace,
                        )
                        Text("Mbps", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(s.phase.label, color = color, style = MaterialTheme.typography.labelLarge)
                    }
                }
                if (s.live.size > 1 && busy) Sparkline(s.live, color)
                Row(Modifier.fillMaxWidth()) {
                    Metric("Ping", s.pingMs?.let { "${f1(it)} ms" }, Modifier.weight(1f))
                    Metric("Jitter", s.jitterMs?.let { "${f1(it)} ms" }, Modifier.weight(1f))
                    Metric(tr("↓ Unduh", "↓ Download"), s.downMbps?.mbps(), Modifier.weight(1f))
                    Metric(tr("↑ Unggah", "↑ Upload"), s.upMbps?.mbps(), Modifier.weight(1f))
                }
                s.server?.let { InfoRow("Server", it) }
                s.ip?.let { InfoRow(tr("IP publik", "Public IP"), it) }
                if (s.phase == Phase.ERROR) Text(tr("Gagal: ${s.error}", "Failed: ${s.error}"), color = Danger)
                if (busy) {
                    Button(onClick = { SpeedTest.stop() }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Danger)) { Text(tr("Hentikan", "Stop")) }
                } else {
                    Button(onClick = { SpeedTest.start() }, modifier = Modifier.fillMaxWidth()) { Text(if (s.phase == Phase.IDLE) tr("Mulai uji", "Start test") else tr("Uji lagi", "Test again")) }
                }
                Hint(tr("Satu kali uji memakai sekitar 50–400 MB kuota tergantung kecepatan (10 detik unduh + 10 detik unggah). Hati-hati di paket data seluler.", "One test uses roughly 50–400 MB depending on speed (10 s download + 10 s upload). Careful on mobile data."))
            }
        }
        if (s.history.isNotEmpty()) item {
            SectionCard(tr("Riwayat (sesi ini)", "History (this session)"), Icons.Rounded.History) {
                s.history.forEach { h ->
                    Column {
                        Text(dateTime(h.time), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            "↓ ${h.down?.mbps() ?: "–"}   ↑ ${h.up?.mbps() ?: "–"}   ping ${h.pingMs?.let { f1(it) } ?: "–"} ms",
                            fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Metric(label: String, value: String?, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value ?: "–", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun PingScreen() {
    val s by PingTool.state.collectAsStateWithLifecycle()
    var host by rememberSaveable { mutableStateOf("google.com") }
    var count by rememberSaveable { mutableIntStateOf(10) }
    val listState = rememberLazyListState()
    LaunchedEffect(s.lines.size) {
        if (s.lines.isNotEmpty()) listState.animateScrollToItem(listState.layoutInfo.totalItemsCount.coerceAtLeast(1) - 1)
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        state = listState,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            SectionCard("Ping & DNS", Icons.Rounded.Router) {
                OutlinedTextField(
                    value = host, onValueChange = { host = it.trim() }, singleLine = true,
                    label = { Text(tr("Host atau IP", "Host or IP")) }, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                    shape = RoundedCornerShape(14.dp),
                )
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("google.com", "1.1.1.1", "8.8.8.8", "detik.com", "github.com").forEach { h ->
                        FilterChip(host == h, { host = h }, label = { Text(h) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Jumlah:", "Count:"), style = MaterialTheme.typography.bodyMedium)
                    listOf(4, 10, 30).forEach { c -> FilterChip(count == c, { count = c }, label = { Text("$c") }) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (s.running) {
                        Button(onClick = { PingTool.stop() }, colors = ButtonDefaults.buttonColors(containerColor = Danger)) { Text(tr("Hentikan", "Stop")) }
                    } else {
                        Button(onClick = { if (host.isNotBlank()) PingTool.ping(host, count) }) { Text("Ping") }
                        FilledTonalButton(onClick = { if (host.isNotBlank()) PingTool.dns(host) }) { Text(tr("Uji DNS", "DNS test")) }
                    }
                }
            }
        }
        if (s.times.isNotEmpty()) item {
            val t = s.times
            val avg = t.average()
            val sd = sqrt(t.map { (it - avg) * (it - avg) }.average())
            val loss = if (s.sent > 0) ((s.sent - t.size).coerceAtLeast(0) * 100.0 / s.sent) else 0.0
            SectionCard(tr("Ringkasan (${s.method})", "Summary (${s.method})"), null) {
                Sparkline(t.map { it.toFloat() }, if (avg < 60) Good else if (avg < 150) Warn else Danger, fill = false)
                InfoRow(tr("Min / rata-rata / maks", "Min / avg / max"), "${f1(t.min())} / ${f1(avg)} / ${f1(t.max())} ms")
                InfoRow(tr("Simpangan (jitter)", "Deviation (jitter)"), "${f1(sd)} ms")
                InfoRow(tr("Paket hilang", "Packet loss"), "${f1(loss)}%  (${t.size}/${s.sent})", if (loss > 0) Warn else Good)
            }
        }
        if (s.lines.isNotEmpty()) item {
            SectionCard(tr("Keluaran", "Output"), Icons.Rounded.Terminal) {}
        }
        items(s.lines) { l ->
            Text(l, fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
