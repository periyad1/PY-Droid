# Kebijakan Privasi PY-Droid

*Berlaku sejak 16 Desember 2026 · [English version below](#privacy-policy-english)*

PY-Droid adalah aplikasi monitoring perangkat dan alat bantu untuk Android, dibuat oleh Periyadi. Kebijakan ini menjelaskan data apa yang disentuh PY-Droid dan ke mana data itu pergi.

## Ringkasnya

- **Tidak ada akun, iklan, analitik, atau pelacak.**
- **Pengembang tidak menerima data apa pun dari HP Anda.** PY-Droid tidak punya server sendiri.
- Semua yang dibaca dan disimpan PY-Droid tetap berada di HP Anda, dan terhapus saat aplikasi dicopot.

## Data yang dibaca di perangkat

PY-Droid membaca informasi berikut **hanya untuk ditampilkan kepada Anda**:

| Data | Untuk fitur | Izin |
|---|---|---|
| CPU, RAM, penyimpanan, baterai, suhu, sensor | Monitor, Beranda, widget, overlay | — |
| Daftar file dan folder | File Manager, Pembersih, Ekstrak arsip | Akses semua file |
| Daftar aplikasi terpasang dan izinnya | Manajer aplikasi, Audit izin | Melihat semua aplikasi |
| Aplikasi aktif dan waktu pemakaian | RAM & aplikasi aktif, Manajer aplikasi | Akses data penggunaan |
| Nama Wi-Fi dan jaringan sekitar | Jaringan, Wi-Fi Analyzer | Lokasi / perangkat Wi-Fi sekitar |
| Perangkat di jaringan lokal | Pemindai jaringan | Wi-Fi, multicast |
| Suhu, status panas, pengisian, beban CPU, kecerahan, sinyal, sensor cahaya, aplikasi yang lama di layar | Penjaga Suhu (analisis penyebab panas) | Akses data penggunaan; "Ubah setelan sistem" hanya untuk tombol turunkan kecerahan |
| Gambar kamera, gambar yang Anda pilih | Pemindai QR (membaca QR Code/barcode) | Kamera — hanya saat layar Pindai terbuka |

Gambar kamera untuk Pemindai QR diproses langsung di HP, tidak direkam, tidak disimpan, dan tidak dikirim ke mana pun. Tautan hasil pindaian tidak pernah dibuka otomatis.

Lokasi **tidak** dipakai untuk melacak posisi Anda. Android mewajibkan izin ini untuk membaca nama dan daftar jaringan Wi-Fi.

## Data yang disimpan di perangkat

- Pengaturan aplikasi (bahasa, tema, gambar latar, preferensi File Manager).
- Riwayat baterai 7 hari terakhir, bila pemantau baterai diaktifkan.
- Riwayat kejadian panas (50 terakhir: waktu, suhu puncak, penyebab), bila Penjaga Suhu diaktifkan.
- Riwayat Pemindai QR (maks. 100 isi pindaian terakhir beserta waktunya), bila "Simpan riwayat pindaian" aktif. Bisa dimatikan dan dihapus kapan saja di tab Riwayat.
- Catatan error (crash) untuk ditampilkan kepada Anda saat aplikasi dibuka kembali. Catatan ini tidak dikirim ke mana pun.
- Izin folder cloud yang Anda berikan lewat pemilih file Android.
- File PY-Hide: terenkripsi AES-256 di folder `PY-Hide` di penyimpanan HP. Kata sandi dan kode pemulihan tidak pernah disimpan dalam bentuk asli dan tidak dikirim ke mana pun; bila sidik jari diaktifkan, kuncinya disimpan di chip keamanan HP.

Cadangan otomatis Android dimatikan, sehingga data ini tidak ikut tersalin ke cloud.

## Koneksi internet

PY-Droid hanya terhubung ke internet saat fitur berikut dipakai:

| Fitur | Tujuan | Yang dikirim |
|---|---|---|
| Speed test | speed.cloudflare.com | Data uji kecepatan |
| Ping & DNS | Host yang Anda ketik | Paket ping / permintaan DNS |
| Cek & unduh pembaruan | api.github.com, github.com | Permintaan info rilis dan file APK |
| Pemindai jaringan | Perangkat di jaringan lokal Anda | Ping dan pemeriksaan port lokal |

Layanan pihak ketiga tersebut (Cloudflare, GitHub) dapat mencatat alamat IP Anda sesuai kebijakan privasi masing-masing.

## Folder cloud

Bila Anda menghubungkan folder Google Drive, OneDrive, atau layanan lain lewat pemilih file Android, PY-Droid hanya mengakses folder yang Anda pilih, melalui aplikasi cloud yang terpasang. PY-Droid tidak menyimpan kata sandi atau token akun cloud.

## Anak-anak

PY-Droid tidak ditujukan khusus untuk anak-anak dan tidak mengumpulkan data pribadi siapa pun.

## Perubahan dan kontak

Perubahan kebijakan ini dicatat di repositori GitHub. Pertanyaan dapat diajukan lewat [GitHub Issues](https://github.com/periyad1/PY-Droid/issues).

---

# Privacy Policy (English)

*Effective 16 December 2026*

PY-Droid is a device monitoring and tools app for Android, made by Periyadi.

## In short

- **No accounts, ads, analytics or trackers.**
- **The developer receives no data from your phone.** PY-Droid has no server of its own.
- Everything PY-Droid reads and stores stays on your phone and is removed when you uninstall the app.

## Data read on the device

PY-Droid reads system metrics (CPU, RAM, storage, battery, temperature, sensors), files and folders, the list of installed apps and their permissions, app usage, Wi-Fi network names, nearby networks and devices on your local network — **only to show them to you**. The QR scanner uses the camera only while its Scan screen is open; frames are processed on the phone, never recorded, stored or sent, and scanned links are never opened automatically. Location permission is required by Android to read Wi-Fi network names; it is not used to track your position.

## Data stored on the device

Encrypted PY-Hide files (AES-256) in the `PY-Hide` folder — passwords and recovery codes are never stored in plain form or sent anywhere; settings, the last 7 days of battery history (when the battery monitor is on), QR scan history (last 100 scans, can be turned off and cleared), a local crash log shown only to you, and cloud folder permissions you grant through the Android file picker. Android auto-backup is disabled.

## Internet connections

Only when you use: Speed test (speed.cloudflare.com), Ping & DNS (the host you type), update check and download (api.github.com, github.com), and the network scanner (devices on your local network). Cloudflare and GitHub may log your IP address under their own privacy policies.

## Cloud folders

PY-Droid only accesses the cloud folders you pick through the Android file picker, via the installed cloud app. It never stores cloud passwords or account tokens.

## Changes and contact

Changes are recorded in the GitHub repository. Questions: [GitHub Issues](https://github.com/periyad1/PY-Droid/issues).
