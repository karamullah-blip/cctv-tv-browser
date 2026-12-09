# CCTV SUMSEL (Android, multi-view: Banyuasin & Palembang)

Aplikasi Android untuk menonton CCTV publik Kabupaten Banyuasin (cctv.banyuasinkab.go.id) dan Kota Palembang (stream.palembang.go.id) beberapa kamera sekaligus.

## Fitur
- **Lolos cek Cloudflare di awal**: saat pertama dibuka muncul layar Verifikasi. Selesaikan cek Cloudflare sekali (biasanya otomatis, kadang ketuk kotak centang). Cookie-nya dipakai bersama oleh semua kamera, jadi grid langsung jalan. Bila cookie kedaluwarsa, layar Verifikasi muncul lagi otomatis.
- **Pilihan wilayah**: 📍 Semua wilayah / Kab. Banyuasin / Kota Palembang / Jalan Tol (cluster tol mengikuti konstanta TOL di web).
- **Kamera Palembang mengikuti versi web**: daftar, nama lokasi, urutan, kamera tersembunyi, dan stream tambahan dibaca dari `index.html` di repo cctvpalembang/cctv. Hanya kamera yang online yang ditampilkan, sama seperti web.
- **Login** saat aplikasi dibuka (kata sandi disimpan sebagai hash SHA-256), dengan pilihan "Ingat saya" selama 3 hari. Tombol **⎋ Keluar akun** untuk keluar.
- **Mode tur**: grup kamera berganti otomatis tiap 10/20/30/60 detik, 2 menit, atau 5 menit.
- **Multi-view**: 1, 2, 4, 6, 8, 9, atau 10 kamera per layar. Susunan grid menyesuaikan HP tegak/mendatar, tablet, dan TV.
- **Grup kamera**: tombol ◀ ▶ atau geser kiri/kanan untuk grup berikutnya. Remote TV: CH+/CH−.
- **Ketuk kamera** untuk memperbesar, ketuk lagi / Back untuk kembali ke grid. **Tekan lama** untuk memuat ulang kamera itu.
- **Pilih kamera**: pilih kamera mana saja yang ikut ditampilkan.
- **Layar penuh**: sembunyikan menu, ketuk ☰ untuk memunculkannya lagi.
- **Pita info seperti versi web**: tanggal & jam WIB, berita jalan Sumsel berjalan, cuaca kota-kota Sumsel, kualitas udara (AQI), jadwal sholat berikutnya, curah hujan Palembang, titik api, hitung mundur hari besar, dan kondisi ruas jalan nasional. Tombol **ℹ Info** untuk menyembunyikan/menampilkan.
- **Azan otomatis**: saat masuk waktu sholat (Palembang), kotak kamera pertama memutar video azan. Tombol **🕌 Azan** untuk menyalakan/mematikan, **▶ Uji azan** untuk mencoba.
- **▣ Tepi layar**: jarak aman 0–8% di keempat sisi supaya tulisan tidak terpotong di TV (overscan). Di TV otomatis 4%.
- **📷 Foto ke WA / 🎥 Video 6 dtk ke WA**: tangkap tampilan multi-view (lewat izin rekam layar Android) lalu langsung dibagikan ke WhatsApp.
- **◼ Sembunyikan kamera hitam**: kamera yang gambarnya hitam/kosong sekitar 15 detik disembunyikan 10 menit, lalu dicoba lagi.
- Bisa dipakai bersama mode layar terpisah (split screen) Android.

## Build
Setiap push ke branch `banyuasin-multiview`, GitHub Actions membangun APK dan menaruhnya di **Releases** (tag `banyuasin-N`).
Manual: `./gradlew assembleRelease` (JDK 17 + Android SDK 34).
