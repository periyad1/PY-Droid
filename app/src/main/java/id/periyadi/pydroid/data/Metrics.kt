package id.periyadi.pydroid.data

import id.periyadi.pydroid.util.tr
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.TrafficStats
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.os.StatFs
import android.os.SystemClock
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

data class CoreFreq(val index: Int, val curKHz: Long?, val minKHz: Long?, val maxKHz: Long?) {
    val load: Float?
        get() {
            val c = curKHz ?: return null
            val mx = maxKHz ?: return null
            val mn = minKHz ?: 0L
            if (mx <= mn) return null
            return ((c - mn).toFloat() / (mx - mn)).coerceIn(0f, 1f)
        }
}

data class BatteryInfo(
    val levelPct: Int,
    val tempC: Float,
    val voltageMv: Int,
    val health: String,
    val status: String,
    val plugged: String,
    val technology: String,
    val currentMa: Int?,
    val chargeCounterMah: Int?,
    val cycleCount: Int?,
    val charging: Boolean,
    val healthPct: Int? = null,
    val healthSource: String? = null,
    val designMah: Int? = null,
    val fullMah: Int? = null,
    val cycleSource: String? = null,
)

data class ThermalZone(val name: String, val tempC: Float)

data class Snapshot(
    val cores: List<CoreFreq>,
    val cpuLoad: Float?,
    val ramTotal: Long,
    val ramAvail: Long,
    val ramThreshold: Long,
    val lowMemory: Boolean,
    val storageTotal: Long,
    val storageFree: Long,
    val battery: BatteryInfo,
    val thermalStatus: Int,
    val thermalHeadroom: Float?,
    val thermalZones: List<ThermalZone>,
    val rxRate: Long,
    val txRate: Long,
    val rxTotal: Long,
    val txTotal: Long,
    val uptimeMs: Long,
) {
    val ramUsedFrac: Float get() = if (ramTotal > 0) 1f - ramAvail.toFloat() / ramTotal else 0f
    val storageUsedFrac: Float get() = if (storageTotal > 0) 1f - storageFree.toFloat() / storageTotal else 0f
}

object Sys {
    fun readLong(path: String): Long? = try {
        File(path).readText().trim().toLong()
    } catch (_: Throwable) {
        null
    }

    fun readText(path: String): String? = try {
        File(path).readText().trim()
    } catch (_: Throwable) {
        null
    }
}

class Sampler(context: Context) {
    private val app = context.applicationContext
    private val am = app.getSystemService(ActivityManager::class.java)
    private val bm = app.getSystemService(BatteryManager::class.java)
    private val pm = app.getSystemService(PowerManager::class.java)
    private val coreCount = Runtime.getRuntime().availableProcessors()
    private val minFreq = LongArray(coreCount) { Sys.readLong("/sys/devices/system/cpu/cpu$it/cpufreq/cpuinfo_min_freq") ?: -1L }
    private val maxFreq = LongArray(coreCount) { Sys.readLong("/sys/devices/system/cpu/cpu$it/cpufreq/cpuinfo_max_freq") ?: -1L }

    private var lastRx = -1L
    private var lastTx = -1L
    private var lastT = 0L
    private var headroom: Float? = null
    private var headroomAt = 0L
    private var zones: List<ThermalZone> = emptyList()
    private var zonesAt = 0L

    // Zona termal yang bisa dibaca (Samsung sering membatasi; dicari sekali saja)
    private val zonePaths: List<Pair<String, String>> by lazy {
        val out = ArrayList<Pair<String, String>>()
        for (i in 0 until 120) {
            val base = "/sys/class/thermal/thermal_zone$i"
            if (!File(base).exists()) {
                if (i > 10) break else continue
            }
            val type = Sys.readText("$base/type") ?: continue
            if (Sys.readLong("$base/temp") != null) out.add(type to "$base/temp")
        }
        out
    }

