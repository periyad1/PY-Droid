package id.periyadi.pydroid.data

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import id.periyadi.pydroid.util.tr
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class ReleaseInfo(val version: String, val notes: String, val url: String, val size: Long)

data class UpdateState(
    val checking: Boolean = false,
    val latest: ReleaseInfo? = null,
    val error: String? = null,
    val checkedAt: Long = 0L,
    val downloading: Boolean = false,
    val progress: Float = 0f,
    val downloaded: Boolean = false,
    val dismissedVersion: String? = null,
)

/**
 * Pembaruan dari GitHub Releases (periyad1/PY-Droid).
 * APK diunduh lewat DownloadManager Android. PY-Droid sengaja TIDAK punya izin memasang aplikasi
 * (Play Protect memblokir aplikasi sideload dengan izin itu), jadi pemasangan dibuka dari Unduhan/notifikasi.
 */
object Updater {
    private const val API = "https://api.github.com/repos/periyad1/PY-Droid/releases/latest"
    private const val LIST_API = "https://api.github.com/repos/periyad1/PY-Droid/releases?per_page=5"
    private const val RELEASE_PREFIX = "https://github.com/periyad1/py-droid/releases/download/"
    val state = MutableStateFlow(UpdateState())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun currentVersion(ctx: Context): String = try {
        ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "0"
    } catch (_: Throwable) {
        "0"
    }

    /** true jika [remote] lebih baru dari [local] (format 1.2.3; versi dev dianggap lama). */
    fun isNewer(remote: String, local: String): Boolean {
        fun parts(v: String): List<Int> =
            v.removePrefix("v").substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
        val a = parts(remote)
        val b = parts(local)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        // Angka sama: rilis final lebih baru dari versi uji; uji2 lebih baru dari uji1
        val rs = remote.substringAfter('-', "")
        val ls = local.substringAfter('-', "")
        if (ls.startsWith("uji")) {
            if (rs.isEmpty()) return true
            if (rs.startsWith("uji")) return (rs.filter { it.isDigit() }.toIntOrNull() ?: 0) > (ls.filter { it.isDigit() }.toIntOrNull() ?: 0)
        }
        return local.contains("-dev") || local.contains("-local")
    }

    fun hasUpdate(ctx: Context): Boolean = state.value.latest?.let { isNewer(it.version, currentVersion(ctx)) } == true

    /** Cek otomatis paling sering tiap 6 jam. */
    fun autoCheck(ctx: Context) {
        if (System.currentTimeMillis() - state.value.checkedAt > 6 * 3600_000L) check(ctx)
    }

    fun check(ctx: Context) {
        if (state.value.checking) return
        scope.launch {
            state.update { it.copy(checking = true, error = null) }
            try {
                // Versi uji juga melihat rilis uji (prerelease); versi resmi hanya rilis resmi terbaru
                val tester = currentVersion(ctx).contains("-uji")
                val c = URL(if (tester) LIST_API else API).openConnection() as HttpURLConnection
                c.connectTimeout = 8000
                c.readTimeout = 8000
                c.setRequestProperty("Accept", "application/vnd.github+json")
                val body = c.inputStream.bufferedReader().use { it.readText() }
                val json = if (tester) org.json.JSONArray(body).getJSONObject(0) else JSONObject(body)
                c.disconnect()
                val assets = json.getJSONArray("assets")
                var url = ""
                var size = 0L
                for (i in 0 until assets.length()) {
                    val a = assets.getJSONObject(i)
                    val u = a.getString("browser_download_url")
                    // Hanya APK resmi dari rilis repo ini (tolak URL lain bila API dimanipulasi)
                    if (a.getString("name").let { it.startsWith("PY-Droid-") && it.endsWith(".apk") } &&
                        u.lowercase().startsWith(RELEASE_PREFIX)
                    ) {
                        url = u; size = a.optLong("size"); break
                    }
                }
                val rel = ReleaseInfo(
                    version = json.getString("tag_name").removePrefix("v"),
                    notes = json.optString("body", ""),
                    url = url,
                    size = size,
                )
                state.update { it.copy(checking = false, latest = rel, checkedAt = System.currentTimeMillis()) }
            } catch (e: Throwable) {
                state.update {
                    it.copy(checking = false, error = tr("Gagal memeriksa: ${e.message}", "Check failed: ${e.message}"))
                }
            }
        }
    }

