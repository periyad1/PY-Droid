package id.periyadi.pydroid.battery

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import id.periyadi.pydroid.MainActivity
import id.periyadi.pydroid.R
import id.periyadi.pydroid.data.AppSettings
import id.periyadi.pydroid.util.tr
import id.periyadi.pydroid.widget.WidgetUpdater
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Pemantau baterai ringan: hanya bereaksi pada siaran perubahan baterai dari sistem
 * (tanpa polling), mencatat riwayat, memberi peringatan batas isi & suhu, dan memperbarui widget.
 */
class BatteryService : Service() {

    companion object {
        val running = MutableStateFlow(false)
        private const val CH_FG = "battery_monitor"
        private const val CH_ALERT = "battery_alert"
        private const val ID_FG = 51
        private const val ID_LIMIT = 52
        private const val ID_TEMP = 53
        private const val ACTION_STOP = "id.periyadi.pydroid.battery.STOP"

        fun start(ctx: Context) = ContextCompat.startForegroundService(ctx, Intent(ctx, BatteryService::class.java))
        fun stop(ctx: Context) = ctx.stopService(Intent(ctx, BatteryService::class.java))

        /** Jalankan bila pemantau baterai ATAU Penjaga Suhu aktif; hentikan bila keduanya mati. */
        fun sync(ctx: Context) {
            if (needed(ctx)) runCatching { start(ctx) } else if (running.value) stop(ctx)
        }

        /** Layanan perlu jalan bila pemantau baterai, Penjaga Suhu, atau widget real-time (dengan widget terpasang) aktif. */
        fun needed(ctx: Context): Boolean {
            val p = AppSettings.prefs.value
            return p.batteryGuard || p.thermalGuard ||
                (p.widgetLive && runCatching { WidgetUpdater.hasWidgets(ctx) }.getOrDefault(false))
        }
        private const val ID_THERMAL = 54
    }

