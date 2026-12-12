package id.periyadi.pydroid.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Build
import android.widget.RemoteViews
import id.periyadi.pydroid.MainActivity
import id.periyadi.pydroid.R
import id.periyadi.pydroid.data.AppSettings
import id.periyadi.pydroid.data.Sampler
import id.periyadi.pydroid.data.Snapshot
import id.periyadi.pydroid.util.bytes
import id.periyadi.pydroid.util.f1
import id.periyadi.pydroid.util.tr
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/** Widget layar utama: CPU, RAM, penyimpanan, baterai & suhu. */
class MonitorWidget : AppWidgetProvider() {

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        WidgetUpdater.update(ctx, null)
    }

    override fun onReceive(ctx: Context, intent: Intent) {
        super.onReceive(ctx, intent)
        if (intent.action == WidgetUpdater.ACTION_REFRESH) WidgetUpdater.update(ctx, null)
    }
}

object WidgetUpdater {
    const val ACTION_REFRESH = "id.periyadi.pydroid.widget.REFRESH"
    private var sampler: Sampler? = null
    private var lastPush = 0L

    fun hasWidgets(ctx: Context): Boolean =
        AppWidgetManager.getInstance(ctx).getAppWidgetIds(ComponentName(ctx, MonitorWidget::class.java)).isNotEmpty()

    /** Perbarui paling sering tiap [minGapMs] (dipanggil dari aplikasi/pemantau). */
    fun maybeUpdate(ctx: Context, s: Snapshot?, minGapMs: Long = 30_000) {
        val now = System.currentTimeMillis()
        if (now - lastPush < minGapMs) return
        if (!hasWidgets(ctx)) return
        update(ctx, s)
    }

    private fun color(f: Float): Int = when {
        f >= 0.85f -> Color.parseColor("#FF6B6B")
        f >= 0.65f -> Color.parseColor("#FFB454")
        else -> Color.parseColor("#2EC4B6")
    }

    fun update(ctx: Context, snap: Snapshot?) {
        val app = ctx.applicationContext
        val mgr = AppWidgetManager.getInstance(app)
        val ids = mgr.getAppWidgetIds(ComponentName(app, MonitorWidget::class.java))
        if (ids.isEmpty()) return
        lastPush = System.currentTimeMillis()
        AppSettings.init(app) // bahasa, bila proses dimulai dari widget
        val s = snap ?: try {
            (sampler ?: Sampler(app).also { sampler = it }).sample()
        } catch (_: Throwable) {
            null
        } ?: return

        val rv = RemoteViews(app.packageName, R.layout.widget_monitor)
        rv.setTextViewText(R.id.w_cpu_label, "CPU")
        rv.setTextViewText(R.id.w_ram_label, "RAM")
        rv.setTextViewText(R.id.w_sto_label, tr("Memori", "Storage"))
        rv.setTextViewText(R.id.w_bat_label, tr("Baterai", "Battery"))

        fun bar(id: Int, valueId: Int, f: Float?, text: String) {
            rv.setProgressBar(id, 100, ((f ?: 0f) * 100).roundToInt(), false)
            rv.setTextViewText(valueId, text)
            if (Build.VERSION.SDK_INT >= 31 && f != null) {
                rv.setColorStateList(id, "setProgressTintList", ColorStateList.valueOf(color(f)))
            }
        }
        bar(R.id.w_cpu_bar, R.id.w_cpu, s.cpuLoad, s.cpuLoad?.let { "${(it * 100).roundToInt()}%" } ?: "–")
        bar(R.id.w_ram_bar, R.id.w_ram, s.ramUsedFrac, "${(s.ramUsedFrac * 100).roundToInt()}%")
        bar(R.id.w_sto_bar, R.id.w_sto, s.storageUsedFrac, "${(s.storageUsedFrac * 100).roundToInt()}%")
        val b = s.battery
        rv.setProgressBar(R.id.w_bat_bar, 100, b.levelPct, false)
        rv.setTextViewText(R.id.w_bat, "${b.levelPct}%")
        if (Build.VERSION.SDK_INT >= 31) {
            val c = if (b.charging) "#7BD88F" else if (b.levelPct <= 15) "#FF6B6B" else "#2EC4B6"
            rv.setColorStateList(R.id.w_bat_bar, "setProgressTintList", ColorStateList.valueOf(Color.parseColor(c)))
        }
        rv.setTextViewText(
            R.id.w_extra,
            "${f1(b.tempC)}°C · ${b.status}" + (b.healthPct?.let { " · " + tr("Kesehatan $it%", "Health $it%") } ?: "") +
                " · ${tr("kosong", "free")} ${s.storageFree.bytes()}",
        )
        rv.setTextViewText(R.id.w_time, SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date()))

        val open = PendingIntent.getActivity(
            app, 10, Intent(app, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        rv.setOnClickPendingIntent(R.id.w_root, open)
        val refresh = PendingIntent.getBroadcast(
            app, 11, Intent(app, MonitorWidget::class.java).setAction(ACTION_REFRESH),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        rv.setOnClickPendingIntent(R.id.w_refresh, refresh)
        mgr.updateAppWidget(ids, rv)
    }

    /** Minta launcher menambahkan widget (One UI menampilkan dialog "Tambahkan ke layar Beranda"). */
    fun requestPin(ctx: Context): Boolean {
        val mgr = AppWidgetManager.getInstance(ctx)
        if (!mgr.isRequestPinAppWidgetSupported) return false
        return mgr.requestPinAppWidget(ComponentName(ctx, MonitorWidget::class.java), null, null)
    }
}
