package id.periyadi.pydroid.data

import android.content.Context
import android.os.BatteryManager
import android.os.Build
import id.periyadi.pydroid.util.tr

/**
 * Kesehatan baterai dalam persen dan jumlah siklus, dari sumber terbaik yang tersedia:
 * 1) Data resmi Android (State of Health / siklus, Android 14+) bila sistem mengizinkan
 * 2) File kernel baterai (charge_full / charge_full_design / cycle_count) bila terbaca
 * 3) Estimasi: kapasitas penuh = muatan tersisa ÷ persen baterai, dibanding kapasitas desain
 */
object BatteryHealth {
    data class Result(
        val healthPct: Int?,
        val healthSource: String?,
        val designMah: Int?,
        val fullMah: Int?,
        val cycles: Int?,
        val cycleSource: String?,
    )

    private val samples = ArrayDeque<Int>()

    @Volatile
    private var designTried = false

    @Volatile
    private var designCache: Int? = null

    /** Kapasitas desain menurut model (mAh), bila sistem tidak memberikannya. */
    private fun designFromModel(): Int? {
        val m = Build.MODEL.uppercase()
        val table = listOf(
            "SM-S938" to 5000, "SM-S936" to 4900, "SM-S931" to 4000, "SM-S937" to 3900,
            "SM-S928" to 5000, "SM-S926" to 4900, "SM-S921" to 4000,
            "SM-S918" to 5000, "SM-S916" to 4700, "SM-S911" to 3900,
            "SM-S908" to 5000, "SM-S906" to 4500, "SM-S901" to 3700,
            "SM-F956" to 4400, "SM-F946" to 4400, "SM-F741" to 4000, "SM-F731" to 3700,
            "SM-A556" to 5000, "SM-A356" to 5000, "SM-A546" to 5000,
        )
        return table.firstOrNull { m.startsWith(it.first) }?.second
    }

    /** Kapasitas desain dari profil daya sistem (PowerProfile), tanpa izin khusus. */
    private fun designFromPowerProfile(ctx: Context): Int? = try {
        val cls = Class.forName("com.android.internal.os.PowerProfile")
        val pp = cls.getConstructor(Context::class.java).newInstance(ctx)
        val v = cls.getMethod("getBatteryCapacity").invoke(pp) as Double
        v.toInt().takeIf { it in 1000..20000 }
    } catch (_: Throwable) {
        null
    }

    private fun sysInt(vararg paths: String): Int? {
        for (p in paths) {
            val v = Sys.readLong(p) ?: continue
            return v.toInt()
        }
        return null
    }

    private fun toMah(raw: Int): Int = if (raw > 100_000) raw / 1000 else raw // µAh → mAh

    fun read(ctx: Context, bm: BatteryManager, levelPct: Int, chargeMah: Int?, cycleExtra: Int?): Result {
        // --- siklus ---
        var cycles: Int? = cycleExtra
        var cycleSrc: String? = if (cycles != null) "Android" else null
        if (cycles == null) {
            cycles = sysInt(
                "/sys/class/power_supply/battery/battery_cycle",
                "/sys/class/power_supply/battery/cycle_count",
                "/sys/class/power_supply/bms/cycle_count",
            )?.takeIf { it >= 0 }
            if (cycles != null) cycleSrc = "kernel"
        }

        // --- kapasitas desain (dicari sekali, lalu disimpan) ---
        if (!designTried) {
            designTried = true
            designCache = sysInt("/sys/class/power_supply/battery/charge_full_design")?.let { toMah(it) }?.takeIf { it > 1000 }
                ?: designFromPowerProfile(ctx)
                ?: designFromModel()
        }
        val design = designCache

        // --- 1) State of Health resmi (Android 14+, sering dibatasi untuk aplikasi biasa) ---
        if (Build.VERSION.SDK_INT >= 34) {
            val soh = try {
                bm.getIntProperty(10) // BatteryManager.BATTERY_PROPERTY_STATE_OF_HEALTH
            } catch (_: Throwable) {
                Int.MIN_VALUE
            }
            if (soh in 1..100) {
                return Result(soh, tr("data sistem", "system data"), design, design?.let { it * soh / 100 }, cycles, cycleSrc)
            }
        }

        // --- 2) charge_full dari kernel ---
        val full = sysInt("/sys/class/power_supply/battery/charge_full")?.let { toMah(it) }?.takeIf { it > 500 }
        if (full != null && design != null) {
            val pct = full * 100 / design
            // Nilai di luar rentang wajar biasanya salah satuan dari kernel, bukan kondisi baterai sebenarnya
            if (pct in 50..110) return Result(pct.coerceIn(1, 100), tr("kernel baterai", "battery kernel"), design, full, cycles, cycleSrc)
        }

        // --- 3) Estimasi dari muatan tersisa ÷ persen ---
        if (chargeMah != null && levelPct >= 20 && design != null) {
            val est = chargeMah * 100 / levelPct
            synchronized(samples) {
                samples.addLast(est)
                while (samples.size > 60) samples.removeFirst()
            }
            val med = synchronized(samples) { samples.sorted()[samples.size / 2] }
            val pct = med * 100 / design
            // Banyak HP (mis. vivo/MediaTek) melaporkan penghitung muatan dengan skala tidak standar,
            // sehingga estimasi meleset jauh. Di luar 60–110% dianggap tidak bisa diukur, bukan baterai rusak.
            if (pct in 60..110) return Result(pct.coerceIn(1, 100), tr("estimasi", "estimate"), design, med, cycles, cycleSrc)
            return Result(null, tr("tidak bisa diukur di HP ini", "can't be measured on this phone"), design, null, cycles, cycleSrc)
        }
        return Result(null, tr("tidak disediakan sistem", "not provided by system"), design, null, cycles, cycleSrc)
    }
}
