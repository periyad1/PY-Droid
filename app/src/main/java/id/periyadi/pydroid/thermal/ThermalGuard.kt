package id.periyadi.pydroid.thermal

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.res.Resources
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.PowerManager
import android.provider.Settings
import android.telephony.TelephonyManager
import id.periyadi.pydroid.data.AppSettings
import id.periyadi.pydroid.data.Snapshot
import id.periyadi.pydroid.util.tr
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Penjaga Suhu — analisis penyebab panas di HP (berbasis aturan + statistik riwayat, tanpa internet).
 *
 * Sumber data: suhu baterai, status & prakiraan panas Android (thermal headroom), pengisian (W),
 * beban CPU (estimasi frekuensi), lalu lintas jaringan, sinyal seluler, hotspot, kecerahan layar,
 * aplikasi yang paling lama di layar (akses data penggunaan), dan sensor cahaya (bila layar ini dibuka).
 */
object ThermalGuard {
    data class Sample(
        val t: Long,
        val temp: Float,
        val charging: Boolean,
        val watts: Float?,
        val cpu: Float?,
        val netBps: Long,
        val status: Int,
        val headroom: Float?,
    )

    enum class Level { NORMAL, WARM, HOT, VERY_HOT }

    sealed class Act(val idL: String, val enL: String) {
        val label get() = tr(idL, enL)
        class AppInfo(val pkg: String, name: String) : Act("Tutup/batasi $name", "Stop/restrict $name")
        object RamScreen : Act("Lihat aplikasi latar", "See background apps")
        object Wifi : Act("Pindah ke Wi-Fi", "Switch to Wi-Fi")
        object Hotspot : Act("Matikan hotspot", "Turn off hotspot")
        object Brightness : Act("Turunkan kecerahan", "Lower brightness")
        object BatterySettings : Act("Pengaturan baterai", "Battery settings")
        object PowerSaver : Act("Hemat daya", "Power saving")
    }

    data class Cause(val id: String, val title: String, val detail: String, val score: Int, val actions: List<Act>, val advice: String)

    data class Episode(val start: Long, val startTemp: Float, var peak: Float, var lastAlertTemp: Float, var lastAlertAt: Long, var calmSince: Long = 0, var cause: String? = null, var app: String? = null)

    private const val KEEP_MS = 25 * 60_000L
    private const val WINDOW_MS = 5 * 60_000L

    val samples = MutableStateFlow<List<Sample>>(emptyList())
    val lux = MutableStateFlow<Float?>(null)
    val episode = MutableStateFlow<Episode?>(null)

    // ---------------- Pencatatan ----------------

    /** Catat sampel (dibatasi paling sering tiap 10 detik). */
    @Synchronized
    fun record(s: Snapshot) {
        val now = System.currentTimeMillis()
        val list = samples.value
        if (list.isNotEmpty() && now - list.last().t < 10_000) return
        val b = s.battery
        val watts = if (b.currentMa != null && b.voltageMv > 0) abs(b.currentMa.toFloat()) * b.voltageMv / 1_000_000f else null
        val smp = Sample(now, b.tempC, b.charging, watts, s.cpuLoad, s.rxRate + s.txRate, s.thermalStatus, s.thermalHeadroom)
        samples.value = (list + smp).filter { now - it.t <= KEEP_MS }
    }

    private fun window(ms: Long = WINDOW_MS): List<Sample> {
        val now = System.currentTimeMillis()
        return samples.value.filter { now - it.t <= ms }
    }

    /** Kenaikan suhu dalam 5 menit terakhir (°C). */
    fun rise5(): Float {
        val w = window(); if (w.size < 2) return 0f
        return w.last().temp - w.minOf { it.temp }
    }

    /** Laju suhu (°C/menit) dari regresi linier 5 menit terakhir; null bila data kurang. */
    fun slope(): Float? {
        val w = window(); if (w.size < 4) return null
        val t0 = w.first().t
        val xs = w.map { (it.t - t0) / 60_000f }
        val ys = w.map { it.temp }
        val mx = xs.average().toFloat(); val my = ys.average().toFloat()
        var num = 0f; var den = 0f
        for (i in xs.indices) { num += (xs[i] - mx) * (ys[i] - my); den += (xs[i] - mx) * (xs[i] - mx) }
        return if (den > 0f) num / den else null
    }

    fun level(temp: Float, status: Int): Level = when {
        temp >= 43f || status >= PowerManager.THERMAL_STATUS_SEVERE -> Level.VERY_HOT
        temp >= AppSettings.prefs.value.thermalLimit || status >= PowerManager.THERMAL_STATUS_MODERATE -> Level.HOT
        temp >= 37f || status >= PowerManager.THERMAL_STATUS_LIGHT -> Level.WARM
        else -> Level.NORMAL
    }