    fun sample(includeZones: Boolean = false): Snapshot {
        val now = SystemClock.elapsedRealtime()

        val cores = (0 until coreCount).map { i ->
            CoreFreq(
                i,
                Sys.readLong("/sys/devices/system/cpu/cpu$i/cpufreq/scaling_cur_freq"),
                minFreq[i].takeIf { it > 0 },
                maxFreq[i].takeIf { it > 0 },
            )
        }
        val loads = cores.mapNotNull { it.load }
        val cpu = if (loads.isEmpty()) null else loads.average().toFloat()

        val mi = ActivityManager.MemoryInfo()
        am.getMemoryInfo(mi)

        val st = StatFs(Environment.getDataDirectory().path)

        val rx = TrafficStats.getTotalRxBytes()
        val tx = TrafficStats.getTotalTxBytes()
        var rxRate = 0L
        var txRate = 0L
        if (lastRx >= 0 && rx >= 0 && now > lastT) {
            val dt = (now - lastT) / 1000.0
            rxRate = ((rx - lastRx).coerceAtLeast(0) / dt).toLong()
            txRate = ((tx - lastTx).coerceAtLeast(0) / dt).toLong()
        }
        lastRx = rx; lastTx = tx; lastT = now

        if (Build.VERSION.SDK_INT >= 30 && now - headroomAt >= 2000) {
            headroomAt = now
            val h = try {
                pm.getThermalHeadroom(0)
            } catch (_: Throwable) {
                Float.NaN
            }
            if (!h.isNaN()) headroom = h
        }

        if (includeZones && now - zonesAt >= 5000) {
            zonesAt = now
            zones = zonePaths.mapNotNull { (name, path) ->
                val raw = Sys.readLong(path) ?: return@mapNotNull null
                val c = if (abs(raw) > 1000) raw / 1000f else raw.toFloat()
                if (c in -30f..150f) ThermalZone(name, c) else null
            }
        }

        return Snapshot(
            cores = cores,
            cpuLoad = cpu,
            ramTotal = mi.totalMem,
            ramAvail = mi.availMem,
            ramThreshold = mi.threshold,
            lowMemory = mi.lowMemory,
            storageTotal = st.totalBytes,
            storageFree = st.availableBytes,
            battery = battery(),
            thermalStatus = pm.currentThermalStatus,
            thermalHeadroom = headroom,
            thermalZones = zones,
            rxRate = rxRate,
            txRate = txRate,
            rxTotal = rx.coerceAtLeast(0),
            txTotal = tx.coerceAtLeast(0),
            uptimeMs = now,
        )
    }

