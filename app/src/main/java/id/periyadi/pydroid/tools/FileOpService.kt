package id.periyadi.pydroid.tools

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import id.periyadi.pydroid.MainActivity
import id.periyadi.pydroid.R
import id.periyadi.pydroid.util.bytes
import id.periyadi.pydroid.util.tr
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Notifikasi untuk proses salin/pindah yang sedang berjalan, dengan tombol Jeda/Lanjutkan dan Batal.
 * Layanan latar (dataSync) menjaga proses tetap hidup walau PY-Droid ditutup; berhenti sendiri setelah selesai.
 */
class FileOpService : Service() {
    companion object {
        private const val CH = "file_ops"
        private const val CH_DONE = "file_ops_done"
        private const val ID = 4207
        private const val ID_DONE = 4208
        private const val ACT_PAUSE = "id.periyadi.pydroid.fileop.PAUSE"
        private const val ACT_CANCEL = "id.periyadi.pydroid.fileop.CANCEL"

        fun start(ctx: Context) {
            runCatching { ContextCompat.startForegroundService(ctx, Intent(ctx, FileOpService::class.java)) }
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CH, tr("Proses salin/pindah", "Copy/move progress"), NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) },
        )
        nm.createNotificationChannel(NotificationChannel(CH_DONE, tr("Salin/pindah selesai", "Copy/move finished"), NotificationManager.IMPORTANCE_DEFAULT))
        runCatching {
            ServiceCompat.startForeground(
                this, ID, build(FileOps.progress.value, FileOps.paused.value),
                if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0,
            )
        }.onFailure { stopSelf(); return }

        // Perbarui notifikasi (maks. ~2x per detik)
        scope.launch {
            combine(FileOps.progress, FileOps.paused, FileOps.conflict) { p, z, _ -> p to z }.collect { (p, z) ->
                if (FileOps.running.value) nm.notify(ID, build(p, z))
                delay(500)
            }
        }
        // Selesai → notifikasi hasil, lalu berhenti
        scope.launch {
            FileOps.running.first { !it }
            val r = FileOps.result.value
            if (r != null) nm.notify(ID_DONE, done(r))
            ServiceCompat.stopForeground(this@FileOpService, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACT_PAUSE -> FileOps.togglePause()
            ACT_CANCEL -> FileOps.cancel()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun openApp() = PendingIntent.getActivity(
        this, 4210,
        Intent(this, MainActivity::class.java).putExtra(MainActivity.EXTRA_TOOL, "FILES")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun action(act: String, req: Int) = PendingIntent.getService(
        this, req, Intent(this, FileOpService::class.java).setAction(act), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun build(p: OpProgress?, paused: Boolean) = NotificationCompat.Builder(this, CH)
        .setSmallIcon(R.drawable.ic_stat_py)
        .setContentTitle(
            when {
                FileOps.conflict.value != null -> tr("Perlu keputusan: nama sudah ada", "Decision needed: name already exists")
                p == null -> tr("Menyiapkan…", "Preparing…")
                paused -> tr("Dijeda · ", "Paused · ") + p.label
                else -> p.label + tr(" file…", " files…")
            } + (p?.fraction?.let { "  ${(it * 100).toInt()}%" } ?: ""),
        )
        .setContentText(
            p?.let {
                listOfNotNull(
                    if (it.total > 0) "${it.done}/${it.total}" else null,
                    if (it.bytesTotal > 0) "${it.bytesDone.bytes()} / ${it.bytesTotal.bytes()}" else null,
                    it.current.takeIf { c -> c.isNotBlank() },
                ).joinToString(" · ")
            } ?: "",
        )
        .setProgress(100, ((p?.fraction ?: 0f) * 100).toInt(), p?.fraction == null)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setSilent(true)
        .setCategory(NotificationCompat.CATEGORY_PROGRESS)
        .setContentIntent(openApp())
        .addAction(0, if (paused) tr("Lanjutkan", "Resume") else tr("Jeda", "Pause"), action(ACT_PAUSE, 4211))
        .addAction(0, tr("Batal", "Cancel"), action(ACT_CANCEL, 4212))
        .build()

    private fun done(r: OpResult) = NotificationCompat.Builder(this, CH_DONE)
        .setSmallIcon(R.drawable.ic_stat_py)
        .setContentTitle(
            when {
                r.cancelled -> tr("Dibatalkan", "Cancelled")
                r.error != null || r.fail > 0 -> tr("Selesai dengan kendala", "Finished with problems")
                else -> tr("Selesai", "Finished")
            },
        )
        .setContentText(
            when {
                r.error is VolAccess.NeedGrant -> tr("Buka PY-Droid untuk memberi izin akses memori", "Open PY-Droid to grant storage access")
                r.cancelled -> tr("${r.ok} item sudah selesai sebelum dibatalkan", "${r.ok} items finished before cancelling")
                r.fail > 0 -> tr("${r.ok} berhasil, ${r.fail} gagal", "${r.ok} done, ${r.fail} failed") + (FileOps.lastError?.let { " — $it" } ?: "")
                else -> tr("${r.ok} item berhasil", "${r.ok} items done") +
                    (if (FileOps.skipped > 0) tr(", ${FileOps.skipped} dilewati", ", ${FileOps.skipped} skipped") else "")
            },
        )
        .setAutoCancel(true)
        .setContentIntent(openApp())
        .build()
}