    fun levelLabel(l: Level) = when (l) {
        Level.NORMAL -> tr("Normal", "Normal")
        Level.WARM -> tr("Hangat", "Warm")
        Level.HOT -> tr("Panas", "Hot")
        Level.VERY_HOT -> tr("Sangat panas", "Very hot")
    }

    /** Target "normal" untuk perkiraan pendinginan. */
    fun target(): Float = minOf(AppSettings.prefs.value.thermalLimit - 3f, 37f)

    /** Perkiraan menit sampai normal (null bila tidak sedang turun). */
    fun minutesToNormal(): Int? {
        val sl = slope() ?: return null
        val cur = samples.value.lastOrNull()?.temp ?: return null
        if (cur <= target()) return 0
        if (sl > -0.03f) return null
        return ((cur - target()) / -sl).roundToInt().coerceIn(1, 240)
    }

    // ---------------- Data pendukung ----------------

    private data class AppUse(val pkg: String, val label: String, val fgMs: Long)

    /** Aplikasi (bukan PY-Droid/peluncur/sistem UI) yang paling lama di layar dalam [ms] terakhir. */
    private fun topForeground(ctx: Context, ms: Long): AppUse? {
        val usm = ctx.getSystemService(UsageStatsManager::class.java) ?: return null
        val now = System.currentTimeMillis()
        val ev = try { usm.queryEvents(now - ms, now) } catch (_: Throwable) { return null }
        val pm = ctx.packageManager
        val home = runCatching {
            pm.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
        }.getOrNull()
        val skip = setOf(ctx.packageName, home, "com.android.systemui")
        val open = HashMap<String, Long>()
        val total = HashMap<String, Long>()
        val e = UsageEvents.Event()
        while (ev.hasNextEvent()) {
            ev.getNextEvent(e)
            val p = e.packageName ?: continue
            when (e.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> open[p] = e.timeStamp
                UsageEvents.Event.ACTIVITY_PAUSED -> open.remove(p)?.let { s -> total[p] = (total[p] ?: 0) + (e.timeStamp - s) }
            }
        }
        open.forEach { (p, s) -> total[p] = (total[p] ?: 0) + (now - s) }
        val best = total.filterKeys { it !in skip }.maxByOrNull { it.value } ?: return null
        if (best.value < 60_000) return null
        val label = runCatching { pm.getApplicationInfo(best.key, 0).loadLabel(pm).toString() }.getOrDefault(best.key)
        return AppUse(best.key, label, best.value)
    }

    private fun onMobile(ctx: Context): Boolean = runCatching {
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        cm.getNetworkCapabilities(cm.activeNetwork)?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true
    }.getOrDefault(false)

    private fun signalLevel(ctx: Context): Int? = runCatching {
        ctx.getSystemService(TelephonyManager::class.java)?.signalStrength?.level
    }.getOrNull()

    fun hotspotOn(ctx: Context): Boolean = runCatching {
        val wm = ctx.applicationContext.getSystemService(WifiManager::class.java)
        wm.javaClass.getMethod("isWifiApEnabled").invoke(wm) as Boolean
    }.getOrDefault(false)

    private fun maxBrightness(): Int = runCatching {
        val id = Resources.getSystem().getIdentifier("config_screenBrightnessSettingMaximum", "integer", "android")
        if (id != 0) Resources.getSystem().getInteger(id) else 255
    }.getOrDefault(255).coerceAtLeast(1)

