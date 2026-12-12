package id.periyadi.pydroid.data

import id.periyadi.pydroid.util.tr
import android.app.ActivityManager
import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import android.provider.Settings
import android.view.WindowManager
import id.periyadi.pydroid.util.bytes
import id.periyadi.pydroid.util.duration
import id.periyadi.pydroid.util.ghz
import java.util.Locale

data class InfoSection(val title: String, val rows: List<Pair<String, String>>)

object DeviceInfo {

    fun socName(): String {
        if (Build.VERSION.SDK_INT < 31) return Build.HARDWARE
        val model = Build.SOC_MODEL
        val friendly = when (model.uppercase(Locale.US)) {
            "SM8650" -> "Snapdragon 8 Gen 3 for Galaxy"
            "SM8750" -> "Snapdragon 8 Elite for Galaxy"
            "SM8550" -> "Snapdragon 8 Gen 2 for Galaxy"
            "SM8450" -> "Snapdragon 8 Gen 1"
            "S5E9945" -> "Exynos 2400"
            "S5E9955" -> "Exynos 2500"
            "S5E9925" -> "Exynos 2200"
            else -> null
        }
        return if (friendly != null) "$friendly ($model)" else "${Build.SOC_MANUFACTURER} $model"
    }

    /** Versi One UI dari field khusus Samsung Build.VERSION.SEM_PLATFORM_INT (jika ada). */
    fun oneUi(): String? = try {
        val f = Build.VERSION::class.java.getField("SEM_PLATFORM_INT")
        val v = f.getInt(null) - 90000
        if (v <= 0) null else {
            val major = v / 10000
            val minor = (v % 10000) / 100
            if (minor == 0) "$major.0" else "$major.$minor"
        }
    } catch (_: Throwable) {
        null
    }

