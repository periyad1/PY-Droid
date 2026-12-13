package id.periyadi.pydroid.tools

import id.periyadi.pydroid.util.bytes
import id.periyadi.pydroid.util.tr
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.exception.ZipException
import org.apache.commons.compress.PasswordRequiredException
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream

/** Ekstrak & kompres arsip untuk File Manager. */
object Archive {
    sealed class Result {
        class Ok(val dir: File, val files: Int) : Result()
        object NeedPassword : Result()
        object WrongPassword : Result()
        class Failed(val msg: String) : Result()
    }

    private enum class Kind { ZIP, SEVENZ, RAR, TAR, TGZ, TBZ, TXZ, GZ, BZ2, XZ }

    private fun kind(name: String): Kind? {
        val n = name.lowercase()
        return when {
            n.endsWith(".tar.gz") || n.endsWith(".tgz") -> Kind.TGZ
            n.endsWith(".tar.bz2") || n.endsWith(".tbz2") || n.endsWith(".tbz") -> Kind.TBZ
            n.endsWith(".tar.xz") || n.endsWith(".txz") -> Kind.TXZ
            n.endsWith(".tar") -> Kind.TAR
            n.endsWith(".zip") -> Kind.ZIP
            n.endsWith(".7z") -> Kind.SEVENZ
            n.endsWith(".rar") -> Kind.RAR
            n.endsWith(".gz") -> Kind.GZ
            n.endsWith(".bz2") -> Kind.BZ2
            n.endsWith(".xz") -> Kind.XZ
            else -> null
        }
    }

    fun isArchive(name: String) = kind(name) != null

    /** Nama folder tujuan: "foto.tar.gz" → "foto". */
    fun baseName(name: String): String {
        val n = name.lowercase()
        val ext = listOf(".tar.gz", ".tar.bz2", ".tar.xz", ".tgz", ".tbz2", ".tbz", ".txz", ".tar", ".zip", ".7z", ".rar", ".gz", ".bz2", ".xz")
            .firstOrNull { n.endsWith(it) } ?: ""
        return name.dropLast(ext.length).ifBlank { name }
    }

    /** Lindungi dari "zip slip": entri tidak boleh keluar dari folder tujuan. */
    private fun safe(dest: File, entry: String): File? {
        val clean = entry.replace('\\', '/').trimStart('/')
        if (clean.isEmpty()) return null
        val f = File(dest, clean)
        val root = dest.canonicalPath + File.separator
        return if (f.canonicalPath.startsWith(root)) f else null
    }

    private class Ctx(val dest: File, val label: String, val total: Int) {
        var done = 0
        fun step(name: String) {
            done++
            FileOps.progress.value = OpProgress(label, done, total, name.substringAfterLast('/'))
        }
    }

    private fun write(c: Ctx, name: String, dir: Boolean, input: (File) -> Unit) {
        val f = safe(c.dest, name) ?: return
        if (dir) { f.mkdirs(); return }
        f.parentFile?.mkdirs()
        input(f)
        c.step(name)
    }

    /** Sisa ruang minimum yang dijaga agar HP tidak penuh (arsip "bom" / arsip sangat besar). */
    private const val RESERVE = 200L * 1024 * 1024

    private class NoSpace(val need: Long, val free: Long) : Exception()

    private fun ensureSpace(dest: File, need: Long) {
        val free = dest.usableSpace
        if (need + RESERVE > free) throw NoSpace(need, free)
    }

    /** Salin sambil berhenti bila ruang hampir habis (untuk format yang ukurannya tak diketahui di awal). */
    private fun copy(ins: InputStream, f: File) = f.outputStream().use { out ->
        val buf = ByteArray(64 * 1024)
        var sinceCheck = 0L
        while (true) {
            val n = ins.read(buf)
            if (n < 0) break
            out.write(buf, 0, n)
            sinceCheck += n
            if (sinceCheck > 16L * 1024 * 1024) {
                sinceCheck = 0
                if (f.usableSpace < RESERVE) throw NoSpace(0, f.usableSpace)
            }
        }
    }

    /**
     * Ekstrak [src] ke [dest] (dibuat bila belum ada).
     * [password] dipakai untuk ZIP/7z/RAR bersandi.
     */
    fun extract(src: File, dest: File, password: String?): Result {
        val k = kind(src.name) ?: return Result.Failed(tr("Format tidak dikenal", "Unknown format"))
        val label = tr("Mengekstrak", "Extracting")
        dest.mkdirs()
        return try {
            val c = when (k) {
                Kind.ZIP -> zip(src, dest, password, label)
                Kind.SEVENZ -> sevenZ(src, dest, password, label)
                Kind.RAR -> rar(src, dest, password, label)
                Kind.TAR -> tar(src.inputStream().buffered(), dest, label)
                Kind.TGZ -> tar(GzipCompressorInputStream(src.inputStream().buffered()), dest, label)
                Kind.TBZ -> tar(BZip2CompressorInputStream(src.inputStream().buffered()), dest, label)
                Kind.TXZ -> tar(XZCompressorInputStream(src.inputStream().buffered()), dest, label)
                Kind.GZ -> single(GzipCompressorInputStream(src.inputStream().buffered()), src, dest, label)
                Kind.BZ2 -> single(BZip2CompressorInputStream(src.inputStream().buffered()), src, dest, label)
                Kind.XZ -> single(XZCompressorInputStream(src.inputStream().buffered()), src, dest, label)
            }
            Result.Ok(dest, c)
        } catch (e: NoSpace) {
            Result.Failed(
                if (e.need > 0) tr("Ruang penyimpanan tidak cukup: butuh ${e.need.bytes()}, tersedia ${e.free.bytes()}.", "Not enough storage: needs ${e.need.bytes()}, ${e.free.bytes()} available.")
                else tr("Dihentikan: ruang penyimpanan hampir habis.", "Stopped: storage is almost full."),
            )
        } catch (e: NeedPw) {
            Result.NeedPassword
        } catch (e: BadPw) {
            Result.WrongPassword
        } catch (e: PasswordRequiredException) {
            Result.NeedPassword
        } catch (e: com.github.junrar.exception.UnsupportedRarV5Exception) {
            Result.Failed(tr("RAR versi 5 belum didukung. Ekstrak dengan aplikasi lain (mis. RAR dari RARLAB).", "RAR v5 isn't supported yet. Extract it with another app (e.g. RAR by RARLAB)."))
        } catch (e: OutOfMemoryError) {
            Result.Failed(tr("Memori tidak cukup", "Not enough memory"))
        } catch (e: Throwable) {
            Result.Failed(e.message ?: e.javaClass.simpleName)
        } finally {
            FileOps.progress.value = null
        }
    }

