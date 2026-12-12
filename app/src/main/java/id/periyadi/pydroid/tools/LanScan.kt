package id.periyadi.pydroid.tools

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import id.periyadi.pydroid.util.tr
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.MulticastSocket
import java.net.Socket
import java.net.URL

data class LanHost(
    val ip: String,
    val name: String? = null,
    val ports: List<Int> = emptyList(),
    val upnp: String? = null,
    val isSelf: Boolean = false,
    val isGateway: Boolean = false,
    val latencyMs: Int? = null,
    val pinged: Boolean = false,
) {
    val sortKey: Int get() = ip.substringAfterLast('.').toIntOrNull() ?: 999

    fun kind(): String = when {
        isSelf -> tr("HP ini", "This phone")
        isGateway -> tr("Router / gateway", "Router / gateway")
        upnp?.contains("TV", true) == true || 8009 in ports || 8008 in ports -> tr("TV / Chromecast", "TV / Chromecast")
        62078 in ports -> "iPhone / iPad"
        9100 in ports || 631 in ports -> tr("Printer", "Printer")
        554 in ports -> tr("Kamera CCTV (RTSP)", "IP camera (RTSP)")
        445 in ports || 139 in ports -> tr("PC / NAS (berbagi file)", "PC / NAS (file sharing)")
        22 in ports -> tr("Server / Linux (SSH)", "Server / Linux (SSH)")
        5555 in ports -> tr("Perangkat Android (ADB)", "Android device (ADB)")
        80 in ports || 443 in ports || 8080 in ports -> tr("Perangkat dengan web panel", "Device with a web panel")
        else -> tr("Perangkat", "Device")
    }
}

data class LanState(
    val running: Boolean = false,
    val progress: Float = 0f,
    val subnet: String? = null,
    val hosts: List<LanHost> = emptyList(),
    val error: String? = null,
    val finishedAt: Long = 0L,
)

/** Pemindai perangkat di jaringan Wi-Fi yang sama (TCP + NetBIOS + UPnP/SSDP). */
object LanScan {
    val state = MutableStateFlow(LanState())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private val PORTS = intArrayOf(80, 443, 22, 445, 139, 554, 8080, 8008, 8009, 9100, 631, 62078, 5555, 53, 21, 23, 3389, 5000, 1900)

    fun stop() {
        job?.cancel(); state.update { it.copy(running = false) }
    }