    fun dismiss() = state.update { it.copy(dismissedVersion = it.latest?.version) }

    private fun fileName(v: String) = "PY-Droid-$v.apk"

    fun download(ctx: Context) {
        val rel = state.value.latest ?: return
        if (rel.url.isEmpty() || state.value.downloading) return
        val app = ctx.applicationContext
        runCatching {
            File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), fileName(rel.version)).delete()
        }
        val dm = app.getSystemService(DownloadManager::class.java)
        val req = DownloadManager.Request(Uri.parse(rel.url))
            .setTitle("PY-Droid ${rel.version}")
            .setDescription(tr("Ketuk untuk memasang pembaruan", "Tap to install the update"))
            .setMimeType("application/vnd.android.package-archive")
            .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName(rel.version))
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
        val id = dm.enqueue(req)
        state.update { it.copy(downloading = true, progress = 0f, downloaded = false, error = null) }
        scope.launch {
            while (isActive) {
                delay(400)
                dm.query(DownloadManager.Query().setFilterById(id))?.use { cur ->
                    if (!cur.moveToFirst()) return@use
                    val st = cur.getInt(cur.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                    val done = cur.getLong(cur.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                    val total = cur.getLong(cur.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                    when (st) {
                        DownloadManager.STATUS_SUCCESSFUL -> {
                            val f = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), fileName(rel.version))
                            if (signatureMatches(app, f) == false) {
                                runCatching { f.delete() }
                                state.update {
                                    it.copy(
                                        downloading = false, downloaded = false,
                                        error = tr("Tanda tangan APK tidak cocok dengan PY-Droid resmi. File dihapus demi keamanan.",
                                            "The APK signature doesn't match official PY-Droid. The file was deleted for safety."),
                                    )
                                }
                            } else {
                                state.update { it.copy(downloading = false, downloaded = true, progress = 1f) }
                                if (!SelfInstaller.install(app, f)) openInstaller(app)
                            }
                        }
                        DownloadManager.STATUS_FAILED -> state.update {
                            it.copy(downloading = false, error = tr("Unduhan gagal", "Download failed"))
                        }
                        else -> if (total > 0) state.update { it.copy(progress = done.toFloat() / total) }
                    }
                }
                val s = state.value
                if (!s.downloading) break
            }
        }
    }

    /**
     * Cocokkan tanda tangan APK unduhan dengan PY-Droid yang terpasang (termasuk riwayat rotasi kunci).
     * true = cocok, false = TIDAK cocok (palsu/salah), null = tidak bisa diperiksa (Android tetap memeriksa saat memasang).
     */
    fun signatureMatches(ctx: Context, apk: File): Boolean? = try {
        if (!apk.canRead()) null else {
            val pm = ctx.packageManager
            val flag = android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES
            val info = pm.getPackageArchiveInfo(apk.absolutePath, flag)
            val si = info?.signingInfo
            if (info == null || si == null) null
            else if (info.packageName != ctx.packageName) false
            else {
                val apkCerts = ArrayList<ByteArray>()
                si.signingCertificateHistory?.forEach { sig: android.content.pm.Signature -> apkCerts.add(sig.toByteArray()) }
                si.apkContentsSigners?.forEach { sig: android.content.pm.Signature -> apkCerts.add(sig.toByteArray()) }
                val mine = ArrayList<ByteArray>()
                pm.getPackageInfo(ctx.packageName, flag).signingInfo?.apkContentsSigners?.forEach { sig: android.content.pm.Signature -> mine.add(sig.toByteArray()) }
                if (mine.isEmpty()) null else mine.any { m -> apkCerts.any { it.contentEquals(m) } }
            }
        }
    } catch (_: Throwable) { null }

    /** Buka daftar Unduhan; mengetuk APK di sana memasangnya (sumber pemasangan = Unduhan/My Files). */
    fun openInstaller(ctx: Context) {
        try {
            ctx.startActivity(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Throwable) {
        }
    }
}
