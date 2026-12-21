<p align="center"><img src="icon.png" width="112" alt="PY-Droid"></p>

<h1 align="center">PY-Droid</h1>

<p align="center">
  <b>Monitor perangkat + kotak alat lengkap untuk Android.</b><br>
  Gratis · Tanpa iklan · Tanpa pelacak · Dua bahasa (Indonesia/English)
</p>

<p align="center">
  <a href="https://github.com/periyad1/PY-Droid/releases/latest"><b>⬇ Unduh APK terbaru</b></a> ·
  <a href="PRIVACY.md">Kebijakan privasi</a> ·
  <a href="LICENSE">Lisensi MIT</a>
</p>

---

Satu aplikasi ringan (±3 MB) yang menggantikan beberapa aplikasi sekaligus: info perangkat, pemantau baterai, pembersih, file manager, Wi-Fi analyzer, pemindai jaringan, speed test, dan pemindai QR. Semua data tetap di HP Anda. Bagian dari keluarga aplikasi PY (PY-Sys, PY-Surf).

## Fitur

**Pantau**
- **Beranda** — skor kesehatan HP, kartu ringkas, dan saran tindakan.
- **Monitor** — CPU per inti, RAM, penyimpanan, status termal, grafik live.
- **Baterai** — level, daya pengisian (W), kesehatan (%), jumlah siklus, suhu, riwayat 24 jam/7 hari, peringatan batas isi dan suhu.
- **RAM & aplikasi aktif** — rincian pemakaian RAM dan aplikasi yang berjalan di latar, dengan saran tindakan.
- **Info perangkat & sensor** — chipset, layar, kamera, dan nilai sensor live.
- **Widget layar utama** dan **overlay melayang**.

**Alat**
- **File Manager** — salin, pindah, ganti nama, hapus, folder cloud (Drive, OneDrive, dll.), **ekstrak arsip** (ZIP bersandi, 7z, RAR, TAR, GZ, BZ2, XZ) dan **kompres ke ZIP**.
- **PY-Hide** — brankas file terenkripsi (AES-256): file dan namanya tak bisa dibuka aplikasi lain tanpa kata sandi atau sidik jari, dengan kode pemulihan bila lupa. Tanpa server.
- **Pembersih** — file besar, duplikat, unduhan lama, APK sisa. Selalu dengan konfirmasi.
- **Manajer aplikasi** dan **audit izin** — siapa memakai izin berisiko.
- **Jaringan** — speed test, ping & DNS, Wi-Fi analyzer, pemindai perangkat di jaringan lokal.
- **Penampil foto & video** — juga bisa dipakai aplikasi lain lewat "Buka dengan PY-Droid" atau "Bagikan" (mis. dari PY-Save, Galeri, WhatsApp), dengan zoom, pemutar video, Bagikan, Buka dengan, dan Simpan salinan.
- **Pemindai QR** — pindai QR/barcode dari kamera atau gambar, cek keamanan tautan sebelum dibuka, sambung Wi-Fi dari QR, simpan kontak, dan **buat QR** (teks, tautan, Wi-Fi). Semua offline.

## Pasang

1. Unduh `PY-Droid-x.y.z.apk` dari [Releases](https://github.com/periyad1/PY-Droid/releases/latest).
2. Buka file APK-nya, lalu izinkan pemasangan dari aplikasi Files/Unduhan bila diminta.
3. Pembaruan berikutnya cukup dari menu **About → Perbarui**. Data dan pengaturan tetap tersimpan.

Butuh Android 10 atau lebih baru. Paling teruji di Samsung Galaxy (One UI); merek lain didukung dengan penyesuaian.

**Muncul "Setelan terbatas" saat mengaktifkan akses?** Buka *Info aplikasi PY-Droid → ⋮ → Izinkan setelan terbatas*, lalu coba lagi. Ini perlindungan Android untuk aplikasi di luar Play Store.

## Privasi & keamanan

- Tidak ada akun, iklan, analitik, atau server. Detailnya di [kebijakan privasi](PRIVACY.md).
- APK dirakit otomatis oleh GitHub Actions dari kode di repo ini, ditandatangani dengan kunci rilis yang tersimpan terenkripsi.
- Pembaruan di dalam aplikasi hanya menerima APK resmi dari rilis repo ini dan memeriksa tanda tangannya sebelum dipasang.

## Dukung pengembangan

PY-Droid gratis. Bila bermanfaat, dukungan sukarela lewat QRIS (DANA, GoPay, OVO, ShopeePay, m-banking) sangat membantu:

<p align="center"><img src="docs/donate-qr.png" width="220" alt="QRIS PY-Droid"></p>

Melaporkan bug atau mengusulkan fitur lewat [Issues](https://github.com/periyad1/PY-Droid/issues) juga merupakan dukungan.

## Penafian

PY-Droid diberikan **apa adanya, tanpa jaminan apa pun**. Fitur hapus, pindah, bersihkan, dan ekstrak mengubah file Anda; periksa sebelum mengonfirmasi dan cadangkan data penting. Pengembang tidak bertanggung jawab atas kehilangan data atau kerugian lain akibat pemakaian aplikasi ini. Lihat [LICENSE](LICENSE).

## Untuk pengembang

- Kotlin + Jetpack Compose, minSdk 29, targetSdk 35.
- Rilis: **Actions → Build APK → Run workflow**, isi versi (mis. `1.9.7`). APK terbit di Releases.
- Penandatanganan: kunci rilis tersimpan terenkripsi di `keystore/signing.enc` dan dibuka dengan secret `PY_SIGN_PASS`. Sejak 1.9.5 APK memakai rotasi kunci (APK Signature Scheme v3), sehingga update tetap terpasang di atas versi lama.
- Komponen pihak ketiga dan lisensinya: `app/src/main/assets/licenses/`.

Kode dirilis dengan [Lisensi MIT](LICENSE) © 2026 Periyadi.
