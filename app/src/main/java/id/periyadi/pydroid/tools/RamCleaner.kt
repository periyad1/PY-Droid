package id.periyadi.pydroid.tools

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow

data class RamResult(val apps: Int, val freedBytes: Long, val beforeAvail: Long, val afterAvail: Long, val total: Long)

/**
 * Bersihkan RAM: menutup proses latar (cached) aplikasi lain lewat API resmi
 * ActivityManager.killBackgroundProcesses. Aplikasi yang sedang tampil, layanan penting,
 * dan aplikasi sistem tidak disentuh. Android bisa memulai ulang sebagian aplikasi sesudahnya.
 */
object RamCleaner {
    val running = MutableStateFlow(false)
    val last = MutableStateFlow<RamResult?>(null)

    private fun avail(am: ActivityManager): Pair<Long, Long> {
        val mi = ActivityManager.MemoryInfo()
        am.getMemoryInfo(mi)
        return mi.availMem to mi.totalMem
    }

    @Suppress("DEPRECATION")
    suspend fun clean(ctx: Context): RamResult {
        running.value = true
        try {
            val am = ctx.getSystemService(ActivityManager::class.java)
            val pm = ctx.packageManager
            val (before, total) = avail(am)
            val apps = if (Build.VERSION.SDK_INT >= 33) pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0))
            else pm.getInstalledApplications(0)
            val home = pm.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)?.activityInfo?.packageName
            val keyboard = android.provider.Settings.Secure.getString(ctx.contentResolver, "default_input_method")?.substringBefore('/')
            var n = 0
            apps.forEach { ai ->
                val sys = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                if (sys || ai.packageName == ctx.packageName || ai.packageName == home || ai.packageName == keyboard) return@forEach
                try {
                    am.killBackgroundProcesses(ai.packageName); n++
                } catch (_: Throwable) {
                }
            }
            delay(1500) // beri waktu sistem mengembalikan memori
            val (after, _) = avail(am)
            val r = RamResult(n, (after - before).coerceAtLeast(0), before, after, total)
            last.value = r
            return r
        } finally {
            running.value = false
        }
    }
}
