package id.periyadi.pydroid.hide

import android.content.Context
import android.os.Environment
import com.google.crypto.tink.InsecureSecretKeyAccess
import com.google.crypto.tink.KeyTemplates
import com.google.crypto.tink.KeysetHandle
import com.google.crypto.tink.StreamingAead
import com.google.crypto.tink.TinkProtoKeysetFormat
import com.google.crypto.tink.streamingaead.StreamingAeadConfig
import id.periyadi.pydroid.util.tr
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * PY-Hide — brankas file terenkripsi.
 *
 * Desain:
 * - Satu kunci induk acak (keyset Tink AES256_GCM_HKDF_1MB, StreamingAead) mengenkripsi semua file.
 * - Kunci induk dibungkus (AES-256-GCM) oleh kunci turunan kata sandi dan kunci turunan kode pemulihan
 *   (PBKDF2-HMAC-SHA256), disimpan di header `.pyhide` di folder brankas. Sidik jari: lihat [BioLock].
 * - Tiap file disimpan sebagai `<id>.pyh` berisi: "PYH1" + metadata JSON + isi file, terenkripsi utuh,
 *   dengan associated data = id (file tidak bisa ditukar diam-diam).
 * - Indeks `index.pyh` (terenkripsi) mempercepat daftar; bila rusak/hilang, dibangun ulang dari metadata tiap file.
 * - File asli baru dihapus setelah salinan terenkripsi didekripsi ulang dan hash SHA-256-nya cocok.
 */
object Vault {
    data class Entry(val id: String, val name: String, val dir: String, val size: Long, val mtime: Long) {
        val path get() = if (dir.isEmpty()) name else "$dir/$name"
    }

    class WrongSecret : Exception()
    class NoSpace(val need: Long, val free: Long) : Exception()
    class Corrupt(msg: String) : Exception(msg)

    private const val HEADER = ".pyhide"
    private const val INDEX = "index.pyh"
    private const val EXT = ".pyh"
    private const val MAGIC = "PYH1"
    private const val ITER = 310_000
    private const val RESERVE = 200L * 1024 * 1024

    val dir: File get() = File(Environment.getExternalStorageDirectory(), "PY-Hide")
    private val header get() = File(dir, HEADER)

    /** Kunci induk & daftar isi selama brankas terbuka (null = terkunci). */
    private var keyset: ByteArray? = null
    private var aead: StreamingAead? = null
    val entries = MutableStateFlow<List<Entry>?>(null)
    val unlocked = MutableStateFlow(false)

    /** File dari File Manager yang menunggu dipindahkan ke brankas. */
    val pendingAdd = MutableStateFlow<List<String>>(emptyList())

    /** Sedang membuka file di aplikasi lain → jangan kunci saat PY-Droid ke latar. */
    @Volatile var viewing = false
    @Volatile var lastUse = 0L

    private val rnd = SecureRandom()

    init {
        StreamingAeadConfig.register()
    }

    fun exists() = header.isFile

    // ---------------- Kunci & pembungkus ----------------

    private fun pbkdf2(secret: CharArray, salt: ByteArray, iter: Int): ByteArray {
        val spec = PBEKeySpec(secret, salt, iter, 256)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun b64(b: ByteArray): String = Base64.getEncoder().encodeToString(b)
    private fun unb64(s: String): ByteArray = Base64.getDecoder().decode(s)

    /** Bungkus [plain] dengan kunci turunan [secret]. */
    private fun wrap(secret: CharArray, plain: ByteArray, ad: String): JSONObject {
        val salt = ByteArray(16).also(rnd::nextBytes)
        val iv = ByteArray(12).also(rnd::nextBytes)
        val k = pbkdf2(secret, salt, ITER)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, SecretKeySpec(k, "AES"), GCMParameterSpec(128, iv))
        c.updateAAD(ad.toByteArray())
        val ct = c.doFinal(plain)
        k.fill(0)
        return JSONObject().put("salt", b64(salt)).put("iter", ITER).put("iv", b64(iv)).put("ct", b64(ct))
    }

