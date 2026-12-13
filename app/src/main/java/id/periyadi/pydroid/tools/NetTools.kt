package id.periyadi.pydroid.tools

import id.periyadi.pydroid.util.tr
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.util.Collections
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.coroutineContext
import kotlin.math.abs
import kotlin.random.Random

/* ------------------------------ SPEED TEST ------------------------------ */

enum class Phase(private val idL: String, private val enL: String) {
    IDLE("Siap", "Ready"), META("Menghubungkan…", "Connecting…"), PING("Mengukur latensi…", "Measuring latency…"),
    DOWNLOAD("Mengukur unduh…", "Measuring download…"), UPLOAD("Mengukur unggah…", "Measuring upload…"), DONE("Selesai", "Done"), ERROR("Gagal", "Failed");

    val label: String get() = tr(idL, enL)
}

data class SpeedResult(val time: Long, val pingMs: Double?, val jitterMs: Double?, val down: Double?, val up: Double?, val server: String?)

data class SpeedState(
    val phase: Phase = Phase.IDLE,
    val pingMs: Double? = null,
    val jitterMs: Double? = null,
    val downMbps: Double? = null,
    val upMbps: Double? = null,
    val liveMbps: Double = 0.0,
    val progress: Float = 0f,
    val server: String? = null,
    val ip: String? = null,
    val error: String? = null,
    val live: List<Float> = emptyList(),
    val history: List<SpeedResult> = emptyList(),
)

/** Uji kecepatan memakai server Cloudflare (speed.cloudflare.com) — anycast, ada POP di Jakarta. */
object SpeedTest {
    private const val HOST = "speed.cloudflare.com"
    private const val DURATION_MS = 10_000L
    private const val WARMUP_MS = 1_500L

    val state = MutableStateFlow(SpeedState())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private val open = Collections.synchronizedSet(HashSet<HttpURLConnection>())

    val running: Boolean get() = job?.isActive == true

    fun start() {
        if (running) return
        job = scope.launch {
            val hist = state.value.history
            state.value = SpeedState(phase = Phase.META, history = hist)
            try {
                meta()
                state.update { it.copy(phase = Phase.PING) }
                val (p, j) = latency()
                state.update { it.copy(pingMs = p, jitterMs = j, phase = Phase.DOWNLOAD, live = emptyList(), progress = 0f) }
                val d = transfer(upload = false)
                state.update { it.copy(downMbps = d, phase = Phase.UPLOAD, live = emptyList(), progress = 0f, liveMbps = 0.0) }
                val u = transfer(upload = true)
                state.update {
                    it.copy(
                        upMbps = u, phase = Phase.DONE, progress = 1f, liveMbps = 0.0,
                        history = (listOf(SpeedResult(System.currentTimeMillis(), p, j, d, u, it.server)) + it.history).take(10),
                    )
                }
            } catch (e: Throwable) {
                if (e is kotlinx.coroutines.CancellationException) {
                    state.update { it.copy(phase = Phase.IDLE, liveMbps = 0.0) }
                } else {
                    state.update { it.copy(phase = Phase.ERROR, error = e.message ?: e.javaClass.simpleName, liveMbps = 0.0) }
                }
            } finally {
                synchronized(open) { open.forEach { runCatching { it.disconnect() } }; open.clear() }
            }
        }
    }

    fun stop() {
        job?.cancel()
        synchronized(open) { open.forEach { runCatching { it.disconnect() } } }
    }

    private fun conn(path: String): HttpURLConnection {
        val c = URL("https://$HOST$path").openConnection() as HttpURLConnection
        c.connectTimeout = 8000
        c.readTimeout = 8000
        c.useCaches = false
        c.setRequestProperty("Cache-Control", "no-store")
        open.add(c)
        return c
    }

