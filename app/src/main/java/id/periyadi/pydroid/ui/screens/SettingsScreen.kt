package id.periyadi.pydroid.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.periyadi.pydroid.data.AccentColor
import id.periyadi.pydroid.data.AppSettings
import id.periyadi.pydroid.data.LangMode
import id.periyadi.pydroid.data.ThemeMode
import id.periyadi.pydroid.ui.components.Hint
import id.periyadi.pydroid.ui.components.SectionCard
import id.periyadi.pydroid.util.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
fun SettingsScreen() {
    val ctx = LocalContext.current
    val p by AppSettings.prefs.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) { AppSettings.setBackground(ctx, uri) }
            if (!ok) Toast.makeText(ctx, tr("Gambar tidak bisa dibuka", "Could not open the image"), Toast.LENGTH_SHORT).show()
        }
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SectionCard(tr("Bahasa", "Language"), Icons.Rounded.Translate) {
                listOf(
                    LangMode.SYSTEM to tr("Ikuti sistem", "Follow system"),
                    LangMode.ID to "Bahasa Indonesia",
                    LangMode.EN to "English",
                ).forEach { (mode, label) ->
                    Row(
                        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small)
                            .clickable { AppSettings.update(ctx) { it.copy(lang = mode) } },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(p.lang == mode, { AppSettings.update(ctx) { it.copy(lang = mode) } })
                        Text(label)
                    }
                }
            }
        }

        item {
            SectionCard(tr("Tema", "Theme"), Icons.Rounded.Palette) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        ThemeMode.DARK to tr("Gelap", "Dark"),
                        ThemeMode.LIGHT to tr("Terang", "Light"),
                        ThemeMode.SYSTEM to tr("Ikuti sistem", "Follow system"),
                    ).forEach { (mode, label) ->
                        FilterChip(p.theme == mode, { AppSettings.update(ctx) { it.copy(theme = mode) } }, label = { Text(label) })
                    }
                }
                Text(tr("Warna aksen", "Accent color"), style = MaterialTheme.typography.labelLarge)
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AccentColor.entries.filter { it != AccentColor.DYNAMIC }.forEach { a ->
                        val sel = p.accent == a
                        Box(
                            Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(Color(a.argb))
                                .border(if (sel) 3.dp else 0.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                .clickable { AppSettings.update(ctx) { it.copy(accent = a) } },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (sel) Icon(Icons.Rounded.Check, tr(a.idL, a.enL), tint = Color.Black)
                        }
                    }
                }
                FilterChip(
                    p.accent == AccentColor.DYNAMIC,
                    { AppSettings.update(ctx) { it.copy(accent = AccentColor.DYNAMIC) } },
                    label = { Text(tr("Material You (dari wallpaper)", "Material You (from wallpaper)")) },
                    leadingIcon = { Icon(Icons.Rounded.AutoAwesome, null, Modifier.size(18.dp)) },
                )
            }
        }

        item {
            SectionCard(tr("Gambar latar", "Background image"), Icons.Rounded.Image) {
                Hint(tr("Pilih foto dari galeri sebagai latar aplikasi. Gambar disalin ke penyimpanan PY-Droid, jadi aman walau foto aslinya dihapus.",
                    "Pick a photo from your gallery as the app background. It is copied into PY-Droid's storage, so it stays even if the original is deleted."))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                        Text(if (p.hasBackground) tr("Ganti gambar", "Change image") else tr("Pilih gambar", "Choose image"))
                    }
                    if (p.hasBackground) OutlinedButton(onClick = { AppSettings.clearBackground(ctx) }) { Text(tr("Hapus latar", "Remove")) }
                }
                if (p.hasBackground) {
                    LabeledSlider(tr("Peredup gambar", "Image dimming"), p.bgDim, 0f..0.9f) { v -> AppSettings.update(ctx) { it.copy(bgDim = v) } }
                    LabeledSlider(tr("Ketebalan kartu", "Card opacity"), p.cardOpacity, 0.4f..1f) { v -> AppSettings.update(ctx) { it.copy(cardOpacity = v) } }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(tr("Buramkan gambar", "Blur image"))
                            Hint(tr("Membuat teks lebih mudah dibaca", "Makes text easier to read"))
                        }
                        Switch(p.bgBlur, { b -> AppSettings.update(ctx) { it.copy(bgBlur = b) } })
                    }
                }
            }
        }
    }
}

@Composable
private fun LabeledSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Column {
        Row {
            Text(label, Modifier.weight(1f))
            Text("${(value * 100).roundToInt()}%", style = MaterialTheme.typography.labelLarge)
        }
        Slider(value = value, onValueChange = onChange, valueRange = range)
    }
}