    private class NeedPw : Exception()
    private class BadPw : Exception()

    private fun zip(src: File, dest: File, pw: String?, label: String): Int {
        val z = ZipFile(src, pw?.toCharArray())
        if (z.isEncrypted && pw.isNullOrEmpty()) throw NeedPw()
        val headers = z.fileHeaders
        ensureSpace(dest, headers.sumOf { it.uncompressedSize.coerceAtLeast(0) })
        val c = Ctx(dest, label, headers.count { !it.isDirectory })
        for (h in headers) {
            try {
                write(c, h.fileName, h.isDirectory) { f -> z.getInputStream(h).use { copy(it, f) } }
            } catch (e: ZipException) {
                if (e.type == ZipException.Type.WRONG_PASSWORD) throw BadPw()
                throw e
            }
        }
        z.close()
        return c.done
    }

    private fun sevenZ(src: File, dest: File, pw: String?, label: String): Int {
        val b = SevenZFile.builder().setFile(src)
        if (!pw.isNullOrEmpty()) b.setPassword(pw.toCharArray())
        b.get().use { sz ->
            ensureSpace(dest, sz.entries.sumOf { if (it.hasStream()) it.size.coerceAtLeast(0) else 0L })
            val total = sz.entries.count { !it.isDirectory }
            val c = Ctx(dest, label, total)
            var e = sz.nextEntry
            val buf = ByteArray(64 * 1024)
            while (e != null) {
                write(c, e.name, e.isDirectory) { f ->
                    try {
                        f.outputStream().use { out ->
                            while (true) {
                                val n = sz.read(buf)
                                if (n < 0) break
                                out.write(buf, 0, n)
                                if (f.length() % (16L * 1024 * 1024) < n && f.usableSpace < RESERVE) throw NoSpace(0, f.usableSpace)
                            }
                        }
                    } catch (x: PasswordRequiredException) {
                        throw x
                    } catch (x: java.io.IOException) {
                        if (!pw.isNullOrEmpty()) throw BadPw()
                        throw x
                    }
                }
                e = sz.nextEntry
            }
            return c.done
        }
    }

    private fun rar(src: File, dest: File, pw: String?, label: String): Int {
        val arc = if (pw.isNullOrEmpty()) com.github.junrar.Archive(src) else com.github.junrar.Archive(src, pw)
        arc.use { a ->
            val headers = a.fileHeaders
            if (pw.isNullOrEmpty() && (a.isEncrypted || headers.any { it.isEncrypted })) throw NeedPw()
            ensureSpace(dest, headers.sumOf { it.fullUnpackSize.coerceAtLeast(0) })
            val c = Ctx(dest, label, headers.count { !it.isDirectory })
            for (h in headers) {
                write(c, h.fileName, h.isDirectory) { f ->
                    try {
                        f.outputStream().use { a.extractFile(h, it) }
                    } catch (x: com.github.junrar.exception.RarException) {
                        if (!pw.isNullOrEmpty()) throw BadPw()
                        throw x
                    }
                }
            }
            return c.done
        }
    }

    private fun tar(ins: InputStream, dest: File, label: String): Int {
        TarArchiveInputStream(BufferedInputStream(ins)).use { t ->
            val c = Ctx(dest, label, 0)
            var e = t.nextEntry
            while (e != null) {
                if (!e.isSymbolicLink && !e.isLink) write(c, e.name, e.isDirectory) { f -> copy(t, f) }
                e = t.nextEntry
            }
            return c.done
        }
    }

    private fun single(ins: InputStream, src: File, dest: File, label: String): Int {
        ins.use {
            val c = Ctx(dest, label, 1)
            write(c, baseName(src.name), false) { f -> copy(it, f) }
            return c.done
        }
    }

    /** Kompres [paths] menjadi satu ZIP [target]. Mengembalikan jumlah item yang masuk. */
    fun compressZip(paths: List<String>, target: File): Int {
        val label = tr("Mengompres", "Compressing")
        var done = 0
        try {
            ZipFile(target).use { z ->
                for (p in paths) {
                    val f = File(p)
                    FileOps.progress.value = OpProgress(label, done, paths.size, f.name)
                    if (f.isDirectory) z.addFolder(f) else z.addFile(f)
                    done++
                }
            }
        } finally {
            FileOps.progress.value = null
        }
        return done
    }
}