    private fun unwrap(secret: CharArray, o: JSONObject, ad: String): ByteArray {
        val k = pbkdf2(secret, unb64(o.getString("salt")), o.getInt("iter"))
        return try {
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, SecretKeySpec(k, "AES"), GCMParameterSpec(128, unb64(o.getString("iv"))))
            c.updateAAD(ad.toByteArray())
            c.doFinal(unb64(o.getString("ct")))
        } catch (e: javax.crypto.AEADBadTagException) {
            throw WrongSecret()
        } finally {
            k.fill(0)
        }
    }

    private fun readHeader(): JSONObject = JSONObject(header.readText())

    private fun writeHeader(o: JSONObject) {
        val tmp = File(dir, "$HEADER.tmp")
        tmp.writeText(o.toString())
        if (!tmp.renameTo(header)) {
            header.delete(); if (!tmp.renameTo(header)) throw Corrupt("header")
        }
    }

    /** Kode pemulihan 20 karakter (±100 bit), dikelompokkan 4×5: "K7QM2-XRP4A-…". */
    fun newRecoveryCode(): String {
        val a = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789" // tanpa 0/O/1/I agar tidak tertukar
        val raw = (1..20).map { a[rnd.nextInt(a.length)] }.joinToString("")
        return raw.chunked(5).joinToString("-")
    }

    /** Normalisasi kode ketikan pengguna: huruf besar, buang spasi/tanda hubung. */
    fun normCode(s: String) = s.uppercase().filter { it.isLetterOrDigit() }

    /** Buat brankas baru dengan [code] dari [newRecoveryCode] yang SUDAH dikonfirmasi pengguna. */
    fun create(password: CharArray, code: String) {
        check(!exists()) { "PY-Hide already exists" }
        dir.mkdirs()
        File(dir, ".nomedia").createNewFile()
        val h = KeysetHandle.generateNew(KeyTemplates.get("AES256_GCM_HKDF_1MB"))
        val ks = TinkProtoKeysetFormat.serializeKeyset(h, InsecureSecretKeyAccess.get())
        val o = JSONObject()
            .put("v", 1)
            .put("pw", wrap(password, ks, "pw"))
            .put("rc", wrap(normCode(code).toCharArray(), ks, "rc"))
        writeHeader(o)
        open(ks)
        ks.fill(0)
        saveIndex(emptyList())
        entries.value = emptyList()
    }

    private fun open(ks: ByteArray) {
        val h = TinkProtoKeysetFormat.parseKeyset(ks, InsecureSecretKeyAccess.get())
        aead = h.getPrimitive(StreamingAead::class.java)
        keyset = ks.copyOf()
        unlocked.value = true
        lastUse = System.currentTimeMillis()
    }

    /** Kunci induk mentah selama terbuka (untuk dibungkus sidik jari). */
    internal fun rawKeyset(): ByteArray? = keyset?.copyOf()

    fun unlockPassword(password: CharArray) {
        val ks = unwrap(password, readHeader().getJSONObject("pw"), "pw")
        open(ks); loadEntries()
    }

    fun unlockKeyset(ks: ByteArray) {
        open(ks); loadEntries()
    }

    /** Lupa kata sandi: buka dengan kode pemulihan lalu pasang kata sandi baru. */
    fun recover(code: String, newPassword: CharArray) {
        val o = readHeader()
        val ks = unwrap(normCode(code).toCharArray(), o.getJSONObject("rc"), "rc")
        o.put("pw", wrap(newPassword, ks, "pw"))
        writeHeader(o)
        open(ks); loadEntries()
    }

    fun changePassword(old: CharArray, new: CharArray) {
        val o = readHeader()
        val ks = unwrap(old, o.getJSONObject("pw"), "pw")
        o.put("pw", wrap(new, ks, "pw"))
        writeHeader(o)
    }

    /** Kunci brankas & hapus salinan sementara. */
    fun lock(ctx: Context) {
        keyset?.fill(0)
        keyset = null
        aead = null
        entries.value = null
        unlocked.value = false
        viewing = false
        wipeTemp(ctx)
    }

    fun wipeTemp(ctx: Context) {
        runCatching { File(ctx.cacheDir, "pyhide").deleteRecursively() }
    }

    private fun need(): StreamingAead = aead ?: throw IllegalStateException("locked")

    // ---------------- Indeks ----------------

    private fun entryJson(e: Entry) = JSONObject().put("id", e.id).put("name", e.name).put("dir", e.dir)
        .put("size", e.size).put("mtime", e.mtime)

    private fun entryOf(o: JSONObject) =
        Entry(o.getString("id"), o.getString("name"), o.optString("dir", ""), o.optLong("size"), o.optLong("mtime"))

    private fun saveIndex(list: List<Entry>) {
        val arr = JSONArray().also { a -> list.forEach { a.put(entryJson(it)) } }
        val tmp = File(dir, "$INDEX.tmp")
        need().newEncryptingStream(tmp.outputStream(), "index".toByteArray()).use { it.write(arr.toString().toByteArray()) }
        val target = File(dir, INDEX)
        if (!tmp.renameTo(target)) { target.delete(); tmp.renameTo(target) }
    }

    private fun loadEntries() {
        val idx = File(dir, INDEX)
        val list = runCatching {
            val text = need().newDecryptingStream(idx.inputStream(), "index".toByteArray()).use { it.readBytes() }.decodeToString()
            val a = JSONArray(text)
            (0 until a.length()).map { entryOf(a.getJSONObject(it)) }
        }.getOrNull()
        // Indeks hilang/rusak, atau ada file .pyh yang belum tercatat → bangun ulang dari metadata tiap file
        val onDisk = dir.listFiles { f -> f.name.endsWith(EXT) && f.name != INDEX }?.map { it.name.removeSuffix(EXT) }?.toSet().orEmpty()
        entries.value = if (list != null && list.map { it.id }.toSet() == onDisk) list else rebuild(onDisk).also { saveIndex(it) }
    }

    private fun rebuild(ids: Set<String>): List<Entry> = ids.mapNotNull { id ->
        runCatching { openData(id).use { (meta, _) -> meta } }.getOrNull()
    }.sortedBy { it.path.lowercase() }

    // ---------------- Isi file ----------------

    private fun dataFile(id: String) = File(dir, id + EXT)

    /** Buka aliran dekripsi file [id]: (metadata, aliran isi). */
    private fun openData(id: String): Pair<Entry, InputStream> {
        val ins = DataInputStream(need().newDecryptingStream(dataFile(id).inputStream(), id.toByteArray()).buffered())
        val magic = ByteArray(4).also { ins.readFully(it) }
        if (magic.decodeToString() != MAGIC) { ins.close(); throw Corrupt("magic") }
        val len = ins.readInt()
        if (len !in 2..65536) { ins.close(); throw Corrupt("meta") }
        val meta = ByteArray(len).also { ins.readFully(it) }
        return entryOf(JSONObject(meta.decodeToString())) to ins
    }

    private inline fun <T> Pair<Entry, InputStream>.use(block: (Pair<Entry, InputStream>) -> T): T =
        second.use { block(this) }

    private fun newId(): String {
        val b = ByteArray(12).also(rnd::nextBytes)
        return b.joinToString("") { "%02x".format(it) }
    }

    private fun sha(): MessageDigest = MessageDigest.getInstance("SHA-256")

    /**
     * Enkripsi satu file ke brankas lalu verifikasi. File asli TIDAK dihapus di sini.
     * Mengembalikan entri baru, atau melempar exception (salinan setengah jadi dibersihkan).
     */
    private fun encryptOne(src: File, vdir: String): Entry {
        val free = dir.usableSpace
        if (src.length() + RESERVE > free) throw NoSpace(src.length(), free)
        val id = newId()
        val e = Entry(id, src.name, vdir, src.length(), src.lastModified())
        val part = File(dir, "$id$EXT.part")
        val target = dataFile(id)
        try {
            val md = sha()
            DataOutputStream(need().newEncryptingStream(part.outputStream(), id.toByteArray()).buffered(256 * 1024)).use { out ->
                out.write(MAGIC.toByteArray())
                val meta = entryJson(e).toString().toByteArray()
                out.writeInt(meta.size); out.write(meta)
                src.inputStream().use { ins ->
                    val buf = ByteArray(256 * 1024)
                    while (true) {
                        val n = ins.read(buf); if (n < 0) break
                        md.update(buf, 0, n); out.write(buf, 0, n)
                    }
                }
            }
            if (!part.renameTo(target)) throw Corrupt("rename")
            // Verifikasi: dekripsi ulang seluruh isi & bandingkan hash dan ukuran
            val want = md.digest()
            val md2 = sha()
            var total = 0L
            openData(id).use { (_, ins) ->
                val buf = ByteArray(256 * 1024)
                while (true) {
                    val n = ins.read(buf); if (n < 0) break
                    md2.update(buf, 0, n); total += n
                }
            }
            if (total != src.length() || !want.contentEquals(md2.digest())) throw Corrupt("verify")
            return e
        } catch (t: Throwable) {
            part.delete(); target.delete()
            throw t
        }
    }

    data class Progress(val label: String, val done: Int, val total: Int, val current: String)
    val progress = MutableStateFlow<Progress?>(null)

    /** Hasil operasi massal: berhasil, gagal, pesan error pertama. */
    data class Outcome(val ok: Int, val failed: Int, val firstError: String?)

    /**
     * Pindahkan file/folder [paths] ke brankas (folder ke [baseDir] brankas, mempertahankan struktur).
     * Asli dihapus HANYA setelah salinan terverifikasi; indeks disimpan setelah tiap file.
     */
    fun add(paths: List<String>, baseDir: String, label: String): Outcome {
        val jobs = mutableListOf<Pair<File, String>>() // (file, folder virtual)
        val roots = paths.map { File(it) }
        val vaultCanon = dir.canonicalPath
        fun insideVault(f: File) = f.canonicalPath.let { it == vaultCanon || it.startsWith(vaultCanon + File.separator) }
        for (r in roots) {
            if (insideVault(r)) continue // jangan masukkan brankas ke dirinya
            if (r.isDirectory) {
                // Lewati folder PY-Hide bila berada di dalam folder yang dipilih (mis. memilih seluruh Internal)
                r.walkTopDown().onEnter { !insideVault(it) }.filter { it.isFile && !insideVault(it) }.forEach { f ->
                    val rel = f.parentFile!!.relativeTo(r.parentFile!!).invariantSeparatorsPath
                    jobs += f to listOf(baseDir, rel).filter { it.isNotEmpty() }.joinToString("/")
                }
            } else if (r.isFile) jobs += r to baseDir
        }
        var ok = 0
        var failed = 0
        var err: String? = null
        val list = entries.value.orEmpty().toMutableList()
        val emptied = mutableSetOf<File>() // folder yang kehilangan file karena dipindah
        try {
            jobs.forEachIndexed { i, (f, vdir) ->
                progress.value = Progress(label, i, jobs.size, f.name)
                try {
                    val e = encryptOne(f, vdir)
                    list += e
                    saveIndex(list)
                    entries.value = list.toList()
                    if (f.delete()) f.parentFile?.let { emptied += it }
                    else err = err ?: tr("Tersalin ke PY-Hide, tapi file asli tidak bisa dihapus: ${f.name}", "Copied to PY-Hide, but the original could not be deleted: ${f.name}")
                    ok++
                } catch (t: Throwable) {
                    failed++
                    err = err ?: when (t) {
                        is NoSpace -> tr("Ruang tidak cukup untuk ${f.name}", "Not enough space for ${f.name}")
                        else -> "${f.name}: ${t.message ?: t.javaClass.simpleName}"
                    }
                    if (t is NoSpace) return Outcome(ok, failed + (jobs.size - i - 1), err)
                }
                lastUse = System.currentTimeMillis()
            }
        } finally {
            progress.value = null
            // Hapus hanya folder yang menjadi kosong karena isinya dipindah, naik sampai folder yang dipilih
            val stops = roots.filter { it.isDirectory }.map { it.canonicalPath }
            emptied.sortedByDescending { it.canonicalPath.length }.forEach { start ->
                var d: File? = start
                while (d != null && stops.any { s -> d!!.canonicalPath == s || d!!.canonicalPath.startsWith(s + File.separator) }) {
                    if (d.listFiles()?.isEmpty() != true || !d.delete()) break
                    if (d.canonicalPath in stops) break
                    d = d.parentFile
                }
            }
        }
        return Outcome(ok, failed, err)
    }

    /** Dekripsi [e] ke [out] (file baru). Mengembalikan jumlah byte. Melempar bila rusak/ukuran tak cocok. */
    private fun decryptTo(e: Entry, out: File): Long {
        val free = (out.parentFile ?: out).usableSpace
        if (e.size + RESERVE > free) throw NoSpace(e.size, free)
        var total = 0L
        try {
            openData(e.id).use { (_, ins) ->
                out.outputStream().use { o ->
                    val buf = ByteArray(256 * 1024)
                    while (true) {
                        val n = ins.read(buf); if (n < 0) break
                        o.write(buf, 0, n); total += n
                    }
                }
            }
            if (total != e.size) throw Corrupt("size")
        } catch (t: Throwable) {
            out.delete(); throw t
        }
        return total
    }

    /** Salinan sementara untuk dibuka aplikasi lain (dihapus saat dikunci). */
    fun openTemp(ctx: Context, e: Entry): File {
        val d = File(ctx.cacheDir, "pyhide/${e.id}").also { it.mkdirs() }
        val f = File(d, e.name)
        if (!f.isFile || f.length() != e.size) decryptTo(e, f)
        lastUse = System.currentTimeMillis()
        return f
    }

    /** Keluarkan [items] ke [destRoot] (struktur folder dipertahankan). Data brankas dihapus setelah berhasil. */
    fun extract(items: List<Entry>, destRoot: File, label: String): Outcome {
        var ok = 0
        var failed = 0
        var err: String? = null
        val list = entries.value.orEmpty().toMutableList()
        try {
            items.forEachIndexed { i, e ->
                progress.value = Progress(label, i, items.size, e.name)
                try {
                    val d = if (e.dir.isEmpty()) destRoot else File(destRoot, e.dir)
                    d.mkdirs()
                    val out = id.periyadi.pydroid.tools.FileOps.uniqueTarget(d, e.name)
                    decryptTo(e, out)
                    out.setLastModified(e.mtime)
                    dataFile(e.id).delete()
                    list.removeAll { it.id == e.id }
                    saveIndex(list)
                    entries.value = list.toList()
                    ok++
                } catch (t: Throwable) {
                    failed++
                    err = err ?: "${e.name}: ${if (t is NoSpace) tr("ruang tidak cukup", "not enough space") else t.message ?: t.javaClass.simpleName}"
                }
                lastUse = System.currentTimeMillis()
            }
        } finally {
            progress.value = null
        }
        return Outcome(ok, failed, err)
    }

    /** Hapus permanen dari brankas. */
    fun delete(items: List<Entry>): Int {
        val list = entries.value.orEmpty().toMutableList()
        var n = 0
        for (e in items) {
            if (dataFile(e.id).delete() || !dataFile(e.id).exists()) { list.removeAll { it.id == e.id }; n++ }
        }
        saveIndex(list)
        entries.value = list.toList()
        lastUse = System.currentTimeMillis()
        return n
    }

    // ---------------- Penundaan salah sandi ----------------

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("pyhide", Context.MODE_PRIVATE)

    /** Sisa waktu tunggu (ms) sebelum boleh mencoba lagi. */
    fun waitMs(ctx: Context): Long = (prefs(ctx).getLong("until", 0) - System.currentTimeMillis()).coerceAtLeast(0)

    fun onFail(ctx: Context) {
        val p = prefs(ctx)
        val n = p.getInt("fails", 0) + 1
        val delay = if (n < 5) 0L else 30_000L shl (n - 5).coerceAtMost(6) // 30 dtk → 32 mnt
        p.edit().putInt("fails", n).putLong("until", System.currentTimeMillis() + delay).apply()
    }

    fun onSuccess(ctx: Context) {
        prefs(ctx).edit().putInt("fails", 0).putLong("until", 0).apply()
    }
}