    private fun meta() {
        val c = conn("/cdn-cgi/trace")
        try {
            val text = c.inputStream.bufferedReader().readText()
            val kv = text.lines().mapNotNull { l -> l.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0] to it[1] } }.toMap()
            val colo = kv["colo"]
            state.update { it.copy(server = colo?.let { c2 -> "Cloudflare $c2" + (kv["loc"]?.let { l -> " · $l" } ?: "") }, ip = kv["ip"]) }
        } finally {
            open.remove(c); c.disconnect()
        }
    }

    private suspend fun latency(): Pair<Double, Double> {
        val addr = InetAddress.getByName(HOST)
        val samples = ArrayList<Double>()
        repeat(12) {
            coroutineContext.ensureActive()
            Socket().use { s ->
                val t0 = System.nanoTime()
                s.connect(InetSocketAddress(addr, 443), 3000)
                samples.add((System.nanoTime() - t0) / 1e6)
            }
            delay(80)
        }
        val use = samples.drop(2) // dua pertama sering lebih lambat (pemanasan radio)
        val sorted = use.sorted()
        val median = sorted[sorted.size / 2]
        val jitter = use.zipWithNext { a, b -> abs(a - b) }.average()
        return median to jitter
    }

    private suspend fun transfer(upload: Boolean): Double = coroutineScope {
        val bytes = AtomicLong(0)
        val t0 = SystemClock.elapsedRealtime()
        val deadline = t0 + DURATION_MS
        val streams = if (upload) 4 else 6
        val payload = if (upload) Random.nextBytes(4 * 1024 * 1024) else ByteArray(0)

        val workers = (0 until streams).map {
            async(Dispatchers.IO) {
                val buf = ByteArray(64 * 1024)
                while (isActive && SystemClock.elapsedRealtime() < deadline) {
                    val c = if (upload) conn("/__up") else conn("/__down?bytes=50000000")
                    try {
                        if (upload) {
                            c.requestMethod = "POST"
                            c.doOutput = true
                            c.setFixedLengthStreamingMode(payload.size)
                            c.setRequestProperty("Content-Type", "application/octet-stream")
                            c.outputStream.use { out ->
                                var off = 0
                                while (off < payload.size && isActive && SystemClock.elapsedRealtime() < deadline) {
                                    val n = minOf(buf.size, payload.size - off)
                                    out.write(payload, off, n)
                                    off += n
                                    bytes.addAndGet(n.toLong())
                                }
                            }
                            runCatching { c.inputStream.use { it.readBytes() } }
                        } else {
                            c.inputStream.use { ins ->
                                while (isActive && SystemClock.elapsedRealtime() < deadline) {
                                    val n = ins.read(buf)
                                    if (n <= 0) break
                                    bytes.addAndGet(n.toLong())
                                }
                            }
                        }
                    } catch (_: Throwable) {
                        if (!isActive) break
                    } finally {
                        open.remove(c); c.disconnect()
                    }
                }
            }
        }

        // Pemantau: kecepatan live + hasil akhir setelah masa pemanasan
        var warmBytes = -1L
        var warmT = 0L
        var lastB = 0L
        var lastT = t0
        val live = ArrayList<Float>()
        while (SystemClock.elapsedRealtime() < deadline) {
            delay(250)
            val now = SystemClock.elapsedRealtime()
            val b = bytes.get()
            val inst = (b - lastB) * 8.0 / ((now - lastT).coerceAtLeast(1) / 1000.0) / 1e6
            lastB = b; lastT = now
            if (warmBytes < 0 && now - t0 >= WARMUP_MS) {
                warmBytes = b; warmT = now
            }
            live.add(inst.toFloat())
            val smooth = live.takeLast(6).average()
            state.update { it.copy(liveMbps = smooth, progress = ((now - t0).toFloat() / DURATION_MS).coerceIn(0f, 1f), live = live.toList()) }
        }
        workers.awaitAll()
        val end = SystemClock.elapsedRealtime()
        val b = bytes.get()
        if (b == 0L) error(tr("Tidak ada data yang terkirim — periksa koneksi internet", "No data transferred — check your internet connection"))
        if (warmBytes < 0) b * 8.0 / ((end - t0) / 1000.0) / 1e6
        else (b - warmBytes) * 8.0 / ((end - warmT).coerceAtLeast(1) / 1000.0) / 1e6
    }
}

/* ------------------------------ PING & DNS ------------------------------ */

data class PingState(
    val running: Boolean = false,
    val lines: List<String> = emptyList(),
    val times: List<Double> = emptyList(),
    val sent: Int = 0,
    val method: String? = null,
)

object PingTool {
    val state = MutableStateFlow(PingState())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private var proc: Process? = null
    private val timeRe = Regex("time[=<]([0-9.]+)\\s*ms")

    private fun log(s: String) = state.update { it.copy(lines = (it.lines + s).takeLast(300)) }

