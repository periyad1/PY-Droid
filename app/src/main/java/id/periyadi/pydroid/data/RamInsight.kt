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

    /** Pembersih RAM bawaan pabrikan (lihat [RamCleaner]). */
    fun openDeviceCareMemory(ctx: Context): Boolean = RamCleaner.open(ctx)
}

/**
 * Pembersih RAM resmi tiap merek. Sejak Android 14 hanya aplikasi sistem yang boleh
 * menutup aplikasi lain, jadi PY-Droid membuka pembersih bawaan pabrikan bila ada.
 * HP tanpa pembersih (Pixel, Motorola, Nokia, Android One) memakai cadangan:
 * Opsi pengembang → Layanan aktif, lalu daftar "Paksa berhenti" di layar RAM.
 */
object RamCleaner {
    class Target(val nameId: String, val nameEn: String, val intents: List<Intent>) {
        val name get() = tr(nameId, nameEn)
        /** Bukan pembersih pabrikan, hanya daftar layanan di Opsi pengembang. */
        val devOnly get() = nameEn == "Running services"
    }

    private fun cmp(pkg: String, cls: String) = Intent().setClassName(pkg, cls)
    /**
     * Cari layar di dalam [pkgs] yang namanya mengandung salah satu [keys] (urutan = prioritas),
     * mis. "Space cleanup" di i Manager vivo yang nama kelasnya berbeda tiap versi Funtouch/OriginOS.
     */
    private fun find(ctx: Context, keys: List<String>, vararg pkgs: String): List<Intent> {
        val out = mutableListOf<Intent>()
        for (p in pkgs) {
            val acts = try {
                ctx.packageManager.getPackageInfo(p, PackageManager.GET_ACTIVITIES).activities.orEmpty()
                    .filter { it.exported && it.enabled && it.permission == null }
            } catch (_: Throwable) { emptyList() }
            for (k in keys) acts.filter { it.name.lowercase().contains(k) }
                .sortedBy { it.name.length }
                .forEach { out += Intent().setClassName(p, it.name) }
        }
        return out.distinctBy { it.component }
    }

    /** Intent peluncur; bila aplikasi tak punya ikon peluncur, ambil aktivitas MAIN pertamanya. */
    private fun launch(ctx: Context, vararg pkgs: String): List<Intent> = pkgs.mapNotNull { p ->
        val pm = ctx.packageManager
        pm.getLaunchIntentForPackage(p) ?: try {
            pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).setPackage(p), 0)
                .firstOrNull { it.activityInfo.exported }
                ?.let { Intent(Intent.ACTION_MAIN).setClassName(p, it.activityInfo.name) }
        } catch (_: Throwable) { null }
    }

    private fun candidates(ctx: Context): List<Target> = listOf(
        Target("Device care", "Device care", listOf(
            Intent("com.samsung.android.sm.ACTION_RAM"),
            cmp("com.samsung.android.lool", "com.samsung.android.sm.ui.ram.RamActivity"),
            cmp("com.samsung.android.lool", "com.samsung.android.sm.ram.ui.RamActivity"),
            Intent("com.samsung.android.sm.ACTION_DASHBOARD"),
        ) + launch(ctx, "com.samsung.android.lool", "com.samsung.android.sm")),
        Target("Keamanan → Pembersih", "Security → Cleaner", listOf(
            cmp("com.miui.securitycenter", "com.miui.optimizecenter.MainActivity"),
            cmp("com.miui.cleanmaster", "com.miui.optimizecenter.MainActivity"),
        ) + launch(ctx, "com.miui.securitycenter", "com.miui.cleanmaster")),
        Target("Pengelola Ponsel", "Phone Manager", launch(ctx, "com.coloros.phonemanager", "com.oplus.phonemanager", "com.oneplus.security")),
        Target("i Manager → Space cleanup", "i Manager → Space cleanup",
            find(ctx, listOf("phoneclean", "spaceclean", "spacemanager", "space", "clean"), "com.iqoo.secure", "com.vivo.imanager") +
                launch(ctx, "com.iqoo.secure", "com.vivo.imanager", "com.vivo.safecenter")),
        Target("Pengelola Ponsel", "Phone Manager", launch(ctx, "com.huawei.systemmanager", "com.hihonor.systemmanager")),
        Target("Phone Master", "Phone Master", launch(ctx, "com.transsion.phonemaster")),
        Target("Mobile Manager", "Mobile Manager", launch(ctx, "com.asus.mobilemanager")),
        Target("Layanan aktif", "Running services", listOf(
            cmp("com.android.settings", "com.android.settings.Settings\$DevRunningServicesActivity"),
            cmp("com.android.settings", "com.android.settings.Settings\$RunningServicesActivity"),
        )),
    )

    /**
     * Benar-benar ditanyakan ke sistem. (Intent.resolveActivity() langsung mengembalikan
     * komponen eksplisit tanpa memeriksa, sehingga Device care "terdeteksi" di vivo.)
     */
    private fun resolves(ctx: Context, i: Intent): Boolean = try {
        val pm = ctx.packageManager
        val c = i.component
        if (c != null) pm.getActivityInfo(c, 0).let { it.exported && it.enabled }
        else pm.resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY) != null
    } catch (_: Throwable) { false }

    /** Kata kunci merek per kandidat, agar pembersih merek HP ini dicoba lebih dulu. */
    private val brandKeys = mapOf(
        "Device care" to listOf("samsung"),
        "Security → Cleaner" to listOf("xiaomi", "redmi", "poco"),
        "Phone Manager" to listOf("oppo", "realme", "oneplus", "huawei", "honor"),
        "i Manager → Space cleanup" to listOf("vivo", "iqoo"),
        "Phone Master" to listOf("infinix", "tecno", "itel"),
        "Mobile Manager" to listOf("asus"),
    )

    /** Pembersih pertama yang benar-benar ada di HP ini, atau null. */
    fun detect(ctx: Context): Target? {
        val brand = (android.os.Build.MANUFACTURER + " " + android.os.Build.BRAND).lowercase()
        return candidates(ctx)
        .sortedByDescending { t -> brandKeys[t.nameEn].orEmpty().any { brand.contains(it) } }
        .map { t -> Target(t.nameId, t.nameEn, t.intents.filter { resolves(ctx, it) }) }
        .firstOrNull { it.intents.isNotEmpty() }
    }

    fun open(ctx: Context, t: Target? = detect(ctx)): Boolean {
        for (i in t?.intents.orEmpty()) {
            try { ctx.startActivity(Intent(i).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return true } catch (_: Throwable) {}
        }
        return false
    }
}
