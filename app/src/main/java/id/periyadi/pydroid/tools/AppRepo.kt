package id.periyadi.pydroid.tools

import id.periyadi.pydroid.util.tr
import android.app.AppOpsManager
import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.app.usage.StorageStatsManager
import android.app.usage.UsageStatsManager
import android.content.ContentValues
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.os.Build
import android.os.Environment
import android.os.Process
import android.os.storage.StorageManager
import android.provider.MediaStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class AppItem(
    val pkg: String,
    val label: String,
    val system: Boolean,
    val enabled: Boolean,
    val versionName: String?,
    val versionCode: Long,
    val installed: Long,
    val updated: Long,
    val sourceDir: String,
    val splitDirs: List<String>,
    val uid: Int,
    val targetSdk: Int,
    val minSdk: Int,
    val installer: String?,
    val appBytes: Long? = null,
    val dataBytes: Long? = null,
    val cacheBytes: Long? = null,
    val wifiBytes: Long? = null,
    val mobileBytes: Long? = null,
    val lastUsed: Long? = null,
    val fgTimeMs: Long? = null,
) {
    val totalBytes: Long? get() = appBytes?.let { it + (dataBytes ?: 0) + (cacheBytes ?: 0) }
    val dataUsage: Long? get() = if (wifiBytes == null && mobileBytes == null) null else (wifiBytes ?: 0) + (mobileBytes ?: 0)
}

object AppRepo {
    val apps = MutableStateFlow<List<AppItem>>(emptyList())
    val loading = MutableStateFlow(false)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    const val WINDOW_DAYS = 30

