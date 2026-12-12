package id.periyadi.pydroid.util

import java.util.Locale

/**
 * Bahasa aplikasi. [english] diatur oleh AppSettings; UI disusun ulang saat bahasa berubah
 * (lihat key(lang) di MainActivity), jadi tr() cukup membaca nilai sekarang.
 */
object Lang {
    @Volatile
    var english: Boolean = false

    val locale: Locale get() = if (english) Locale.US else Locale("id", "ID")
}

/** Teks dua bahasa: Indonesia (bawaan) dan Inggris. */
fun tr(id: String, en: String): String = if (Lang.english) en else id
