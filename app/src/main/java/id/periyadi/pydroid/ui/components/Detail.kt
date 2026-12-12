package id.periyadi.pydroid.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.periyadi.pydroid.ui.theme.Good
import id.periyadi.pydroid.ui.theme.Grotesk
import id.periyadi.pydroid.ui.theme.Warn

/** Panel dasar gaya baru (sudut 24, bingkai tipis). */
@Composable
fun Panel(modifier: Modifier = Modifier, radius: Int = 24, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(radius.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), RoundedCornerShape(radius.dp))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

/**
 * Kepala layar detail: angka utama besar + artinya.
 * [progress] 0..1 menggambar bilah; [marker] 0..1 menandai batas (mis. batas isi 80%).
 */
@Composable
fun DetailHero(
    value: String,
    unit: String,
    title: String? = null,
    line: String? = null,
    color: Color = MaterialTheme.colorScheme.primary,
    progress: Float? = null,
    marker: Float? = null,
    scaleLabels: Triple<String, String, String>? = null,
    extra: (@Composable ColumnScope.() -> Unit)? = null,
) {
    Panel(radius = 28) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, fontFamily = Grotesk, fontWeight = FontWeight.Bold, fontSize = 60.sp, lineHeight = 60.sp, maxLines = 1)
            Text(
                unit, fontFamily = Grotesk, fontWeight = FontWeight.SemiBold, fontSize = 24.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp), maxLines = 1,
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (title != null) Text(title, color = color, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                if (line != null) Text(line, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
        }
        if (progress != null) {
            BoxWithConstraints(
                Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(7.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(progress.coerceIn(0f, 1f)).clip(RoundedCornerShape(7.dp)).background(color))
                if (marker != null) {
                    Box(Modifier.offset(x = maxWidth * marker.coerceIn(0f, 1f)).width(2.dp).fillMaxHeight().background(Warn))
                }
            }
            if (scaleLabels != null) {
                Row {
                    Text(scaleLabels.first, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                    Text(scaleLabels.second, style = MaterialTheme.typography.labelSmall, color = Warn, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    Text(scaleLabels.third, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.End)
                }
            }
        }
        extra?.invoke(this)
    }
}

data class Stat(val label: String, val value: String, val sub: String? = null, val subColor: Color? = null)

/** Kotak ringkas 2 kolom. */
@Composable
fun StatGrid(stats: List<Stat>) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        stats.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { st ->
                    Column(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(20.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .border(BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), RoundedCornerShape(20.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(st.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(st.value, fontFamily = Grotesk, fontWeight = FontWeight.Bold, fontSize = 22.sp, maxLines = 1)
                        if (st.sub != null) Text(st.sub, style = MaterialTheme.typography.bodySmall, color = st.subColor ?: MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

/** Pilihan rentang (mis. 24 jam / 7 hari). */
@Composable
fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainerLowest).padding(3.dp),
    ) {
        options.forEachIndexed { i, o ->
            val sel = i == selected
            Box(
                Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (sel) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent)
                    .clickable { onSelect(i) }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
            ) {
                Text(
                    o, style = MaterialTheme.typography.labelLarge,
                    color = if (sel) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Kartu tips berwarna di bagian bawah layar detail. */
@Composable
fun TipCard(text: String, color: Color = Good) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(color.copy(alpha = 0.12f)).padding(16.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(Icons.Rounded.Lightbulb, null, tint = color, modifier = Modifier.padding(top = 1.dp))
        Spacer(Modifier.width(12.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}
