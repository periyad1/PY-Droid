# PY-Droid — aturan kerja

1. Sumber kode tunggal: GitHub `periyad1/PY-Droid`, branch `main`. Clone terbaru sebelum mengubah apa pun.
2. Versi berikutnya = rilis resmi terbaru di GitHub (releases/latest) + 1; abaikan tag uji `-ujiN`. Jangan menebak dari ingatan sesi.
3. APK hanya dirakit oleh GitHub Actions (tag `vX.Y.Z` → Releases). Jangan mengganti keystore tanpa persetujuan: tanda tangan berbeda membuat update tidak bisa dipasang. Kunci rilis tersimpan terenkripsi di `keystore/signing.enc` (old.jks + new.jks), dibuka dengan secret `PY_SIGN_PASS`; workflow menandatangani ulang APK dengan rotasi v3 (lama → baru).
4. UI dua bahasa: setiap teks yang tampil ditulis sebagai `tr("Indonesia", "English")` (util/Lang.kt). Fitur latar (overlay) harus tetap ringan: interval sampling ≥ 1,5 detik.
5. Izin REQUEST_INSTALL_PACKAGES memicu blokir Play Protect (terbukti di 1.1.0 dan uji 1.9.7-uji1, Des 2026). Jangan ditambahkan; update tetap lewat Unduhan/notifikasi.
6. Lisensi MIT (LICENSE); kebijakan privasi di PRIVACY.md — perbarui bila PY-Droid mulai memakai koneksi/data baru. Lisensi pihak ketiga di app/src/main/assets/licenses/third_party.txt — tambahkan setiap dependensi baru.