    fun hasUsageAccess(ctx: Context): Boolean {
        val ops = ctx.getSystemService(AppOpsManager::class.java)
        val mode = ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName)
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun load(ctx: Context) {
        if (loading.value) return
        val app = ctx.applicationContext
        scope.launch {
            loading.value = true
            try {
                apps.value = readAll(app)
            } catch (_: Throwable) {
            } finally {
                loading.value = false
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun installedPackages(pm: PackageManager): List<PackageInfo> =
        if (Build.VERSION.SDK_INT >= 33) pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(0))
        else pm.getInstalledPackages(0)

    @Suppress("DEPRECATION")
    private fun readAll(ctx: Context): List<AppItem> {
        val pm = ctx.packageManager
        val usage = hasUsageAccess(ctx)
        val end = System.currentTimeMillis()
        val start = end - WINDOW_DAYS * 24L * 3600 * 1000

        val wifi = if (usage) netByUid(ctx, ConnectivityManager.TYPE_WIFI, start, end) else emptyMap()
        val mobile = if (usage) netByUid(ctx, ConnectivityManager.TYPE_MOBILE, start, end) else emptyMap()
        val usageStats = if (usage) try {
            ctx.getSystemService(UsageStatsManager::class.java).queryAndAggregateUsageStats(start, end)
        } catch (_: Throwable) {
            emptyMap()
        } else emptyMap()
        val ssm = ctx.getSystemService(StorageStatsManager::class.java)

        return installedPackages(pm).mapNotNull { pi ->
            val ai: ApplicationInfo = pi.applicationInfo ?: return@mapNotNull null
            val stats = if (usage) try {
                ssm.queryStatsForPackage(StorageManager.UUID_DEFAULT, pi.packageName, Process.myUserHandle())
            } catch (_: Throwable) {
                null
            } else null
            val us = usageStats[pi.packageName]
            AppItem(
                pkg = pi.packageName,
                label = ai.loadLabel(pm).toString(),
                system = (ai.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0,
                enabled = ai.enabled,
                versionName = pi.versionName,
                versionCode = pi.longVersionCode,
                installed = pi.firstInstallTime,
                updated = pi.lastUpdateTime,
                sourceDir = ai.sourceDir,
                splitDirs = ai.splitSourceDirs?.toList() ?: emptyList(),
                uid = ai.uid,
                targetSdk = ai.targetSdkVersion,
                minSdk = ai.minSdkVersion,
                installer = try {
                    if (Build.VERSION.SDK_INT >= 30) pm.getInstallSourceInfo(pi.packageName).installingPackageName
                    else pm.getInstallerPackageName(pi.packageName)
                } catch (_: Throwable) {
                    null
                },
                appBytes = stats?.appBytes,
                dataBytes = stats?.dataBytes,
                cacheBytes = stats?.cacheBytes,
                wifiBytes = if (usage) wifi[ai.uid] ?: 0L else null,
                mobileBytes = if (usage) mobile[ai.uid] ?: 0L else null,
                lastUsed = us?.lastTimeUsed?.takeIf { it > 0 },
                fgTimeMs = us?.totalTimeInForeground,
            )
        }.sortedBy { it.label.lowercase() }
    }

    private fun netByUid(ctx: Context, type: Int, start: Long, end: Long): Map<Int, Long> {
        val out = HashMap<Int, Long>()
        try {
            val nsm = ctx.getSystemService(NetworkStatsManager::class.java)
            val stats = nsm.querySummary(type, null, start, end)
            val b = NetworkStats.Bucket()
            while (stats.hasNextBucket()) {
                stats.getNextBucket(b)
                out[b.uid] = (out[b.uid] ?: 0L) + b.rxBytes + b.txBytes
            }
            stats.close()
        } catch (_: Throwable) {
        }
        return out
    }

    // --- Penyegaran ukuran (setelah hapus cache/data di Info aplikasi, Device care, dll.) ---
    private val touched = mutableSetOf<String>()
    private var pausedAt = 0L

    /** Tandai aplikasi yang dibuka ke Info aplikasi; ukurannya dibaca ulang saat kembali. */
    fun markTouched(pkg: String) = synchronized(touched) { touched += pkg }

    fun onPause() { pausedAt = System.currentTimeMillis() }

    /**
     * Dipanggil saat layar kembali tampil: baca ulang ukuran aplikasi yang tadi dibuka (dua kali,
     * karena sistem kadang memperbarui statistik sesaat setelah cache dihapus), lalu semua aplikasi
     * bila pengguna cukup lama di luar (mis. membersihkan cache lewat Device care / i Manager).
     */
    fun refreshOnResume(ctx: Context, alsoPkg: String? = null) {
        val app = ctx.applicationContext
        if (!hasUsageAccess(app) || apps.value.isEmpty()) return
        val first = synchronized(touched) { (touched + listOfNotNull(alsoPkg)).toList().also { touched.clear() } }
        val away = pausedAt > 0 && System.currentTimeMillis() - pausedAt > 4_000
        if (first.isEmpty() && !away) return
        scope.launch {
            if (first.isNotEmpty()) {
                refreshSizes(app, first)
                delay(1_500)
                refreshSizes(app, first)
            }
            if (away) refreshSizes(app, apps.value.map { it.pkg })
        }
    }

    private fun refreshSizes(ctx: Context, pkgs: List<String>) {
        val ssm = ctx.getSystemService(StorageStatsManager::class.java) ?: return
        val user = Process.myUserHandle()
        val fresh = HashMap<String, android.app.usage.StorageStats>()
        for (p in pkgs) runCatching { ssm.queryStatsForPackage(StorageManager.UUID_DEFAULT, p, user) }.getOrNull()?.let { fresh[p] = it }
        if (fresh.isEmpty()) return
        apps.update { list ->
            list.map { a ->
                val st = fresh[a.pkg] ?: return@map a
                if (st.appBytes == a.appBytes && st.dataBytes == a.dataBytes && st.cacheBytes == a.cacheBytes) a
                else a.copy(appBytes = st.appBytes, dataBytes = st.dataBytes, cacheBytes = st.cacheBytes)
            }
        }
    }

    /** Hapus aplikasi yang sudah tidak terpasang dari daftar (setelah uninstall). */
    fun prune(ctx: Context) {
        val pm = ctx.packageManager
        apps.value = apps.value.filter {
            try {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(it.pkg, 0); true
            } catch (_: PackageManager.NameNotFoundException) {
                false
            }
        }
    }

    /**
     * Simpan APK ke Download/PY-Droid. Aplikasi dengan split APK disimpan sebagai .apks (zip),
     * bisa dipasang dengan installer split seperti SAI.
     */
    fun exportApk(ctx: Context, a: AppItem): String {
        val safe = a.label.replace(Regex("[^A-Za-z0-9 ._-]"), "").trim().ifEmpty { a.pkg }
        val ver = (a.versionName ?: a.versionCode.toString()).replace(Regex("[^A-Za-z0-9._-]"), "")
        val split = a.splitDirs.isNotEmpty()
        val name = "${safe}_$ver.${if (split) "apks" else "apk"}"
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, if (split) "application/zip" else "application/vnd.android.package-archive")
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/PY-Droid")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val cr = ctx.contentResolver
        val uri = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: error(tr("Gagal membuat file", "Could not create file"))
        cr.openOutputStream(uri)!!.use { out ->
            if (!split) {
                File(a.sourceDir).inputStream().use { it.copyTo(out, 256 * 1024) }
            } else {
                ZipOutputStream(out).use { zip ->
                    (listOf(a.sourceDir) + a.splitDirs).forEach { p ->
                        val f = File(p)
                        zip.putNextEntry(ZipEntry(if (p == a.sourceDir) "base.apk" else f.name))
                        f.inputStream().use { it.copyTo(zip, 256 * 1024) }
                        zip.closeEntry()
                    }
                }
            }
        }
        cr.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
        return "Download/PY-Droid/$name"
    }
}
