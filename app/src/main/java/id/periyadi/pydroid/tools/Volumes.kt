package id.periyadi.pydroid.tools

import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.storage.StorageManager
import android.os.storage.StorageVolume
import id.periyadi.pydroid.util.tr
import java.io.File

/**
 * Memori yang terpasang: internal, kartu SD, dan flashdisk USB (OTG).
 * Dengan izin "Akses semua file", Android mengizinkan membaca & menulis volume ini lewat jalur file biasa
 * (mis. /storage/1A2B-3C4D).
 */
object Volumes {
    data class Vol(val path: String, val label: String, val removable: Boolean, val usb: Boolean, val readOnly: Boolean)

    val internalPath: String get() = Environment.getExternalStorageDirectory().absolutePath

    private fun dirOf(v: StorageVolume): File? {
        val d = (if (Build.VERSION.SDK_INT >= 30) v.directory
        else runCatching { v.javaClass.getMethod("getPathFile").invoke(v) as File }.getOrNull()) ?: return null
        // Sebagian HP (mis. Samsung untuk USB OTG) melaporkan jalur sistem /mnt/media_rw/XXXX.
        // Pakai jalur normal /storage/XXXX bila ada — itu jalur yang dipakai aplikasi lain.
        if (d.absolutePath.startsWith("/mnt/media_rw/")) {
            val alt = File("/storage", d.name)
            if (alt.isDirectory && alt.canRead()) return alt
        }
        return d
    }

    /** Daftar volume terpasang; internal selalu pertama. */
    fun list(ctx: Context): List<Vol> {
        val sm = ctx.getSystemService(StorageManager::class.java) ?: return listOf(internal())
        val out = mutableListOf<Vol>()
        for (v in runCatching { sm.storageVolumes }.getOrDefault(emptyList())) {
            val state = v.state
            if (state != Environment.MEDIA_MOUNTED && state != Environment.MEDIA_MOUNTED_READ_ONLY) continue
            val dir = dirOf(v) ?: continue
            if (!v.isRemovable || v.isPrimary) continue
            val desc = runCatching { v.getDescription(ctx) }.getOrNull().orEmpty()
            val usb = desc.contains("usb", ignoreCase = true) || desc.contains("otg", ignoreCase = true)
            out += Vol(
                path = dir.absolutePath,
                label = desc.ifBlank { if (usb) tr("Flashdisk USB", "USB drive") else tr("Kartu SD", "SD card") },
                removable = true,
                usb = usb,
                readOnly = state == Environment.MEDIA_MOUNTED_READ_ONLY || !dir.canWrite(),
            )
        }
        return listOf(internal()) + out.distinctBy { it.path }
    }

    private fun internal() = Vol(internalPath, tr("Internal", "Internal"), removable = false, usb = false, readOnly = false)

    /** Volume yang memuat [path] (paling spesifik), atau null bila di luar semua volume. */
    fun of(path: String, vols: List<Vol>): Vol? =
        vols.filter { path == it.path || path.startsWith(it.path + "/") }.maxByOrNull { it.path.length }
}