    /** Kecerahan 0..1 (null bila tidak terbaca). */
    fun brightness(ctx: Context): Float? = runCatching {
        Settings.System.getInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS).toFloat() / maxBrightness()
    }.getOrNull()?.coerceIn(0f, 1f)

    fun canWriteSettings(ctx: Context) = Settings.System.canWrite(ctx)

    /** Turunkan kecerahan ke ±35% (mematikan kecerahan otomatis). Butuh izin "ubah setelan sistem". */
    fun lowerBrightness(ctx: Context): Boolean = runCatching {
        if (!Settings.System.canWrite(ctx)) return false
        val cr = ctx.contentResolver
        Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
        val cur = Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS, maxBrightness())
        val target = minOf(cur, (maxBrightness() * 0.35f).roundToInt()).coerceAtLeast(1)
        Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, target)
        true
    }.getOrDefault(false)

    // ---------------- Analisis ----------------

    /** Analisis penyebab panas, diurutkan dari yang paling mungkin. */
    fun analyze(ctx: Context): List<Cause> {
        val w = window()
        val last = samples.value.lastOrNull()
        val out = ArrayList<Cause>()
        val pm = ctx.getSystemService(PowerManager::class.java)
        val screenOn = pm?.isInteractive == true

        // 1. Pengisian daya
        val chargingNow = last?.charging == true
        if (chargingNow) {
            val wts = w.mapNotNull { it.watts }.takeIf { it.isNotEmpty() }?.average()?.toFloat()
            val chMin = w.count { it.charging } * (WINDOW_MS / maxOf(w.size, 1)) / 60_000
            var sc = 40 + (wts?.let { (it * 2).roundToInt().coerceAtMost(40) } ?: 10)
            if (rise5() > 1f) sc += 10
            out += Cause(
                "charge", tr("Pengisian daya", "Charging"),
                (wts?.let { tr("Mengisi ±${"%.0f".format(it)} W", "Charging at about ${"%.0f".format(it)} W") } ?: tr("Sedang mengisi", "Charging")) +
                    if (chMin > 0) tr(" · ${chMin}+ menit", " · ${chMin}+ min") else "",
                sc.coerceAtMost(95), listOf(Act.BatterySettings),
                tr("Cabut pengisi daya sebentar atau pakai pengisian normal (bukan super fast). Jangan bermain game sambil mengisi, dan lepas casing.",
                    "Unplug for a while or use normal (not super fast) charging. Avoid gaming while charging, and remove the case."),
            )
        }

        // 2. Beban CPU & aplikasi di layar
        val cpuAvg = w.mapNotNull { it.cpu }.takeIf { it.isNotEmpty() }?.average()?.toFloat()
        val top = topForeground(ctx, 15 * 60_000L)
        if (top != null && (cpuAvg ?: 0f) >= 0.4f) {
            val mins = (top.fgMs / 60_000).toInt()
            var sc = 30 + (((cpuAvg ?: 0f) - 0.4f) * 100).roundToInt().coerceAtMost(40)
            if (mins >= 10) sc += 15
            out += Cause(
                "app", tr("Aplikasi berat: ${top.label}", "Heavy app: ${top.label}"),
                tr("Di layar $mins dari 15 menit terakhir · CPU rata-rata ${((cpuAvg ?: 0f) * 100).roundToInt()}%",
                    "On screen $mins of the last 15 min · CPU average ${((cpuAvg ?: 0f) * 100).roundToInt()}%"),
                sc.coerceAtMost(95), listOf(Act.AppInfo(top.pkg, top.label)),
                tr("Istirahatkan aplikasi ini 10–15 menit, turunkan grafis/FPS (untuk game), atau tutup lewat Info aplikasi → Paksa berhenti.",
                    "Rest this app for 10–15 minutes, lower graphics/FPS (for games), or close it via App info → Force stop."),
            )
        } else if ((cpuAvg ?: 0f) >= 0.5f) {
            out += Cause(
                "bg", tr("Aktivitas latar", "Background activity"),
                tr("CPU sibuk ${((cpuAvg ?: 0f) * 100).roundToInt()}% tanpa aplikasi berat di layar", "CPU busy ${((cpuAvg ?: 0f) * 100).roundToInt()}% without a heavy app on screen"),
                (30 + (((cpuAvg ?: 0f) - 0.5f) * 80).roundToInt()).coerceAtMost(80), listOf(Act.RamScreen),
                tr("Kemungkinan ada aplikasi bekerja di latar (sinkronisasi, cadangan, unduhan). Cek daftar aplikasi aktif.",
                    "An app is probably working in the background (sync, backup, download). Check the active apps list."),
            )
        }

        // 3. Jaringan & sinyal
        val netAvg = w.map { it.netBps }.takeIf { it.isNotEmpty() }?.average() ?: 0.0
        val mobile = onMobile(ctx)
        val sig = signalLevel(ctx)
        val weak = mobile && sig != null && sig <= 1
        if (netAvg > 1_000_000 || weak) {
            var sc = 0
            if (netAvg > 1_000_000) sc += 25 + ((netAvg / 1_000_000).roundToInt() * 3).coerceAtMost(20)
            if (weak) sc += 25
            out += Cause(
                "net", if (weak) tr("Sinyal seluler lemah", "Weak mobile signal") else tr("Transfer data besar", "Heavy data transfer"),
                listOfNotNull(
                    if (netAvg > 1_000_000) tr("Rata-rata ${"%.1f".format(netAvg / 1_000_000)} MB/s", "Average ${"%.1f".format(netAvg / 1_000_000)} MB/s") else null,
                    if (weak) tr("sinyal ${sig}/4 — modem bekerja keras", "signal ${sig}/4 — the modem works hard") else null,
                ).joinToString(" · "),
                sc.coerceAtMost(85), if (mobile) listOf(Act.Wifi) else emptyList(),
                tr("Pakai Wi-Fi bila ada, tunda unduhan/unggahan besar, atau pindah ke tempat dengan sinyal lebih baik.",
                    "Use Wi-Fi if available, postpone big downloads/uploads, or move to a spot with better signal."),
            )
        }

        // 4. Hotspot
        if (hotspotOn(ctx)) out += Cause(
            "hotspot", tr("Hotspot menyala", "Hotspot is on"), tr("Berbagi internet membuat modem & Wi-Fi bekerja terus", "Sharing internet keeps the modem and Wi-Fi busy"),
            50, listOf(Act.Hotspot),
            tr("Matikan hotspot bila tidak dipakai, atau batasi jumlah perangkat yang terhubung.", "Turn the hotspot off when not needed, or limit connected devices."),
        )

        // 5. Layar
        val br = brightness(ctx)
        if (screenOn && br != null && br >= 0.75f) out += Cause(
            "screen", tr("Layar sangat terang", "Very bright screen"), tr("Kecerahan ${(br * 100).roundToInt()}%", "Brightness ${(br * 100).roundToInt()}%"),
            (20 + ((br - 0.75f) * 80).roundToInt()).coerceAtMost(40), listOf(Act.Brightness),
            tr("Turunkan kecerahan dan pakai mode gelap; layar terang adalah salah satu sumber panas terbesar.",
                "Lower the brightness and use dark mode; a bright screen is one of the biggest heat sources."),
        )

        // 6. Panas sekitar (matahari)
        val lx = lux.value
        if (lx != null && lx > 10_000f) out += Cause(
            "sun", tr("Terkena cahaya/matahari terang", "In bright light/sunlight"), tr("Sensor cahaya ${lx.roundToInt()} lux", "Light sensor ${lx.roundToInt()} lux"),
            (35 + ((lx - 10_000f) / 1_000f).roundToInt()).coerceAtMost(80), emptyList(),
            tr("Pindahkan HP ke tempat teduh. Jangan menaruhnya di dasbor mobil atau di bawah sinar matahari langsung.",
                "Move the phone into the shade. Don't leave it on a car dashboard or in direct sunlight."),
        )

        if (out.isEmpty()) out += Cause(
            "unknown", tr("Penyebab tidak menonjol", "No clear cause"),
            tr("Kemungkinan suhu ruangan, casing tebal, atau proses sistem (mis. pembaruan/optimasi setelah update).",
                "Probably room temperature, a thick case, or system work (e.g. optimisation after an update)."),
            15, listOf(Act.RamScreen),
            tr("Lepas casing, letakkan di permukaan keras dan sejuk, dan biarkan HP beristirahat sejenak.",
                "Remove the case, place it on a hard, cool surface, and let it rest for a while."),
        )
        return out.sortedByDescending { it.score }
    }

    // ---------------- Pemantauan latar & kejadian ----------------

    data class Alert(val title: String, val text: String, val calm: Boolean = false)

    /**
     * Dipanggil layanan latar tiap ±30 detik setelah [record]. Mengembalikan notifikasi yang perlu ditampilkan.
     * Memicu bila suhu ≥ batas, naik ≥ ambang dalam 5 menit (dan ≥ 37 °C), atau sistem memperkirakan pelambatan.
     */
    @Synchronized
    fun check(ctx: Context): Alert? {
        val p = AppSettings.prefs.value
        if (!p.thermalGuard) return null
        val s = samples.value.lastOrNull() ?: return null
        val now = s.t
        val forecast = (s.headroom != null && s.headroom >= 0.9f) || s.status >= PowerManager.THERMAL_STATUS_MODERATE
        val rising = rise5() >= p.thermalRise && s.temp >= 37f
        val hot = s.temp >= p.thermalLimit
        val ep = episode.value
        if (ep == null) {
            if (!(hot || rising || forecast)) return null
            val causes = analyze(ctx)
            val top = causes.first()
            val e = Episode(now, s.temp, s.temp, s.temp, now, cause = top.id, app = (top.actions.firstOrNull() as? Act.AppInfo)?.pkg)
            episode.value = e
            val why = when { hot -> tr("melewati ${p.thermalLimit}°C", "above ${p.thermalLimit}°C"); rising -> tr("naik ${"%.1f".format(rise5())}°C dalam 5 menit", "up ${"%.1f".format(rise5())}°C in 5 min"); else -> tr("sistem memperkirakan HP akan melambat karena panas", "the system expects heat throttling") }
            return Alert(
                tr("Suhu ${"%.1f".format(s.temp)}°C — $why", "${"%.1f".format(s.temp)}°C — $why"),
                tr("Kemungkinan: ${top.title}. ${top.advice}", "Likely: ${top.title}. ${top.advice}"),
            )
        }
        if (s.temp > ep.peak) ep.peak = s.temp
        // Makin panas → ingatkan lagi (paling sering tiap 10 menit)
        if (s.temp >= ep.lastAlertTemp + 2f && now - ep.lastAlertAt > 10 * 60_000L) {
            ep.lastAlertTemp = s.temp; ep.lastAlertAt = now
            val top = analyze(ctx).first()
            return Alert(tr("Suhu terus naik: ${"%.1f".format(s.temp)}°C", "Still heating up: ${"%.1f".format(s.temp)}°C"),
                tr("Kemungkinan: ${top.title}. ${top.advice}", "Likely: ${top.title}. ${top.advice}"))
        }
        // Selesai bila sudah di bawah batas−2 °C, tidak naik, dan tidak ada prakiraan panas selama 5 menit
        val calm = s.temp <= p.thermalLimit - 2f && rise5() < 0.5f && !forecast
        if (!calm) { ep.calmSince = 0; return null }
        if (ep.calmSince == 0L) { ep.calmSince = now; return null }
        if (now - ep.calmSince < 5 * 60_000L) return null
        episode.value = null
        saveHistory(ctx, ep, now)
        val mins = ((now - ep.start) / 60_000).toInt()
        return Alert(
            tr("Suhu kembali normal: ${"%.1f".format(s.temp)}°C", "Temperature back to normal: ${"%.1f".format(s.temp)}°C"),
            tr("Puncak ${"%.1f".format(ep.peak)}°C · berlangsung $mins menit.", "Peak ${"%.1f".format(ep.peak)}°C · lasted $mins min."),
            calm = true,
        )
    }

    // ---------------- Riwayat & pola ----------------

    data class Past(val start: Long, val end: Long, val peak: Float, val cause: String?, val app: String?)

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("thermal", Context.MODE_PRIVATE)

    private fun saveHistory(ctx: Context, e: Episode, end: Long) {
        val arr = runCatching { JSONArray(prefs(ctx).getString("history", "[]")) }.getOrDefault(JSONArray())
        arr.put(JSONObject().put("start", e.start).put("end", end).put("peak", e.peak.toDouble()).put("cause", e.cause).put("app", e.app))
        val keep = JSONArray()
        val from = maxOf(0, arr.length() - 50)
        for (i in from until arr.length()) keep.put(arr.get(i))
        prefs(ctx).edit().putString("history", keep.toString()).apply()
    }

    fun history(ctx: Context): List<Past> = runCatching {
        val a = JSONArray(prefs(ctx).getString("history", "[]"))
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            Past(o.getLong("start"), o.getLong("end"), o.getDouble("peak").toFloat(), o.optString("cause").ifEmpty { null }, o.optString("app").ifEmpty { null })
        }
    }.getOrDefault(emptyList())

    fun causeLabel(id: String?) = when (id) {
        "charge" -> tr("pengisian daya", "charging")
        "app" -> tr("aplikasi berat", "a heavy app")
        "bg" -> tr("aktivitas latar", "background activity")
        "net" -> tr("jaringan/sinyal", "network/signal")
        "hotspot" -> "hotspot"
        "screen" -> tr("layar terang", "bright screen")
        "sun" -> tr("cahaya/matahari", "sunlight")
        else -> tr("lain-lain", "other")
    }

    /** Pola berulang: (keterangan, jumlah) untuk kombinasi penyebab+aplikasi yang muncul ≥ 2 kali. */
    fun patterns(ctx: Context): List<Pair<String, Int>> {
        val pm = ctx.packageManager
        fun appName(p: String) = runCatching { pm.getApplicationInfo(p, 0).loadLabel(pm).toString() }.getOrDefault(p)
        return history(ctx).groupBy { it.cause to it.app }.filter { it.value.size >= 2 }
            .map { (k, v) -> (causeLabel(k.first) + (k.second?.let { " · " + appName(it) } ?: "")) to v.size }
            .sortedByDescending { it.second }
    }

    @Suppress("unused")
    private fun isSystem(ai: ApplicationInfo) = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0
}