    fun battery(): BatteryInfo {
        val i: Intent? = ContextCompat.registerReceiver(
            app, null, IntentFilter(Intent.ACTION_BATTERY_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        val level = i?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = i?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pctLevel = if (level >= 0 && scale > 0) level * 100 / scale else bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        val temp = (i?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f
        val volt = i?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
        val statusInt = i?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val plugInt = i?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val healthInt = i?.getIntExtra(BatteryManager.EXTRA_HEALTH, 0) ?: 0
        val tech = i?.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY) ?: "–"

        val rawCurrent = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        val currentMa = if (rawCurrent == Int.MIN_VALUE || rawCurrent == 0) null
        else if (abs(rawCurrent) > 20_000) rawCurrent / 1000 else rawCurrent // µA → mA (Samsung kadang sudah mA)

        val cc = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
        val chargeMah = if (cc == Int.MIN_VALUE || cc <= 0) null else cc / 1000

        val cycles = if (Build.VERSION.SDK_INT >= 34) {
            i?.getIntExtra(BatteryManager.EXTRA_CYCLE_COUNT, -1)?.takeIf { it >= 0 }
        } else null

        val status = when (statusInt) {
            BatteryManager.BATTERY_STATUS_CHARGING -> tr("Mengisi", "Charging")
            BatteryManager.BATTERY_STATUS_DISCHARGING -> tr("Tidak mengisi", "Discharging")
            BatteryManager.BATTERY_STATUS_FULL -> tr("Penuh", "Full")
            BatteryManager.BATTERY_STATUS_NOT_CHARGING -> tr("Tidak mengisi (terhubung)", "Not charging (plugged in)")
            else -> tr("Tidak diketahui", "Unknown")
        }
        val plugged = when (plugInt) {
            BatteryManager.BATTERY_PLUGGED_AC -> tr("Adaptor AC", "AC adapter")
            BatteryManager.BATTERY_PLUGGED_USB -> "USB"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> tr("Nirkabel", "Wireless")
            8 -> "Dock"
            else -> tr("Tidak terhubung", "Not connected")
        }
        val health = when (healthInt) {
            BatteryManager.BATTERY_HEALTH_GOOD -> tr("Baik", "Good")
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> tr("Terlalu panas", "Overheating")
            BatteryManager.BATTERY_HEALTH_DEAD -> tr("Rusak", "Dead")
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> tr("Tegangan berlebih", "Over voltage")
            BatteryManager.BATTERY_HEALTH_COLD -> tr("Terlalu dingin", "Too cold")
            BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE -> tr("Gangguan", "Failure")
            else -> tr("Tidak diketahui", "Unknown")
        }
        val bh = BatteryHealth.read(app, bm, pctLevel, chargeMah, cycles)
        return BatteryInfo(
            levelPct = pctLevel,
            tempC = temp,
            voltageMv = volt,
            health = health,
            status = status,
            plugged = plugged,
            technology = tech,
            currentMa = currentMa,
            chargeCounterMah = chargeMah,
            cycleCount = bh.cycles,
            charging = statusInt == BatteryManager.BATTERY_STATUS_CHARGING,
            healthPct = bh.healthPct,
            healthSource = bh.healthSource,
            designMah = bh.designMah,
            fullMah = bh.fullMah,
            cycleSource = bh.cycleSource,
        )
    }
}

fun thermalLabel(status: Int): String = when (status) {
    PowerManager.THERMAL_STATUS_NONE -> "Normal"
    PowerManager.THERMAL_STATUS_LIGHT -> tr("Hangat ringan", "Slightly warm")
    PowerManager.THERMAL_STATUS_MODERATE -> tr("Hangat sedang", "Warm")
    PowerManager.THERMAL_STATUS_SEVERE -> tr("Panas (throttling)", "Hot (throttling)")
    PowerManager.THERMAL_STATUS_CRITICAL -> tr("Kritis", "Critical")
    PowerManager.THERMAL_STATUS_EMERGENCY -> tr("Darurat", "Emergency")
    PowerManager.THERMAL_STATUS_SHUTDOWN -> tr("Akan mati", "Shutting down")
    else -> tr("Tidak diketahui", "Unknown")
}

data class LiveState(
    val snapshot: Snapshot? = null,
    val cpu: List<Float> = emptyList(),
    val ram: List<Float> = emptyList(),
    val rx: List<Float> = emptyList(),
    val tx: List<Float> = emptyList(),
    val temp: List<Float> = emptyList(),
)

/** Data live untuk layar aplikasi (diperbarui tiap 1 detik saat aplikasi tampil). */
object LiveMetrics {
    private const val HISTORY = 90
    private val _state = MutableStateFlow(LiveState())
    val state: StateFlow<LiveState> = _state.asStateFlow()

    suspend fun tick(sampler: Sampler) {
        val s = withContext(Dispatchers.Default) { sampler.sample(includeZones = true) }
        _state.update { old ->
            LiveState(
                snapshot = s,
                cpu = old.cpu.push(s.cpuLoad ?: 0f),
                ram = old.ram.push(s.ramUsedFrac),
                rx = old.rx.push(s.rxRate.toFloat()),
                tx = old.tx.push(s.txRate.toFloat()),
                temp = old.temp.push(s.battery.tempC),
            )
        }
    }

    private fun List<Float>.push(v: Float): List<Float> = (this + v).takeLast(HISTORY)
}
