<img src="icon.png" width="96" alt="PY-Droid">

# PY-Droid

Aplikasi monitoring perangkat + tools untuk Android, dioptimalkan untuk **Samsung Galaxy S24 Ultra** (berjalan di Android 10+). Bagian dari keluarga aplikasi PY (PY-Sys, PY-Surf).

## Fitur

**Monitoring**
- **Dasbor** — beban CPU (estimasi per inti dari frekuensi), RAM, penyimpanan, baterai, status termal & jarak ke throttling, grafik 90 detik.
- **Baterai** — level, status, arus (mA) & daya (W), tegangan, kesehatan, muatan tersisa, jumlah siklus (Android 14+).
- **Jaringan** — kecepatan unduh/unggah live, detail Wi-Fi (SSID, sinyal dBm, pita 2,4/5/6 GHz, standar Wi-Fi 6E/7, link speed), IP, gateway, DNS, seluler.
- **Info perangkat & sensor** — chipset, One UI, layar (resolusi, refresh rate, HDR), kamera (MP), daftar sensor dengan nilai live.

**Tools**
- **Pembersih & analisis file** — kategori penyimpanan, file ≥100 MB, duplikat (dicek hash), unduhan > 90 hari, APK sisa, folder kosong. Hapus selalu dengan konfirmasi.
- **Manajer aplikasi** — ukuran app/data/cache, pemakaian data Wi-Fi/seluler & waktu layar 30 hari, ekspor APK (split → .apks), buka/info/copot.
- **Speed test** — ping, jitter, unduh, unggah ke Cloudflare.
- **Ping & DNS** — ICMP (fallback TCP 443), resolusi DNS.
- **Overlay melayang** — CPU/RAM/suhu/jaringan di atas aplikasi lain.

## Izin (diminta saat fitur dipakai)
| Fitur | Izin |
|---|---|
| Pembersih | Akses semua file |
| Manajer aplikasi (ukuran, data, waktu layar) | Akses data penggunaan |
| Nama Wi-Fi (SSID) | Lokasi |
| Overlay | Tampilkan di atas aplikasi lain + notifikasi |

Tidak ada data yang dikirim ke luar HP, kecuali saat Anda menjalankan Speed test / Ping.

## Batasan Android (tanpa root)
- `/proc/stat` ditutup sejak Android 8 → beban CPU adalah **estimasi dari frekuensi inti**.
- Sensor suhu CPU/GPU dikunci One UI → yang tersedia: suhu baterai + status termal sistem.
- Cache aplikasi lain tidak bisa dihapus aplikasi pihak ketiga sejak Android 11 → tombol menuju pembersih bawaan.

## Build & rilis
APK dirakit oleh GitHub Actions:
- Setiap push ke `main` → APK dev di tab **Actions → artifact**.
- Rilis: **Actions → Build APK → Run workflow**, isi versi (mis. `1.0.1`) → APK di **Releases** (`PY-Droid-1.0.1.apk`). Push tag `vX.Y.Z` juga bisa.

Penandatanganan: memakai `keystore/pydroid-dev.jks` (kunci proyek tetap, agar update bisa dipasang di atas versi lama). Untuk kunci pribadi, isi Secrets `KEYSTORE_B64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` — lalu copot versi lama sekali karena tanda tangan berubah.

Build lokal: buka folder di Android Studio (Gradle 8.11+, JDK 17), atau `gradle :app:assembleRelease`.
