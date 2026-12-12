package id.periyadi.pydroid.data

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.provider.Settings
import id.periyadi.pydroid.util.tr
import java.io.File
import java.util.Calendar

/** Rincian RAM per kategori dari /proc/meminfo (bila One UI mengizinkan dibaca). */
data class MemBreakdown(
    val total: Long,
    val free: Long,
    val apps: Long,      // memori anonim: aplikasi & proses yang berjalan
    val cache: Long,     // cache file yang bisa dilepas kapan saja
    val kernel: Long,    // kernel, slab, tabel halaman
    val other: Long,     // sisanya: grafis/GPU, driver, cadangan perangkat keras
    val swapUsed: Long,  // RAM Plus / zram (memori terkompresi)
    val swapTotal: Long,
)

object MemInfo {
    fun read(): MemBreakdown? = try {
        val m = HashMap<String, Long>()
        File("/proc/meminfo").forEachLine { line ->
            val k = line.substringBefore(':')
            val v = line.substringAfter(':').trim().substringBefore(' ').toLongOrNull()
            if (v != null) m[k] = v * 1024
        }
        val total = m["MemTotal"] ?: error("no total")
        val free = m["MemFree"] ?: 0L
        val cache = (m["Active(file)"] ?: 0L) + (m["Inactive(file)"] ?: 0L) + (m["SReclaimable"] ?: 0L)
        val apps = (m["AnonPages"] ?: ((m["Active(anon)"] ?: 0L) + (m["Inactive(anon)"] ?: 0L))) + (m["Shmem"] ?: 0L)
        val kernel = (m["SUnreclaim"] ?: 0L) + (m["KernelStack"] ?: 0L) + (m["PageTables"] ?: 0L) + (m["VmallocUsed"] ?: 0L).coerceAtMost(total / 10)
        val other = (total - free - cache - apps - kernel).coerceAtLeast(0)
        val swapT = m["SwapTotal"] ?: 0L
        MemBreakdown(total, free, apps, cache, kernel, other, (swapT - (m["SwapFree"] ?: 0L)).coerceAtLeast(0), swapT)
    } catch (_: Throwable) {
        null
    }
}

/** Aplikasi yang aktif di latar / baru dipakai, dari riwayat penggunaan Android (perlu Akses data penggunaan). */
data class ActiveApp(
    val pkg: String,
    val label: String,
    val system: Boolean,
    val serviceSince: Long?,   // layanan latar (foreground service) berjalan sejak
    val lastUsed: Long?,       // terakhir tampil di layar
    val screenTodayMs: Long,   // waktu layar hari ini
) {
    val backgroundMs: Long get() = serviceSince?.let { System.currentTimeMillis() - it } ?: 0L

    /** Saran tindakan, atau null bila wajar. */
    fun advice(): String? = when {
        serviceSince != null && backgroundMs > 2 * 3600_000 && screenTodayMs < 5 * 60_000 ->
            tr("Berjalan di latar lama tapi jarang dibuka — pertimbangkan Batasi di latar.",
                "Runs in the background for long but is rarely opened — consider restricting background use.")
        serviceSince != null && backgroundMs > 6 * 3600_000 ->
            tr("Layanan latar aktif lebih dari 6 jam — wajar untuk musik/VPN/sinkron, selain itu batasi.",
                "Background service on for over 6 hours — fine for music/VPN/sync, otherwise restrict it.")
        else -> null
    }
}

object ActiveApps {
    private const val FGS_START = 19 // UsageEvents.Event.FOREGROUND_SERVICE_START
    private const val FGS_STOP = 20  // UsageEvents.Event.FOREGROUND_SERVICE_STOP

    @Suppress("DEPRECATION")
    fun read(ctx: Context): List<ActiveApp> {
        val usm = ctx.getSystemService(UsageStatsManager::class.java)
        val pm = ctx.packageManager
        val now = System.currentTimeMillis()
        val ev = usm.queryEvents(now - 24 * 3600_000L, now)
        val fgs = HashMap<String, HashMap<String, Long>>() // pkg -> (class -> start)
        val last = HashMap<String, Long>()
        val e = UsageEvents.Event()
        while (ev.hasNextEvent()) {
            ev.getNextEvent(e)
            val p = e.packageName ?: continue
            when (e.eventType) {
                FGS_START -> fgs.getOrPut(p) { HashMap() }[e.className ?: ""] = e.timeStamp
                FGS_STOP -> fgs[p]?.remove(e.className ?: "")
                UsageEvents.Event.ACTIVITY_RESUMED, UsageEvents.Event.ACTIVITY_PAUSED -> last[p] = e.timeStamp
            }
        }
        val midnight = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val today = try { usm.queryAndAggregateUsageStats(midnight, now) } catch (_: Throwable) { emptyMap() }

        val running = fgs.filterValues { it.isNotEmpty() }.mapValues { it.value.values.minOrNull() }
        val recent = last.filterValues { now - it < 60 * 60_000 }.keys
        val pkgs = (running.keys + recent) - ctx.packageName
        return pkgs.mapNotNull { p ->
            val ai = try { pm.getApplicationInfo(p, 0) } catch (_: PackageManager.NameNotFoundException) { return@mapNotNull null }
            ActiveApp(
                pkg = p,
                label = ai.loadLabel(pm).toString(),
                system = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0 && (ai.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0,
                serviceSince = running[p],
                lastUsed = last[p],
                screenTodayMs = today[p]?.totalTimeInForeground ?: 0L,
            )
        }.sortedWith(compareByDescending<ActiveApp> { it.serviceSince != null }.thenByDescending { it.backgroundMs }.thenByDescending { it.lastUsed ?: 0L })
    }

    /** Device care Samsung → Memori (fitur resmi yang benar-benar membersihkan RAM). */
    fun openDeviceCareMemory(ctx: Context): Boolean {
        val tries = listOf(
            Intent("com.samsung.android.sm.ACTION_RAM"),
            Intent().setClassName("com.samsung.android.lool", "com.samsung.android.sm.ui.ram.RamActivity"),
            Intent().setClassName("com.samsung.android.lool", "com.samsung.android.sm.ram.ui.RamActivity"),
            ctx.packageManager.getLaunchIntentForPackage("com.samsung.android.lool"),
            Intent("com.samsung.android.sm.ACTION_DASHBOARD"),
            Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS),
        )
        for (i in tries) {
            if (i == null) continue
            try {
                ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return true
            } catch (_: Throwable) {
            }
        }
        return false
    }
}
