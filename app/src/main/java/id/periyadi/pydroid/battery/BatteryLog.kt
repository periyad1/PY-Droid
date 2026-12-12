package id.periyadi.pydroid.battery

import android.content.Context
import java.io.File

data class BatSample(val ts: Long, val level: Int, val tempC: Float, val charging: Boolean, val currentMa: Int?)

/** Log baterai sederhana (CSV di penyimpanan aplikasi), disimpan 7 hari terakhir. */
object BatteryLog {
    private const val KEEP_MS = 7 * 24 * 3600_000L
    private var lastWrite: BatSample? = null

    private fun file(ctx: Context) = File(ctx.filesDir, "battery_log.csv")

    /** Catat bila level/status berubah, atau tiap 5 menit. */
    @Synchronized
    fun record(ctx: Context, s: BatSample) {
        val l = lastWrite
        if (l != null && l.level == s.level && l.charging == s.charging && s.ts - l.ts < 5 * 60_000) return
        lastWrite = s
        val f = file(ctx)
        f.appendText("${s.ts},${s.level},${(s.tempC * 10).toInt()},${if (s.charging) 1 else 0},${s.currentMa ?: ""}\n")
        // pangkas sesekali
        if (f.length() > 600_000) {
            val cut = System.currentTimeMillis() - KEEP_MS
            val keep = f.readLines().filter { (it.substringBefore(',').toLongOrNull() ?: 0) >= cut }
            f.writeText(keep.joinToString("\n", postfix = "\n"))
        }
    }

    fun read(ctx: Context, sinceMs: Long = 24 * 3600_000L): List<BatSample> {
        val f = file(ctx)
        if (!f.exists()) return emptyList()
        val cut = System.currentTimeMillis() - sinceMs
        return f.readLines().mapNotNull { line ->
            val p = line.split(',')
            if (p.size < 4) return@mapNotNull null
            val ts = p[0].toLongOrNull() ?: return@mapNotNull null
            if (ts < cut) return@mapNotNull null
            BatSample(ts, p[1].toIntOrNull() ?: return@mapNotNull null, (p[2].toIntOrNull() ?: 0) / 10f, p[3] == "1", p.getOrNull(4)?.toIntOrNull())
        }
    }

    fun clear(ctx: Context) {
        file(ctx).delete(); lastWrite = null
    }

    /** Laju perubahan %/jam dari sampel 60 menit terakhir dengan status pengisian yang sama. */
    fun ratePerHour(samples: List<BatSample>, charging: Boolean): Double? {
        val now = System.currentTimeMillis()
        val seg = samples.filter { it.ts >= now - 60 * 60_000 }.takeLastWhile { it.charging == charging }
        if (seg.size < 2) return null
        val dt = (seg.last().ts - seg.first().ts) / 3600_000.0
        if (dt < 0.15) return null
        val dl = seg.last().level - seg.first().level
        if (dl == 0) return null
        return dl / dt
    }
}