    fun sections(ctx: Context): List<InfoSection> {
        val out = ArrayList<InfoSection>()
        val deviceName = try {
            Settings.Global.getString(ctx.contentResolver, Settings.Global.DEVICE_NAME)
        } catch (_: Throwable) { null }

        out += InfoSection(
            tr("Perangkat", "Device"), listOfNotNull(
                deviceName?.let { tr("Nama", "Name") to it },
                "Model" to Build.MODEL,
                tr("Produsen", "Manufacturer") to Build.MANUFACTURER.replaceFirstChar { it.uppercase() },
                tr("Kode produk", "Product code") to Build.PRODUCT,
                "Device" to Build.DEVICE,
                "Board" to Build.BOARD,
            )
        )

        out += InfoSection(
            tr("Sistem", "System"), listOfNotNull(
                "Android" to "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
                oneUi()?.let { "One UI" to it },
                tr("Patch keamanan", "Security patch") to Build.VERSION.SECURITY_PATCH,
                "Build" to Build.DISPLAY,
                "Kernel" to (System.getProperty("os.version") ?: "–"),
                "Bootloader" to Build.BOOTLOADER,
                tr("Waktu nyala", "Uptime") to duration(SystemClock.elapsedRealtime()),
                "Java VM" to (System.getProperty("java.vm.version")?.let { "ART $it" } ?: "–"),
            )
        )

        val cores = Runtime.getRuntime().availableProcessors()
        val maxes = (0 until cores).map { Sys.readLong("/sys/devices/system/cpu/cpu$it/cpufreq/cpuinfo_max_freq") }
        val clusters = maxes.filterNotNull().groupingBy { it }.eachCount().toSortedMap(compareByDescending { it })
        out += InfoSection(
            tr("Prosesor", "Processor"), listOfNotNull(
                "Chipset" to socName(),
                tr("Jumlah inti", "Cores") to "$cores",
                if (clusters.isNotEmpty()) tr("Klaster", "Clusters") to clusters.entries.joinToString("  ·  ") { "${it.value}× ${ghz(it.key)}" } else null,
                "ABI" to Build.SUPPORTED_ABIS.joinToString(", "),
            )
        )

        val am = ctx.getSystemService(ActivityManager::class.java)
        val mi = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        val st = StatFs(Environment.getDataDirectory().path)
        out += InfoSection(
            tr("Memori & Penyimpanan", "Memory & Storage"), listOf(
                tr("RAM (terbaca sistem)", "RAM (reported by system)") to mi.totalMem.bytes(),
                tr("Kelas memori app", "App memory class") to tr("${am.memoryClass} MB (besar: ${am.largeMemoryClass} MB)", "${am.memoryClass} MB (large: ${am.largeMemoryClass} MB)"),
                tr("Penyimpanan internal", "Internal storage") to st.totalBytes.bytes(),
                tr("Tersedia", "Available") to st.availableBytes.bytes(),
            )
        )

        try {
            val wm = ctx.getSystemService(WindowManager::class.java)
            val bounds = wm.maximumWindowMetrics.bounds
            @Suppress("DEPRECATION")
            val display = wm.defaultDisplay
            val modes = display.supportedModes
            val maxMode = modes.maxByOrNull { it.physicalWidth * it.physicalHeight }
            val rates = modes.map { it.refreshRate.toInt() }.distinct().sorted()
            val hdr = display.hdrCapabilities?.supportedHdrTypes?.map {
                when (it) {
                    1 -> "Dolby Vision"; 2 -> "HDR10"; 3 -> "HLG"; 4 -> "HDR10+"; else -> tr("Tipe $it", "Type $it")
                }
            } ?: emptyList()
            val dm = ctx.resources.displayMetrics
            out += InfoSection(
                tr("Layar", "Display"), listOfNotNull(
                    tr("Resolusi aktif", "Active resolution") to "${bounds.width()} × ${bounds.height()} px",
                    maxMode?.let { tr("Resolusi maksimum", "Maximum resolution") to "${it.physicalWidth} × ${it.physicalHeight} px" },
                    tr("Kepadatan", "Density") to "${dm.densityDpi} dpi",
                    tr("Refresh rate sekarang", "Current refresh rate") to "${display.refreshRate.toInt()} Hz",
                    if (rates.isNotEmpty()) tr("Refresh rate didukung", "Supported refresh rates") to rates.joinToString(", ") { "$it Hz" } else null,
                    if (hdr.isNotEmpty()) "HDR" to hdr.joinToString(", ") else null,
                )
            )
        } catch (_: Throwable) {
        }

        try {
            val cam = ctx.getSystemService(CameraManager::class.java)
            val rows = cam.cameraIdList.mapNotNull { id ->
                val c = cam.getCameraCharacteristics(id)
                val facing = when (c.get(CameraCharacteristics.LENS_FACING)) {
                    CameraCharacteristics.LENS_FACING_FRONT -> tr("Depan", "Front")
                    CameraCharacteristics.LENS_FACING_BACK -> tr("Belakang", "Back")
                    else -> tr("Eksternal", "External")
                }
                val px = c.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE)
                val mp = if (px != null) String.format(Locale.US, "%.1f MP", px.width * px.height / 1_000_000.0) else "–"
                val focal = c.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.firstOrNull()
                tr("Kamera $id", "Camera $id") to ("$facing · $mp" + (focal?.let { String.format(Locale.US, " · f=%.1f mm", it) } ?: ""))
            }
            if (rows.isNotEmpty()) out += InfoSection(tr("Kamera (yang dibuka sistem untuk aplikasi)", "Cameras (exposed to apps by the system)"), rows)
        } catch (_: Throwable) {
        }

        return out
    }

    fun asText(sections: List<InfoSection>): String = buildString {
        appendLine(tr("PY-Droid — Info perangkat", "PY-Droid — Device info"))
        sections.forEach { s ->
            appendLine()
            appendLine("[${s.title}]")
            s.rows.forEach { (k, v) -> appendLine("$k: $v") }
        }
    }
}
