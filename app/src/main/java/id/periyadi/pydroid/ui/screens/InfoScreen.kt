package id.periyadi.pydroid.ui.screens

import id.periyadi.pydroid.util.tr
import android.content.ClipData
import android.content.ClipboardManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import id.periyadi.pydroid.data.DeviceInfo
import id.periyadi.pydroid.ui.components.Hint
import id.periyadi.pydroid.ui.components.InfoRow
import id.periyadi.pydroid.ui.components.SectionCard
import java.util.Locale

@Composable
fun InfoScreen() {
    val ctx = LocalContext.current
    val sections = remember { DeviceInfo.sections(ctx) }
    val sm = remember { ctx.getSystemService(SensorManager::class.java) }
    val sensors = remember { sm.getSensorList(Sensor.TYPE_ALL).sortedBy { it.type } }
    var open by remember { mutableStateOf<Sensor?>(null) }
    val copyAction: @Composable () -> Unit = {
        IconButton(onClick = {
            val cm = ctx.getSystemService(ClipboardManager::class.java)
            cm.setPrimaryClip(ClipData.newPlainText("PY-Droid info", DeviceInfo.asText(sections)))
            Toast.makeText(ctx, tr("Info perangkat disalin", "Device info copied"), Toast.LENGTH_SHORT).show()
        }) { Icon(Icons.Rounded.ContentCopy, tr("Salin semua", "Copy all")) }
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        sections.forEachIndexed { idx, sec ->
            item {
                SectionCard(sec.title, if (idx == 0) Icons.Rounded.PhoneAndroid else null, trailing = if (idx == 0) copyAction else null) {
                    sec.rows.forEach { (k, v) -> InfoRow(k, v) }
                }
            }
        }
        item {
            SectionCard("Sensor (${sensors.size})", Icons.Rounded.Sensors) {
                Hint(tr("Ketuk sensor untuk melihat nilai live.", "Tap a sensor to see live values."))
                sensors.forEachIndexed { i, s ->
                    if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clickable { open = s }
                            .padding(vertical = 6.dp),
                    ) {
                        Text(s.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text(
                            "${s.vendor} · ${typeName(s)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }

    open?.let { s -> SensorDialog(sm, s) { open = null } }
}

@Composable
private fun SensorDialog(sm: SensorManager, sensor: Sensor, onClose: () -> Unit) {
    var values by remember { mutableStateOf(FloatArray(0)) }
    var accuracy by remember { mutableStateOf(-1) }
    DisposableEffect(sensor) {
        val l = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                values = e.values.copyOf()
            }

            override fun onAccuracyChanged(s: Sensor?, a: Int) {
                accuracy = a
            }
        }
        sm.registerListener(l, sensor, SensorManager.SENSOR_DELAY_UI)
        onDispose { sm.unregisterListener(l) }
    }
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = { TextButton(onClick = onClose) { Text(tr("Tutup", "Close")) } },
        title = { Text(sensor.name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                InfoRow(tr("Tipe", "Type"), typeName(sensor))
                InfoRow("Vendor", sensor.vendor)
                InfoRow(tr("Rentang maks", "Max range"), String.format(Locale.US, "%.3f", sensor.maximumRange))
                InfoRow(tr("Resolusi", "Resolution"), String.format(Locale.US, "%.5f", sensor.resolution))
                InfoRow(tr("Daya", "Power"), String.format(Locale.US, "%.2f mA", sensor.power))
                HorizontalDivider()
                if (values.isEmpty()) {
                    Hint(tr("Menunggu data… (sensor tertentu hanya mengirim data saat ada perubahan)", "Waiting for data… (some sensors only report when something changes)"))
                } else {
                    values.take(6).forEachIndexed { i, v ->
                        Row {
                            Text(axis(sensor.type, i), modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(String.format(Locale.US, "%.4f", v), fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        },
    )
}

private fun axis(type: Int, i: Int): String = when (type) {
    Sensor.TYPE_ACCELEROMETER, Sensor.TYPE_GYROSCOPE, Sensor.TYPE_MAGNETIC_FIELD,
    Sensor.TYPE_GRAVITY, Sensor.TYPE_LINEAR_ACCELERATION -> listOf("X", "Y", "Z", "4", "5", "6").getOrElse(i) { "#$i" }
    Sensor.TYPE_LIGHT -> if (i == 0) "Lux" else "#$i"
    Sensor.TYPE_PRESSURE -> if (i == 0) "hPa" else "#$i"
    Sensor.TYPE_PROXIMITY -> if (i == 0) "cm" else "#$i"
    else -> tr("Nilai ${i + 1}", "Value ${i + 1}")
}

private fun typeName(s: Sensor): String = when (s.type) {
    Sensor.TYPE_ACCELEROMETER -> tr("Akselerometer", "Accelerometer")
    Sensor.TYPE_GYROSCOPE -> tr("Giroskop", "Gyroscope")
    Sensor.TYPE_MAGNETIC_FIELD -> "Magnetometer"
    Sensor.TYPE_LIGHT -> tr("Cahaya", "Light")
    Sensor.TYPE_PROXIMITY -> tr("Jarak", "Proximity")
    Sensor.TYPE_PRESSURE -> "Barometer"
    Sensor.TYPE_GRAVITY -> tr("Gravitasi", "Gravity")
    Sensor.TYPE_LINEAR_ACCELERATION -> tr("Akselerasi linear", "Linear acceleration")
    Sensor.TYPE_ROTATION_VECTOR -> tr("Vektor rotasi", "Rotation vector")
    Sensor.TYPE_STEP_COUNTER -> tr("Penghitung langkah", "Step counter")
    Sensor.TYPE_STEP_DETECTOR -> tr("Deteksi langkah", "Step detector")
    Sensor.TYPE_HEART_RATE -> tr("Detak jantung", "Heart rate")
    Sensor.TYPE_AMBIENT_TEMPERATURE -> tr("Suhu ruang", "Ambient temperature")
    Sensor.TYPE_RELATIVE_HUMIDITY -> tr("Kelembapan", "Humidity")
    Sensor.TYPE_SIGNIFICANT_MOTION -> tr("Gerak signifikan", "Significant motion")
    Sensor.TYPE_GAME_ROTATION_VECTOR -> tr("Rotasi (game)", "Game rotation")
    Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR -> tr("Rotasi geomagnetik", "Geomagnetic rotation")
    else -> s.stringType.substringAfterLast('.')
}