    fun ping(host: String, count: Int) {
        stop()
        job = scope.launch {
            state.value = PingState(running = true)
            try {
                val ok = icmp(host, count)
                if (!ok) tcp(host, count)
            } catch (e: Throwable) {
                if (e !is kotlinx.coroutines.CancellationException) log(tr("Gagal: ${e.message}", "Failed: ${e.message}"))
            } finally {
                state.update { it.copy(running = false) }
            }
        }
    }

    fun dns(host: String) {
        stop()
        job = scope.launch {
            state.value = PingState(running = true, method = "DNS")
            try {
                log(tr("Resolusi DNS: $host", "DNS lookup: $host"))
                val t0 = System.nanoTime()
                val addrs = InetAddress.getAllByName(host)
                val ms = (System.nanoTime() - t0) / 1e6
                addrs.forEach { a -> log("  ${if (a is java.net.Inet6Address) "AAAA" else "A   "}  ${a.hostAddress}") }
                log(String.format(java.util.Locale.US, tr("Selesai dalam %.1f ms (%d alamat)", "Done in %.1f ms (%d addresses)"), ms, addrs.size))
                log(tr("Catatan: hasil bisa dari cache sistem; jalankan dua kali untuk membandingkan.", "Note: the result may come from the system cache; run twice to compare."))
            } catch (e: Throwable) {
                if (e !is kotlinx.coroutines.CancellationException) log(tr("Gagal resolusi: ${e.message}", "Lookup failed: ${e.message}"))
            } finally {
                state.update { it.copy(running = false) }
            }
        }
    }

    fun stop() {
        proc?.destroy()
        proc = null
        job?.cancel()
    }

    /** Ping ICMP lewat /system/bin/ping. Mengembalikan false jika tidak tersedia. */
    /** Host aman untuk argumen ping: hanya huruf/angka/.-:% dan tidak diawali "-" (bukan opsi perintah). */
    private fun validHost(h: String) = h.isNotEmpty() && h.length <= 253 && !h.startsWith("-") &&
        h.all { it.isLetterOrDigit() || it in ".-:%_" }

    private suspend fun icmp(host: String, count: Int): Boolean {
        if (!validHost(host)) return false
        val p = try {
            ProcessBuilder("/system/bin/ping", "-c", "$count", "-i", "0.5", "-W", "2", host).redirectErrorStream(true).start()
        } catch (_: Throwable) {
            return false
        }
        proc = p
        state.update { it.copy(method = "ICMP") }
        var gotAny = false
        BufferedReader(InputStreamReader(p.inputStream)).use { r ->
            while (true) {
                coroutineContext.ensureActive()
                val line = r.readLine() ?: break
                gotAny = true
                log(line)
                timeRe.find(line)?.groupValues?.get(1)?.toDoubleOrNull()?.let { t ->
                    state.update { it.copy(times = it.times + t) }
                }
                if (line.contains("icmp_seq")) state.update { it.copy(sent = it.sent + 1) }
            }
        }
        val code = p.waitFor()
        proc = null
        if (code == 2 && state.value.times.isEmpty()) {
            log(tr("ICMP tidak tersedia/ditolak, beralih ke TCP port 443…", "ICMP unavailable/blocked, switching to TCP port 443…"))
            return false
        }
        return gotAny
    }

    private suspend fun tcp(host: String, count: Int) {
        state.update { it.copy(method = "TCP:443") }
        val addr = InetAddress.getByName(host)
        log(tr("TCP ping ke ${addr.hostAddress}:443", "TCP ping to ${addr.hostAddress}:443"))
        repeat(count) { i ->
            coroutineContext.ensureActive()
            state.update { it.copy(sent = it.sent + 1) }
            try {
                Socket().use { s ->
                    val t0 = System.nanoTime()
                    s.connect(InetSocketAddress(addr, 443), 2000)
                    val ms = (System.nanoTime() - t0) / 1e6
                    state.update { it.copy(times = it.times + ms) }
                    log(String.format(java.util.Locale.US, "seq=%d time=%.1f ms", i + 1, ms))
                }
            } catch (e: Throwable) {
                log(tr("seq=${i + 1} gagal: ${e.message}", "seq=${i + 1} failed: ${e.message}"))
            }
            delay(500)
        }
    }
}
