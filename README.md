# CCTV Banyuasin (Android, multi-view)

Aplikasi Android untuk menonton CCTV publik Kabupaten Banyuasin (cctv.banyuasinkab.go.id) beberapa kamera sekaligus.

## Fitur
- **Lolos cek Cloudflare di awal**: saat pertama dibuka muncul layar Verifikasi. Selesaikan cek Cloudflare sekali (biasanya otomatis, kadang ketuk kotak centang). Cookie-nya dipakai bersama oleh semua kamera, jadi grid langsung jalan. Bila cookie kedaluwarsa, layar Verifikasi muncul lagi otomatis.
- **Multi-view**: 1, 2, 4, 6, atau 9 kamera per layar. Susunan grid menyesuaikan HP tegak/mendatar, tablet, dan TV.
- **Grup kamera**: tombol ◀ ▶ atau geser kiri/kanan untuk grup berikutnya. Remote TV: CH+/CH−.
- **Ketuk kamera** untuk memperbesar, ketuk lagi / Back untuk kembali ke grid. **Tekan lama** untuk memuat ulang kamera itu.
- **Pilih kamera**: pilih kamera mana saja yang ikut ditampilkan.
- **Layar penuh**: sembunyikan menu, ketuk ☰ untuk memunculkannya lagi.
- Bisa dipakai bersama mode layar terpisah (split screen) Android.

## Build
Setiap push ke branch `banyuasin-multiview`, GitHub Actions membangun APK dan menaruhnya di **Releases** (tag `banyuasin-N`).
Manual: `./gradlew assembleRelease` (JDK 17 + Android SDK 34).
