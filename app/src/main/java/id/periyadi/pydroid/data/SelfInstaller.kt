package id.periyadi.pydroid.data

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import id.periyadi.pydroid.util.tr
import kotlinx.coroutines.flow.update
import java.io.File

/**
 * Pemasangan pembaruan langsung dari dalam PY-Droid lewat PackageInstaller (cara resmi Android).
 * Android tetap menampilkan dialog konfirmasi "Perbarui"; di Android 12+ dialog bisa dilewati
 * bila PY-Droid sendiri yang terakhir memasang dirinya.
 */
object SelfInstaller {
    const val ACTION = "id.periyadi.pydroid.INSTALL_STATUS"

    /** false = tidak bisa memasang langsung (pakai cara lama: buka daftar Unduhan). */
    fun install(ctx: Context, apk: File): Boolean {
        if (!apk.canRead()) return false
        val pm = ctx.packageManager
        if (!pm.canRequestPackageInstalls()) {
            Updater.state.update {
                it.copy(error = tr("Izinkan PY-Droid memasang pembaruan (sekali saja), lalu kembali dan ketuk \"Pasang sekarang\".",
                    "Allow PY-Droid to install updates (one time), then come back and tap \"Install now\"."))
            }
            runCatching {
                ctx.startActivity(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
            return true
        }
        return try {
            val pi = pm.packageInstaller
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setAppPackageName(ctx.packageName)
                setSize(apk.length())
                if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
            val id = pi.createSession(params)
            pi.openSession(id).use { s ->
                s.openWrite("base.apk", 0, apk.length()).use { out ->
                    apk.inputStream().use { it.copyTo(out, 256 * 1024) }
                    s.fsync(out)
                }
                val cb = Intent(ctx, InstallReceiver::class.java).setAction(ACTION).setPackage(ctx.packageName)
                val pending = PendingIntent.getBroadcast(
                    ctx, id, cb, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
                )
                s.commit(pending.intentSender)
            }
            true
        } catch (e: Throwable) {
            Updater.state.update { it.copy(error = tr("Pemasangan langsung gagal: ${e.message}", "Direct install failed: ${e.message}")) }
            false
        }
    }

    /** Pemasangan dari file yang sudah diunduh (tombol "Pasang sekarang"). */
    fun installDownloaded(ctx: Context, apk: File): Boolean =
        if (Updater.signatureMatches(ctx, apk) == false) false else install(ctx, apk)
}

class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action != SelfInstaller.ACTION) return
        when (val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm: Intent? = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                else intent.getParcelableExtra(Intent.EXTRA_INTENT)
                confirm?.let { runCatching { ctx.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
            }
            PackageInstaller.STATUS_SUCCESS -> Unit // proses PY-Droid diganti versi baru
            else -> {
                val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "status $status"
                if (status != PackageInstaller.STATUS_FAILURE_ABORTED) {
                    Updater.state.update { it.copy(error = tr("Pemasangan gagal: $msg", "Install failed: $msg")) }
                    Toast.makeText(ctx, tr("Pembaruan gagal dipasang", "Update failed to install"), Toast.LENGTH_LONG).show()
                }
            }
        }
    }
}
