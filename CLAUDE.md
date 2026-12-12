# PY-Droid — aturan kerja

1. Sumber kode tunggal: GitHub `periyad1/PY-Droid`, branch `main`. Clone terbaru sebelum mengubah apa pun.
2. Versi berikutnya = tag rilis terbaru di GitHub + 1. Jangan menebak dari ingatan sesi.
3. APK hanya dirakit oleh GitHub Actions (tag `vX.Y.Z` → Releases). Jangan mengganti keystore tanpa persetujuan: tanda tangan berbeda membuat update tidak bisa dipasang.
4. UI dua bahasa: setiap teks yang tampil ditulis sebagai `tr("Indonesia", "English")` (util/Lang.kt). Fitur latar (overlay) harus tetap ringan: interval sampling ≥ 1,5 detik.
