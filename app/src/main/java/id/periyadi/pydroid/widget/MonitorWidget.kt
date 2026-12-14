package id.periyadi.pydroid.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Bundle
import android.widget.RemoteViews
import id.periyadi.pydroid.MainActivity
import id.periyadi.pydroid.R
import id.periyadi.pydroid.battery.BatteryService
import id.periyadi.pydroid.data.AppSettings
import id.periyadi.pydroid.data.Sampler
import id.periyadi.pydroid.data.Snapshot
import id.periyadi.pydroid.data.ThermalZone
import id.periyadi.pydroid.util.bytes
import id.periyadi.pydroid.util.f1
import id.periyadi.pydroid.util.rate
import id.periyadi.pydroid.util.tr
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/** Widget ringkas (4×2): CPU, RAM, penyimpanan, baterai & suhu. */
class MonitorWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) = WidgetUpdater.update(ctx, null)
    override fun onReceive(ctx: Context, intent: Intent) {
        super.onReceive(ctx, intent)
        WidgetUpdater.onReceive(ctx, intent)
    }
    override fun onEnabled(ctx: Context) = WidgetUpdater.syncService(ctx)
    override fun onDisabled(ctx: Context) = WidgetUpdater.syncService(ctx)
}

/** Widget lengkap (4×3): cincin CPU/RAM/memori/baterai, suhu, jaringan + grafik lalu lintas. */
class DashboardWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) = WidgetUpdater.update(ctx, null)
    override fun onReceive(ctx: Context, intent: Intent) {
        super.onReceive(ctx, intent)
        WidgetUpdater.onReceive(ctx, intent)
    }
    override fun onAppWidgetOptionsChanged(ctx: Context, mgr: AppWidgetManager, id: Int, o: Bundle) = WidgetUpdater.update(ctx, null)
    override fun onEnabled(ctx: Context) = WidgetUpdater.syncService(ctx)
    override fun onDisabled(ctx: Context) = WidgetUpdater.syncService(ctx)
}

object WidgetUpdater {
    const val ACTION_REFRESH = "id.periyadi.pydroid.widget.REFRESH"
    private const val HIST = 60
    private var sampler: Sampler? = null
    private var lastPush = 0L
    private val rxHist = ArrayDeque<Float>()
    private val txHist = ArrayDeque<Float>()
    private var zones: List<ThermalZone> = emptyList()
    private var zonesAt = 0L

    private fun ids(ctx: Context, cls: Class<*>): IntArray =
        AppWidgetManager.getInstance(ctx).getAppWidgetIds(ComponentName(ctx, cls))

    fun hasWidgets(ctx: Context): Boolean =
        ids(ctx, MonitorWidget::class.java).isNotEmpty() || ids(ctx, DashboardWidget::class.java).isNotEmpty()

    fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action != ACTION_REFRESH) return
        update(ctx, null)
        // Ketukan pada widget = interaksi pengguna → boleh menyalakan layanan real-time.
        syncService(ctx)
    }

    fun syncService(ctx: Context) {
        runCatching { AppSettings.init(ctx.applicationContext); BatteryService.sync(ctx.applicationContext) }
    }

    private fun liveGapMs(): Long = AppSettings.prefs.value.widgetLiveSec.coerceIn(2, 60) * 1000L - 300

    /** Dipanggil dari aplikasi (tiap detik) / layanan. Mencatat riwayat, lalu mendorong pembaruan bila jeda terpenuhi. */
    fun maybeUpdate(ctx: Context, s: Snapshot?, minGapMs: Long = 30_000) {
        if (!hasWidgets(ctx)) return
        if (s != null) record(s)
        val gap = if (AppSettings.prefs.value.widgetLive) minOf(minGapMs, liveGapMs()) else minGapMs
        if (System.currentTimeMillis() - lastPush < gap) return
        update(ctx, s, recorded = s != null)
    }

    @Synchronized
    private fun record(s: Snapshot) {
        rxHist.addLast(s.rxRate.toFloat()); txHist.addLast(s.txRate.toFloat())
        while (rxHist.size > HIST) rxHist.removeFirst()
        while (txHist.size > HIST) txHist.removeFirst()
    }

    private fun color(f: Float): Int = when {
        f >= 0.85f -> Color.parseColor("#FF6B6B")
        f >= 0.65f -> Color.parseColor("#FFB454")
        else -> Color.parseColor("#2EC4B6")
    }

    private fun batColor(level: Int, charging: Boolean) =
        Color.parseColor(if (charging) "#7BD88F" else if (level <= 15) "#FF6B6B" else if (level <= 30) "#FFB454" else "#2EC4B6")

    private fun tempColor(c: Float) = Color.parseColor(if (c >= 42f) "#FF6B6B" else if (c >= 38f) "#FFB454" else "#F2F4F7")

    @Synchronized
    fun update(ctx: Context, snap: Snapshot?, recorded: Boolean = false) {
        val app = ctx.applicationContext
        val mgr = AppWidgetManager.getInstance(app)
        val small = ids(app, MonitorWidget::class.java)
        val full = ids(app, DashboardWidget::class.java)
        if (small.isEmpty() && full.isEmpty()) return
        lastPush = System.currentTimeMillis()
        AppSettings.init(app) // bahasa, bila proses dimulai dari widget
        val s = snap ?: try {
            (sampler ?: Sampler(app).also { sampler = it }).sample()
        } catch (_: Throwable) {
            null
        } ?: return
        if (!recorded) record(s)
        if (small.isNotEmpty()) runCatching { mgr.updateAppWidget(small, compact(app, s)) }
        if (full.isNotEmpty()) {
            val extra = runCatching { extras(app, s) }.getOrNull() ?: Extras(null, tr("Jaringan", "Network"), null)
            for (id in full) runCatching { mgr.updateAppWidget(id, dashboard(app, s, extra, mgr.getAppWidgetOptions(id))) }
        }
    }

    private fun live(): Boolean = AppSettings.prefs.value.widgetLive && BatteryService.running.value

    private fun clock(): String = SimpleDateFormat(if (live()) "HH:mm:ss" else "HH:mm", Locale.getDefault()).format(Date())

    private fun openApp(app: Context, req: Int, tool: String? = null) = PendingIntent.getActivity(
        app, req,
        Intent(app, MainActivity::class.java).apply {
            if (tool != null) { putExtra(MainActivity.EXTRA_TOOL, tool); flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP }
        },
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun refreshIntent(app: Context, cls: Class<*>, req: Int) = PendingIntent.getBroadcast(
        app, req, Intent(app, cls).setAction(ACTION_REFRESH), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    // ---------- Widget ringkas ----------
    private fun compact(app: Context, s: Snapshot): RemoteViews {
        val rv = RemoteViews(app.packageName, R.layout.widget_monitor)
        rv.setTextViewText(R.id.w_cpu_label, "CPU")
        rv.setTextViewText(R.id.w_ram_label, "RAM")
        rv.setTextViewText(R.id.w_sto_label, tr("Memori", "Storage"))
        rv.setTextViewText(R.id.w_bat_label, tr("Baterai", "Battery"))

        fun bar(id: Int, valueId: Int, f: Float?, text: String) {
            rv.setProgressBar(id, 100, ((f ?: 0f) * 100).roundToInt(), false)
            rv.setTextViewText(valueId, text)
            if (Build.VERSION.SDK_INT >= 31 && f != null) rv.setColorStateList(id, "setProgressTintList", ColorStateList.valueOf(color(f)))
        }
        bar(R.id.w_cpu_bar, R.id.w_cpu, s.cpuLoad, s.cpuLoad?.let { "${(it * 100).roundToInt()}%" } ?: "–")
        bar(R.id.w_ram_bar, R.id.w_ram, s.ramUsedFrac, "${(s.ramUsedFrac * 100).roundToInt()}%")
        bar(R.id.w_sto_bar, R.id.w_sto, s.storageUsedFrac, "${(s.storageUsedFrac * 100).roundToInt()}%")
        val b = s.battery
        rv.setProgressBar(R.id.w_bat_bar, 100, b.levelPct, false)
        rv.setTextViewText(R.id.w_bat, "${b.levelPct}%")
        if (Build.VERSION.SDK_INT >= 31) rv.setColorStateList(R.id.w_bat_bar, "setProgressTintList", ColorStateList.valueOf(batColor(b.levelPct, b.charging)))
        rv.setTextViewText(
            R.id.w_extra,
            "${f1(b.tempC)}°C · ${b.status}" + (b.healthPct?.let { " · " + tr("Kesehatan $it%", "Health $it%") } ?: "") +
                " · ${tr("kosong", "free")} ${s.storageFree.bytes()}",
        )
        rv.setTextViewText(R.id.w_time, clock() + if (live()) "  ● LIVE" else "")
        rv.setOnClickPendingIntent(R.id.w_root, openApp(app, 10))
        rv.setOnClickPendingIntent(R.id.w_refresh, refreshIntent(app, MonitorWidget::class.java, 11))
        return rv
    }

    // ---------- Widget lengkap ----------
    private class Extras(val cpuTemp: Float?, val netType: String, val signal: String?)

    private fun extras(app: Context, s: Snapshot): Extras {
        val now = System.currentTimeMillis()
        if (s.thermalZones.isNotEmpty()) { zones = s.thermalZones; zonesAt = now }
        else if (now - zonesAt > 5_000) {
            zonesAt = now
            zones = runCatching { (sampler ?: Sampler(app).also { sampler = it }).sample(includeZones = true).thermalZones }.getOrDefault(zones)
        }
        val keys = listOf("cpu", "tsens", "soc", "big", "little", "mid", "apc", "cluster")
        val cpuT = zones.filter { z -> keys.any { z.name.lowercase().contains(it) } }.maxOfOrNull { it.tempC }

        val cm = app.getSystemService(ConnectivityManager::class.java)
        val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
        val type = when {
            caps == null -> tr("Offline", "Offline")
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> tr("Seluler", "Mobile")
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> tr("Terhubung", "Online")
        } + if (caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true) " · VPN" else ""
        val sig = caps?.signalStrength?.takeIf { it != Int.MIN_VALUE && it < 0 }?.let { "$it dBm" }
        return Extras(cpuT, type, sig)
    }

    private fun thermalText(st: Int) = when (st) {
        0 -> tr("Normal", "Normal")
        1 -> tr("Hangat", "Light")
        2 -> tr("Sedang", "Moderate")
        3 -> tr("Panas", "Severe")
        4 -> tr("Kritis", "Critical")
        5 -> tr("Darurat", "Emergency")
        6 -> "Shutdown"
        else -> "–"
    }

    private fun uptime(ms: Long): String {
        val m = ms / 60_000
        val d = m / 1440; val h = (m % 1440) / 60; val mm = m % 60
        return when {
            d > 0 -> tr("${d}h ${h}j", "${d}d ${h}h")
            h > 0 -> tr("${h}j ${mm}m", "${h}h ${mm}m")
            else -> "${mm}m"
        }
    }

    private fun dashboard(app: Context, s: Snapshot, x: Extras, opts: Bundle?): RemoteViews {
        val rv = RemoteViews(app.packageName, R.layout.widget_dashboard)
        val isLive = live()
        rv.setTextViewText(R.id.d_live, if (isLive) "● LIVE" else "")
        rv.setTextViewText(R.id.d_time, clock())

        fun ring(k: String, frac: Float?, value: String, label: String, sub: String, c: Int) {
            val res = app.resources; val pkg = app.packageName
            val ringId = res.getIdentifier("d_${k}_ring", "id", pkg)
            rv.setProgressBar(ringId, 100, ((frac ?: 0f) * 100).roundToInt().coerceIn(0, 100), false)
            if (Build.VERSION.SDK_INT >= 31) rv.setColorStateList(ringId, "setProgressTintList", ColorStateList.valueOf(c))
            rv.setTextViewText(res.getIdentifier("d_$k", "id", pkg), value)
            rv.setTextViewText(res.getIdentifier("d_${k}_label", "id", pkg), label)
            rv.setTextViewText(res.getIdentifier("d_${k}_sub", "id", pkg), sub)
        }
        val ghz = s.cores.mapNotNull { it.curKHz }.maxOrNull()?.let { String.format(Locale.US, "%.1f GHz", it / 1_000_000.0) } ?: ""
        ring("cpu", s.cpuLoad, s.cpuLoad?.let { "${(it * 100).roundToInt()}%" } ?: "–", "CPU", ghz, color(s.cpuLoad ?: 0f))
        ring("ram", s.ramUsedFrac, "${(s.ramUsedFrac * 100).roundToInt()}%", "RAM",
            "${(s.ramTotal - s.ramAvail).bytes()}", color(s.ramUsedFrac))
        ring("sto", s.storageUsedFrac, "${(s.storageUsedFrac * 100).roundToInt()}%", tr("Memori", "Storage"),
            "${s.storageFree.bytes()} ${tr("sisa", "free")}", color(s.storageUsedFrac))
        val b = s.battery
        val ma = b.currentMa?.takeIf { it != 0 }?.let { (if (it > 0) "+" else "") + "$it mA" } ?: b.status
        ring("bat", b.levelPct / 100f, "${b.levelPct}%", (if (b.charging) "⚡ " else "") + tr("Baterai", "Battery"), ma,
            batColor(b.levelPct, b.charging))

        // Suhu
        rv.setTextViewText(R.id.d_temp_title, "🌡 " + tr("Suhu baterai", "Battery temp"))
        rv.setTextViewText(R.id.d_temp, "${f1(b.tempC)}°C")
        rv.setTextColor(R.id.d_temp, tempColor(b.tempC))
        rv.setTextViewText(
            R.id.d_temp_sub,
            (x.cpuTemp?.let { "CPU ${f1(it)}°C · " } ?: "") + thermalText(s.thermalStatus),
        )
        // Jaringan
        rv.setTextViewText(R.id.d_net_title, "⇅ " + x.netType)
        rv.setTextViewText(R.id.d_net, "↓ " + rate(s.rxRate))
        rv.setTextViewText(R.id.d_net_sub, "↑ " + rate(s.txRate) + (x.signal?.let { " · $it" } ?: ""))

        // Grafik lalu lintas
        val d = app.resources.displayMetrics.density
        val wDp = opts?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)?.takeIf { it > 0 } ?: 300
        val hDp = opts?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)?.takeIf { it > 0 } ?: 230
        val graphHDp = (hDp - 196).coerceIn(24, 120)
        val scale = minOf(d, 2.5f)
        val gw = ((wDp - 28) * scale).roundToInt().coerceIn(200, 820)
        val gh = (graphHDp * scale).roundToInt().coerceIn(40, 300)
        runCatching { rv.setImageViewBitmap(R.id.d_graph, graph(gw, gh, scale)) }

        rv.setTextViewText(
            R.id.d_foot,
            tr("Aktif ", "Up ") + uptime(s.uptimeMs) +
                " · ↓ ${(s.rxTotal).bytes()} ↑ ${(s.txTotal).bytes()}" +
                (b.healthPct?.let { " · " + tr("Kesehatan $it%", "Health $it%") } ?: ""),
        )

        rv.setOnClickPendingIntent(R.id.d_root, openApp(app, 30))
        rv.setOnClickPendingIntent(R.id.d_temp_card, openApp(app, 31, "THERMAL"))
        rv.setOnClickPendingIntent(R.id.d_net_card, openApp(app, 32, "SPEED"))
        rv.setOnClickPendingIntent(R.id.d_refresh, refreshIntent(app, DashboardWidget::class.java, 33))
        return rv
    }

    @Synchronized
    private fun graph(w: Int, h: Int, d: Float): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val rx = rxHist.toList(); val tx = txHist.toList()
        val max = maxOf(rx.maxOrNull() ?: 0f, tx.maxOrNull() ?: 0f, 8 * 1024f)
        val top = 12f * d
        val gh = h - top - 2f * d

        val grid = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x22FFFFFF; strokeWidth = d; style = Paint.Style.STROKE
            pathEffect = DashPathEffect(floatArrayOf(4 * d, 4 * d), 0f)
        }
        for (i in 0..2) { val y = top + gh * i / 2f; c.drawLine(0f, y, w.toFloat(), y, grid) }

        fun path(v: List<Float>, close: Boolean): Path {
            val p = Path()
            if (v.isEmpty()) return p
            val step = w / (HIST - 1f)
            val x0 = w - (v.size - 1) * step
            v.forEachIndexed { i, f ->
                val x = x0 + i * step
                val y = top + gh * (1f - (f / max).coerceIn(0f, 1f))
                if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
            }
            if (close) { p.lineTo(w.toFloat(), top + gh); p.lineTo(x0, top + gh); p.close() }
            return p
        }
        if (rx.size >= 2) {
            c.drawPath(path(rx, true), Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(0f, top, 0f, top + gh, 0x802EC4B6.toInt(), 0x002EC4B6, Shader.TileMode.CLAMP)
            })
            c.drawPath(path(rx, false), Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#2EC4B6"); style = Paint.Style.STROKE; strokeWidth = 1.6f * d; strokeJoin = Paint.Join.ROUND
            })
        }
        if (tx.size >= 2) c.drawPath(path(tx, false), Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#B39DFF"); style = Paint.Style.STROKE; strokeWidth = 1.4f * d; strokeJoin = Paint.Join.ROUND
        })
        val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#6B7380"); textSize = 9f * d }
        c.drawText(tr("Lalu lintas · maks ", "Traffic · max ") + rate(max.toLong()), 0f, 9f * d, txt)
        val lg = tr("■ unduh  ■ unggah", "■ down  ■ up")
        val lw = txt.measureText(lg)
        txt.color = Color.parseColor("#2EC4B6")
        val downW = txt.measureText(tr("■ unduh  ", "■ down  "))
        c.drawText(tr("■ unduh  ", "■ down  "), w - lw, 9f * d, txt)
        txt.color = Color.parseColor("#B39DFF")
        c.drawText(tr("■ unggah", "■ up"), w - lw + downW, 9f * d, txt)
        return bmp
    }

    /** Minta launcher menambahkan widget (One UI menampilkan dialog "Tambahkan ke layar Beranda"). */
    fun requestPin(ctx: Context, full: Boolean = false): Boolean {
        val mgr = AppWidgetManager.getInstance(ctx)
        if (!mgr.isRequestPinAppWidgetSupported) return false
        val cls = if (full) DashboardWidget::class.java else MonitorWidget::class.java
        return mgr.requestPinAppWidget(ComponentName(ctx, cls), null, null)
    }
}