    private var limitNotified = false
    private var tempNotifiedAt = 0L
    private val handler = Handler(Looper.getMainLooper())
    private val worker = java.util.concurrent.Executors.newSingleThreadExecutor()
    private val sampler by lazy { id.periyadi.pydroid.data.Sampler(this) }
    private val thermalTick = object : Runnable {
        override fun run() {
            if (AppSettings.prefs.value.thermalGuard) worker.execute {
                runCatching {
                    val g = id.periyadi.pydroid.thermal.ThermalGuard
                    g.record(sampler.sample())
                    g.check(this@BatteryService)?.let { a -> alert(ID_THERMAL, a.title, a.text, toolTarget = "THERMAL", quiet = a.calm) }
                }
            }
            handler.postDelayed(this, 30_000)
        }
    }
    private val widgetTick = object : Runnable {
        override fun run() {
            val p = AppSettings.prefs.value
            val live = p.widgetLive
            if (!live) {
                runCatching { WidgetUpdater.maybeUpdate(this@BatteryService, null, 55_000) }
            } else if (getSystemService(android.os.PowerManager::class.java)?.isInteractive != false) {
                // Hanya saat layar menyala; sampling di thread pekerja agar UI utama tidak terganggu.
                worker.execute { runCatching { WidgetUpdater.update(this@BatteryService, null) } }
            }
            handler.postDelayed(this, if (live) p.widgetLiveSec.coerceIn(2, 60) * 1000L else 60_000L)
        }
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) = onBattery(i)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        AppSettings.init(this)
        channels()
        ServiceCompat.startForeground(
            this, ID_FG, fgNotification(null),
            if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0,
        )
        running.value = true
        ContextCompat.registerReceiver(this, receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
        handler.post(widgetTick)
        handler.postDelayed(thermalTick, 2_000)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            AppSettings.update(this) { it.copy(batteryGuard = false, thermalGuard = false, widgetLive = false) }
            stopSelf()
        } else {
            // Panggilan ulang (mis. pengaturan berubah): perbarui judul notifikasi & jadwal widget.
            runCatching {
                ServiceCompat.startForeground(
                    this, ID_FG, fgNotification(null),
                    if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0,
                )
            }
            handler.removeCallbacks(widgetTick)
            handler.post(widgetTick)
        }
        return START_STICKY
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(receiver) }
        handler.removeCallbacks(widgetTick)
        handler.removeCallbacks(thermalTick)
        worker.shutdownNow()
        running.value = false
        super.onDestroy()
    }

    private fun onBattery(i: Intent) {
        val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1).let { l ->
            val sc = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            if (l >= 0 && sc > 0) l * 100 / sc else -1
        }
        if (level < 0) return
        val temp = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f
        val status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        val bm = getSystemService(BatteryManager::class.java)
        val raw = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        val ma = if (raw == Int.MIN_VALUE || raw == 0) null else if (kotlin.math.abs(raw) > 20_000) raw / 1000 else raw
        BatteryLog.record(this, BatSample(System.currentTimeMillis(), level, temp, charging, ma))

        val p = AppSettings.prefs.value
        // Batas isi
        if (charging && level >= p.chargeLimit && !limitNotified && p.chargeLimit < 100) {
            limitNotified = true
            alert(
                ID_LIMIT,
                tr("Baterai sudah ${level}%", "Battery at ${level}%"),
                tr("Batas isi ${p.chargeLimit}% tercapai — cabut pengisi daya agar baterai lebih awet.",
                    "Charge limit ${p.chargeLimit}% reached — unplug to extend battery life."),
            )
        }
        if (!charging || level < p.chargeLimit - 5) limitNotified = false
        // Suhu
        val now = System.currentTimeMillis()
        if (!p.thermalGuard && temp >= p.tempLimit && now - tempNotifiedAt > 15 * 60_000) {
            tempNotifiedAt = now
            alert(
                ID_TEMP,
                tr("Baterai panas: ${"%.1f".format(temp)}°C", "Battery hot: ${"%.1f".format(temp)}°C"),
                tr("Di atas batas ${p.tempLimit}°C. Hentikan game/kamera atau lepas casing & charger sebentar.",
                    "Above ${p.tempLimit}°C. Pause games/camera or remove the case and charger for a while."),
            )
        }
        getSystemService(NotificationManager::class.java).notify(ID_FG, fgNotification("$level% · ${"%.1f".format(temp)}°C"))
    }

    private fun channels() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CH_FG, tr("Pemantau baterai", "Battery monitor"), NotificationManager.IMPORTANCE_MIN).apply { setShowBadge(false) },
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_ALERT, tr("Peringatan baterai", "Battery alerts"), NotificationManager.IMPORTANCE_HIGH),
        )
    }

    private fun fgNotification(text: String?): Notification {
        val open = PendingIntent.getActivity(this, 20, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 21, Intent(this, BatteryService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CH_FG)
            .setSmallIcon(R.drawable.ic_stat_py)
            .setContentTitle(
                AppSettings.prefs.value.let { p ->
                    listOfNotNull(
                        if (p.batteryGuard) tr("Pemantau baterai", "Battery monitor") else null,
                        if (p.thermalGuard) tr("Penjaga Suhu", "Thermal Guard") else null,
                        if (p.widgetLive) tr("Widget real-time", "Live widget") else null,
                    ).ifEmpty { listOf("PY-Droid") }.joinToString(" & ") + tr(" aktif", " on")
                },
            )
            .setContentText(text ?: tr("Mencatat riwayat & memantau batas isi/suhu", "Logging history & watching charge/temperature limits"))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setContentIntent(open)
            .addAction(0, tr("Matikan", "Turn off"), stop)
            .build()
    }

    private fun alert(id: Int, title: String, text: String, toolTarget: String? = null, quiet: Boolean = false) {
        val target = Intent(this, MainActivity::class.java).apply { toolTarget?.let { putExtra(MainActivity.EXTRA_TOOL, it) } }
        val open = PendingIntent.getActivity(this, 22 + id, target, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(this, CH_ALERT)
            .setSmallIcon(R.drawable.ic_stat_py)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setContentIntent(open)
            .setPriority(if (quiet) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_HIGH)
            .setSilent(quiet)
            .build()
        runCatching { getSystemService(NotificationManager::class.java).notify(id, n) }
    }
}

/** Menyalakan kembali pemantau setelah HP dinyalakan ulang (bila diaktifkan). */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        AppSettings.init(ctx)
        if (BatteryService.needed(ctx)) runCatching { BatteryService.start(ctx) }
    }
}
