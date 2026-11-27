# CCTV TV Browser

Browser ringan untuk Android TV / STB, tanpa iklan dan tanpa pelacak, khusus untuk menonton CCTV online.

## Fitur
- **Kursor remote**: tombol panah menggerakkan pointer, OK = klik, pointer di tepi layar = scroll. Cocok untuk situs CCTV yang dibuat untuk mouse.
- **Pemutar video bawaan (ExoPlayer/Media3)** untuk HLS (`.m3u8`), RTSP (`rtsp://`), DASH (`.mpd`), MP4/TS/FLV. Otomatis menyambung ulang bila stream putus. RTSP bisa lewat TCP (default) atau UDP.
- **MJPEG & halaman viewer web** dibuka lewat WebView (fullscreen HTML5 didukung).
- **Bookmark CCTV** di layar utama, bisa diatur mode bukanya (otomatis / web / video).
- **Pemblokir iklan** bawaan; popup dan lompatan ke Play Store/aplikasi lain diblokir.
- Login HTTP (DVR/NVR), sertifikat self-signed (dengan konfirmasi), mode desktop, zoom.
- Muncul di launcher Android TV (Leanback). Minimal Android 5.0 (API 21).

## Tombol remote
| Tombol | Fungsi |
|---|---|
| Panah | Gerak kursor (browser) / pilih item |
| OK | Klik / buka |
| Tahan OK atau MENU | Menu (buka alamat, simpan bookmark, putar di pemutar, kursor on/off, zoom, mode desktop) |
| Back | Kembali / keluar fullscreen |
| CH+/CH− | Scroll satu halaman |
| Merah / Hijau / Kuning | Menu / Muat ulang / Buka alamat |

Di pemutar video: OK menampilkan kontrol, tahan OK / MENU untuk sambung ulang, ganti tampilan layar, atau TCP/UDP RTSP.

Tip: situs CCTV yang memakai hls.js sering berat di STB lama. Buka situsnya, lalu Menu → "Putar stream terdeteksi di pemutar" agar diputar oleh pemutar native yang lebih ringan.

## Build
- Otomatis: setiap push ke `main`, GitHub Actions membangun APK dan menaruhnya di **Releases**.
- Manual: `./gradlew assembleRelease` (JDK 17 + Android SDK 34). Hasil: `app/build/outputs/apk/release/app-release.apk`.

APK release ditandatangani dengan `app/release.keystore` bawaan (password `cctvtv123`) supaya pembaruan bisa dipasang di atas versi lama. Ganti dengan keystore sendiri bila perlu.