    fun start(ctx: Context) {
        if (job?.isActive == true) return
        val app = ctx.applicationContext
        job = scope.launch {
            state.value = LanState(running = true)
            try {
                val cm = app.getSystemService(ConnectivityManager::class.java)
                val net = cm.activeNetwork
                val caps = net?.let { cm.getNetworkCapabilities(it) }
                if (caps == null || !(caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))) {
                    state.update { it.copy(running = false, error = tr("Hubungkan ke Wi-Fi dulu.", "Connect to Wi-Fi first.")) }; return@launch
                }
                val lp = cm.getLinkProperties(net)
                val la = lp?.linkAddresses?.firstOrNull { it.address is Inet4Address }
                    ?: run { state.update { it.copy(running = false, error = tr("Tidak ada alamat IPv4.", "No IPv4 address.")) }; return@launch }
                val self = la.address.hostAddress ?: ""
                val gw = lp?.routes?.firstOrNull { it.isDefaultRoute && it.gateway is Inet4Address }?.gateway?.hostAddress
                val base = self.substringBeforeLast('.')
                // Batasi ke /24 (maks. 254 alamat) agar cepat & tidak membebani jaringan
                state.update { it.copy(subnet = "$base.0/24" + if (la.prefixLength < 24) tr(" (bagian dari /${la.prefixLength})", " (part of /${la.prefixLength})") else "") }

                val upnp = async { ssdp(app) }
                val found = java.util.concurrent.ConcurrentHashMap<String, LanHost>()
                found[self] = LanHost(self, isSelf = true, isGateway = false, name = android.os.Build.MODEL)
                val gate = Semaphore(48)
                var done = 0
                coroutineScope {
                    (1..254).map { i ->
                        async {
                            gate.withPermit {
                                val ip = "$base.$i"
                                if (ip != self) probe(ip, gw)?.let { h ->
                                    found[ip] = h
                                    state.update { s -> s.copy(hosts = found.values.sortedBy { it.sortKey }) }
                                }
                                synchronized(this@LanScan) { done++ }
                                state.update { it.copy(progress = done / 254f) }
                            }
                        }
                    }.awaitAll()
                }
                // Buang artefak: banyak alamat tanpa balasan ping dengan port identik → itu router/proxy, bukan perangkat
                val suspects = found.values.filter { !it.pinged && !it.isSelf && !it.isGateway }
                suspects.groupBy { it.ports }.forEach { (_, g) -> if (g.size >= 8) g.forEach { found.remove(it.ip) } }
                // Nama: DNS balik + NetBIOS, lalu gabungkan info UPnP
                val names = upnp.await()
                val enriched = found.values.map { h ->
                    if (h.isSelf) h else {
                        val nm = h.name ?: netbios(h.ip) ?: reverseDns(h.ip)
                        h.copy(name = nm, upnp = names[h.ip])
                    }
                }.sortedBy { it.sortKey }
                state.update { it.copy(running = false, hosts = enriched, progress = 1f, finishedAt = System.currentTimeMillis()) }
            } catch (e: Throwable) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                state.update { it.copy(running = false, error = e.message) }
            }
        }
    }

    /** Ping ICMP sungguhan (hanya perangkat yang benar-benar ada yang membalas). Mengembalikan ms atau null. */
    private fun ping(ip: String): Int? = try {
        val p = ProcessBuilder("/system/bin/ping", "-c", "1", "-W", "1", ip).redirectErrorStream(true).start()
        val out = p.inputStream.bufferedReader().use { it.readText() }
        if (p.waitFor() == 0) Regex("time[=<]([0-9.]+)").find(out)?.groupValues?.get(1)?.toDoubleOrNull()?.toInt() ?: 1 else null
    } catch (_: Throwable) {
        null
    }

    /**
     * Perangkat dianggap ADA hanya bila membalas ping ATAU punya port yang benar-benar terbuka (handshake TCP selesai).
     * "Connection refused" sengaja TIDAK dihitung: sebagian router menjawab atas nama alamat kosong,
     * sehingga perangkat palsu bisa muncul.
     */
    private fun probe(ip: String, gw: String?): LanHost? {
        val pingMs = ping(ip)
        val open = ArrayList<Int>()
        var best: Int? = pingMs
        for (p in PORTS) {
            val t0 = System.nanoTime()
            try {
                Socket().use { s ->
                    s.connect(InetSocketAddress(ip, p), if (pingMs != null) 400 else 220)
                    open += p
                    val ms = ((System.nanoTime() - t0) / 1_000_000).toInt()
                    best = minOf(best ?: ms, ms)
                }
            } catch (_: Throwable) {
            }
            if (open.size >= 4) break
        }
        if (pingMs == null && open.isEmpty() && ip != gw) return null
        return LanHost(ip, ports = open.sorted(), isGateway = ip == gw, latencyMs = best, pinged = pingMs != null)
    }

    private fun reverseDns(ip: String): String? = try {
        val n = InetAddress.getByName(ip).canonicalHostName
        n.takeIf { it != ip && it.isNotBlank() }
    } catch (_: Throwable) {
        null
    }

    /** Nama NetBIOS (PC Windows, NAS Samba). */
    private fun netbios(ip: String): String? = try {
        DatagramSocket().use { s ->
            s.soTimeout = 400
            val q = byteArrayOf(
                0x13, 0x37, 0, 0, 0, 1, 0, 0, 0, 0, 0, 0, 0x20,
                0x43, 0x4b, *ByteArray(30) { 0x41.toByte() }, 0, 0, 0x21, 0, 1,
            )
            s.send(DatagramPacket(q, q.size, InetAddress.getByName(ip), 137))
            val buf = ByteArray(1024)
            val r = DatagramPacket(buf, buf.size)
            s.receive(r)
            val count = buf[56].toInt() and 0xff
            if (count < 1) null else String(buf, 57, 15).trim().takeIf { it.isNotEmpty() }
        }
    } catch (_: Throwable) {
        null
    }

    /** UPnP/SSDP: TV, router, media server mengumumkan nama & model. */
    private fun ssdp(ctx: Context): Map<String, String> {
        val out = HashMap<String, String>()
        val wm = ctx.getSystemService(WifiManager::class.java)
        val lock = wm.createMulticastLock("pydroid-ssdp").apply { setReferenceCounted(false) }
        try {
            lock.acquire()
            MulticastSocket().use { s ->
                s.soTimeout = 700
                val msg = "M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\nMAN: \"ssdp:discover\"\r\nMX: 2\r\nST: ssdp:all\r\n\r\n".toByteArray()
                val grp = InetAddress.getByName("239.255.255.250")
                repeat(2) { s.send(DatagramPacket(msg, msg.size, grp, 1900)) }
                val locs = HashMap<String, String>()
                val end = System.currentTimeMillis() + 3000
                val buf = ByteArray(2048)
                while (System.currentTimeMillis() < end) {
                    try {
                        val p = DatagramPacket(buf, buf.size)
                        s.receive(p)
                        val txt = String(buf, 0, p.length)
                        val loc = txt.lines().firstOrNull { it.startsWith("LOCATION:", true) }?.substringAfter(':')?.trim()
                        val ip = p.address.hostAddress ?: continue
                        if (loc != null && ip !in locs) locs[ip] = loc
                    } catch (_: java.net.SocketTimeoutException) {
                    }
                }
                for ((ip, loc) in locs) {
                    try {
                        val c = URL(loc).openConnection().apply { connectTimeout = 1500; readTimeout = 1500 }
                        val xml = c.getInputStream().bufferedReader().use { it.readText() }
                        fun tag(t: String) = Regex("<$t>([^<]*)</$t>").find(xml)?.groupValues?.get(1)?.trim()
                        val fn = tag("friendlyName")
                        val model = listOfNotNull(tag("manufacturer"), tag("modelName")).joinToString(" ")
                        out[ip] = listOfNotNull(fn, model.ifBlank { null }).joinToString(" · ")
                    } catch (_: Throwable) {
                    }
                }
            }
        } catch (_: Throwable) {
        } finally {
            runCatching { lock.release() }
        }
        return out
    }
}
