package id.periyadi.pydroid.overlay

import id.periyadi.pydroid.util.tr
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import id.periyadi.pydroid.MainActivity
import id.periyadi.pydroid.R
import id.periyadi.pydroid.data.Sampler
import id.periyadi.pydroid.data.Snapshot
import id.periyadi.pydroid.util.f1
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** Jendela melayang kecil berisi CPU/RAM/suhu/kecepatan jaringan di atas aplikasi lain. */
class OverlayService : Service() {

    companion object {
        val running = MutableStateFlow(false)
        private const val CHANNEL = "overlay"
        private const val NOTIF_ID = 42
        private const val ACTION_STOP = "id.periyadi.pydroid.overlay.STOP"
        private const val PREFS = "overlay"

        fun start(ctx: Context) {
            ContextCompat.startForegroundService(ctx, Intent(ctx, OverlayService::class.java))
        }

        fun stop(ctx: Context) {
            ctx.stopService(Intent(ctx, OverlayService::class.java))
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var wm: WindowManager
    private var view: TextView? = null
    private lateinit var params: WindowManager.LayoutParams

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
        ServiceCompat.startForeground(
            this, NOTIF_ID, buildNotification(),
            if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0,
        )
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        wm = getSystemService(WindowManager::class.java)
        addOverlay()
        running.value = true
        scope.launch {
            val sampler = Sampler(this@OverlayService)
            while (isActive) {
                val s = withContext(Dispatchers.Default) { sampler.sample() }
                render(s)
                delay(1500)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) stopSelf()
        return START_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        view?.let { runCatching { wm.removeView(it) } }
        view = null
        running.value = false
        super.onDestroy()
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).roundToInt()

    @SuppressLint("ClickableViewAccessibility")
    private fun addOverlay() {
        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        val tv = TextView(this).apply {
            setTextColor(Color.parseColor("#E6E9EF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.MONOSPACE
            setPadding(dp(10), dp(6), dp(10), dp(6))
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(Color.parseColor("#D9101418"))
                setStroke(dp(1), Color.parseColor("#552EC4B6"))
            }
            text = "PY-Droid…"
        }
        params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = prefs.getInt("x", dp(12))
            y = prefs.getInt("y", dp(120))
        }

        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        var moved = false
        tv.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX; downY = e.rawY; startX = params.x; startY = params.y; moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX
                    val dy = e.rawY - downY
                    if (abs(dx) > dp(6) || abs(dy) > dp(6)) moved = true
                    if (moved) {
                        params.x = startX + dx.toInt()
                        params.y = startY + dy.toInt()
                        runCatching { wm.updateViewLayout(tv, params) }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (moved) {
                        prefs.edit().putInt("x", params.x).putInt("y", params.y).apply()
                    } else {
                        startActivity(
                            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                        )
                    }
                    true
                }
                else -> false
            }
        }
        wm.addView(tv, params)
        view = tv
    }

    private fun render(s: Snapshot) {
        val cpu = s.cpuLoad?.let { "${(it * 100).roundToInt()}%" } ?: "–"
        val ram = "${(s.ramUsedFrac * 100).roundToInt()}%"
        view?.text = String.format(
            Locale.US, "CPU %-4s RAM %s\n%s°C  ↓%s ↑%s",
            cpu, ram, f1(s.battery.tempC), short(s.rxRate), short(s.txRate),
        )
    }

    private fun short(bps: Long): String = when {
        bps >= 1_000_000 -> String.format(Locale.US, "%.1fM", bps / 1e6)
        bps >= 1_000 -> "${bps / 1000}K"
        else -> "${bps}B"
    }

    private fun createChannel() {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "Overlay monitor", NotificationManager.IMPORTANCE_MIN).apply {
                    description = tr("Notifikasi wajib saat overlay melayang aktif", "Required notification while the floating overlay is on")
                    setShowBadge(false)
                },
            )
        }
    }

    private fun buildNotification(): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, OverlayService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_py)
            .setContentTitle(tr("Overlay PY-Droid aktif", "PY-Droid overlay is on"))
            .setContentText(tr("Ketuk overlay untuk membuka aplikasi · geser untuk memindahkan", "Tap the overlay to open the app · drag to move it"))
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setContentIntent(open)
            .addAction(0, tr("Matikan", "Turn off"), stop)
            .build()
    }
}
