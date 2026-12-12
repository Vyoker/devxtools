# Devxtools

Meja kerja dev VyokerDEV dalam satu aplikasi Android: Muse, Termux, dan GitHub.

## Isi v0.1.1

- **Tab Muse** — WebView ke muse.ai, sesi login tersimpan, upload/download, anti-redirect ke aplikasi resmi.
- **Tab Termux** — panel kendali native: daftar proyek, tombol git Status/Pull/Push (push dua langkah dengan daftar file dan pesan commit), perintah bebas fish dengan riwayat, output bisa disalin. Perintah dijalankan ke aplikasi Termux asli lewat intent `RUN_COMMAND` resmi.
- **Tab GitHub** — WebView ke github.com/Vyoker, download artefak langsung ke folder Downloads.

## Setup Termux (sekali saja)

1. Di Termux (fish) jalankan:

   ```fish
   mkdir -p ~/.termux; grep -qx 'allow-external-apps=true' ~/.termux/termux.properties 2>/dev/null; or echo 'allow-external-apps=true' >> ~/.termux/termux.properties; cat ~/.termux/termux.properties
   ```

2. Tutup Termux sepenuhnya lalu buka lagi.
3. Berikan izin "Run commands in Termux environment" ke Devxtools lewat tombol Minta Izin di aplikasi, atau Pengaturan > Aplikasi > Devxtools > Izin > Izin tambahan.
4. Tekan tombol Status di tab Termux untuk tes.

Izin `RUN_COMMAND` hanya berikan ke Devxtools, jangan ke aplikasi lain.

## Batasan

- Perintah interaktif (editor, prompt kata sandi, OpenCode) tetap lewat aplikasi Termux asli.
- Output tampil setelah perintah selesai, bukan mengalir seperti terminal.
- Aplikasi pribadi, bukan untuk Play Store.

## Build

Push ke `main` memicu GitHub Actions membangun APK debug dan mengunggahnya sebagai artefak `Devxtools-v0.1.1-apk`. Keystore debug disimpan di cache Actions agar tanda tangan stabil dan update bisa menimpa instalasi lama tanpa menghapus sesi login.

Stack: Kotlin native, AGP 8.5.2, Kotlin 1.9.24, Gradle 8.7, JDK 17, compile/targetSdk 35, minSdk 24.

## Catatan v0.1.1

Perintah Termux dijalankan dengan `fish --no-config` agar banner dari config.fish tidak ikut tercetak, kode ANSI disaring dari output, dan perintah git dipaksa tanpa warna. Output panel bersih berisi hasil perintah saja.
