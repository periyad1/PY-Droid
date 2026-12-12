package id.periyadi.pydroid.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** Ukuran desimal (1000), sama seperti yang ditampilkan One UI. */
fun Long.bytes(): String {
    val v0 = this.toDouble()
    if (abs(v0) < 1000) return "$this B"
    val units = arrayOf("KB", "MB", "GB", "TB")
    var v = v0 / 1000.0
    var i = 0
    while (abs(v) >= 1000 && i < units.size - 1) {
        v /= 1000.0; i++
    }
    return String.format(Locale.US, if (abs(v) >= 100) "%.0f %s" else "%.1f %s", v, units[i])
}

fun rate(bytesPerSec: Long): String = bytesPerSec.bytes() + "/s"

fun Double.mbps(): String =
    String.format(Locale.US, if (this >= 100) "%.0f Mbps" else "%.1f Mbps", this)

fun pct(f: Float): String = "${(f * 100).roundToInt()}%"

fun ghz(khz: Long?): String =
    if (khz == null) "–" else String.format(Locale.US, "%.2f GHz", khz / 1_000_000.0)

fun duration(ms: Long): String {
    val s = ms / 1000
    val d = s / 86400
    val h = (s % 86400) / 3600
    val m = (s % 3600) / 60
    return when {
        d > 0 -> tr("${d}h ${h}j ${m}m", "${d}d ${h}h ${m}m")
        h > 0 -> tr("${h}j ${m}m", "${h}h ${m}m")
        else -> tr("${m}m ${s % 60}d", "${m}m ${s % 60}s")
    }
}

fun dateTime(ms: Long): String =
    SimpleDateFormat("d MMM yyyy HH:mm", Lang.locale).format(Date(ms))

fun date(ms: Long): String =
    SimpleDateFormat("d MMM yyyy", Lang.locale).format(Date(ms))

fun ago(ms: Long): String {
    if (ms <= 0) return "–"
    val diff = System.currentTimeMillis() - ms
    val min = diff / 60_000
    return when {
        min < 1 -> tr("baru saja", "just now")
        min < 60 -> tr("$min menit lalu", "$min min ago")
        min < 60 * 24 -> tr("${min / 60} jam lalu", "${min / 60} h ago")
        min < 60 * 24 * 60 -> tr("${min / (60 * 24)} hari lalu", "${min / (60 * 24)} days ago")
        else -> date(ms)
    }
}

fun f1(v: Float): String = String.format(Locale.US, "%.1f", v)
fun f1(v: Double): String = String.format(Locale.US, "%.1f", v)
