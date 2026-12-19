<div align="center">

<img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher_foreground.png" width="220" alt="Logo Devxtools" />

# DEVXTOOLS

### Muse · Termux · GitHub — satu meja kerja, satu aplikasi.

Meja kerja dev open-source VyokerDEV untuk Android. Chat dengan Muse, kendalikan
proyek di Termux, dan pantau GitHub tanpa pindah-pindah aplikasi lagi.

![Kotlin](https://img.shields.io/badge/Kotlin-native-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)
![Android](https://img.shields.io/badge/Android-minSdk%2024-3FB950?style=for-the-badge&logo=android&logoColor=white)
![Versi](https://img.shields.io/badge/versi-0.1.3-22D3EE?style=for-the-badge)
![Lisensi](https://img.shields.io/badge/lisensi-MIT-D4A94E?style=for-the-badge)
[![Unduh](https://img.shields.io/github/v/release/Vyoker/devxtools?style=for-the-badge&label=unduh%20APK&color=3FB950)](https://github.com/Vyoker/devxtools/releases/latest)

</div>

---

## Kenapa Devxtools?

Alur kerja dev dari HP biasanya berarti lompat-lompat: tanya Muse, pindah ke
Termux untuk push, pindah ke browser untuk cek GitHub Actions, balik lagi.
Devxtools menggabungkan ketiganya dalam satu aplikasi Kotlin native yang
ringan, dengan tiga tab yang selalu hidup dan sesi login yang tersimpan.

## Unduh & Coba

APK siap instal ada di halaman **[Releases](https://github.com/Vyoker/devxtools/releases/latest)** —
unduh `Devxtools-v0.1.3.apk`, instal di Android 7.0+ (minSdk 24), lalu ikuti
[Setup Termux](#setup-termux) di bawah. Ini build awal di luar Play Store,
jadi Android mungkin menampilkan peringatan instal dari sumber tidak dikenal.

Kalau Devxtools membantu alur kerja dev dari HP-mu, kasih **Star** di repo
ini ya — itu bahan bakar semangat buat lanjut mengembangkan.

## Fitur

| Tab | Isi |
| :--- | :--- |
| **Muse** | WebView ke [muse.ai](https://muse.ai), sesi tersimpan, upload file/gambar, download ke folder Downloads, anti-redirect ke aplikasi resmi, menu Diagnosa |
| **Termux** | Panel kendali native: daftar proyek, tombol git **Status / Pull / Push**, perintah bebas bash/fish/zsh dengan riwayat, output bersih bisa disalin, panduan setup di dalam aplikasi |
| **GitHub** | WebView ke GitHub akunmu sendiri, download artefak APK langsung ke Downloads, anti-redirect ke Chrome/aplikasi GitHub |

### Panel Termux

Tab Termux bukan terminal kosong. Ia menjalankan perintah ke aplikasi Termux
asli lewat intent `RUN_COMMAND` resmi dan menampilkan hasilnya di Devxtools:

- **Status / Pull** satu ketuk untuk proyek terpilih
- **Push dua langkah yang aman** — daftar file yang berubah ditampilkan dulu,
  kamu isi pesan commit dan konfirmasi, baru `add + commit + push` berjalan.
  Tidak ada file nyasar ikut ter-commit tanpa terlihat
- **Shell terdeteksi otomatis** — Devxtools membaca shell login Termux-mu (`~/.termux/shell`, diatur `chsh`): bash, fish, atau zsh. Bisa diganti manual lewat chip SHELL TERMUX dan pilihan manual tidak ditimpa deteksi
- **Perintah bebas** sesuai shell terpilih, dengan riwayat 20 perintah terakhir
- **Output bersih** — dijalankan tanpa config shell (`bash --noprofile --norc` / `fish --no-config`) agar banner shell
  tidak ikut tercetak, kode ANSI disaring, git dipaksa tanpa warna
- **Daftar proyek** bisa ditambah/dihapus, tersimpan di aplikasi

## Cara Kerja

```mermaid
flowchart LR
    subgraph Devxtools["DEVXTOOLS"]
        A["Tab Muse<br/>WebView"]
        B["Tab Termux<br/>Panel Kendali"]
        C["Tab GitHub<br/>WebView"]
    end
    A --> D["muse.ai"]
    B -- "intent RUN_COMMAND<br/>+ PendingIntent hasil" --> E["Termux asli<br/>bash/fish/zsh · git · proyek"]
    C --> F["github.com"]
    E -- "push" --> F
```

Perintah interaktif (editor, prompt kata sandi, OpenCode) tetap lewat aplikasi
Termux asli melalui tombol **Buka Termux** — panel ini untuk perintah rutin
yang hasilnya cukup dibaca.

## Setup Termux

Sekali saja, agar Devxtools boleh menjalankan perintah di Termux:

<details>
<summary><b>Langkah setup</b></summary>

1. Di Termux, jalankan sesuai shell-mu. Bash (bawaan Termux):

   ```bash
   mkdir -p ~/.termux; grep -qx 'allow-external-apps=true' ~/.termux/termux.properties 2>/dev/null || echo 'allow-external-apps=true' >> ~/.termux/termux.properties; cat ~/.termux/termux.properties
   ```

   Fish:

   ```fish
   mkdir -p ~/.termux; grep -qx 'allow-external-apps=true' ~/.termux/termux.properties 2>/dev/null; or echo 'allow-external-apps=true' >> ~/.termux/termux.properties; cat ~/.termux/termux.properties
   ```

   Lalu di Devxtools pilih shell yang sama lewat chip **SHELL TERMUX**.

2. Tutup Termux sepenuhnya, lalu buka lagi.
3. Berikan izin **Run commands in Termux environment** ke Devxtools lewat
   tombol **Minta Izin** di aplikasi, atau Pengaturan > Aplikasi > Devxtools >
   Izin > Izin tambahan.
4. Tekan tombol **Status** di tab Termux untuk tes. Output bersih seperti
   `## main...origin/main` berarti koneksi berhasil.

> Izin `RUN_COMMAND` hanya berikan ke Devxtools, jangan ke aplikasi lain.

</details>

## Build

Push ke `main` memicu GitHub Actions membangun APK dan mengunggahnya sebagai
artefak `Devxtools-v0.1.3-apk`. Keystore debug disimpan di cache Actions agar
tanda tangan stabil dan update bisa menimpa instalasi lama tanpa menghapus
sesi login. Bila build gagal, log error otomatis ditulis ke Issue repo.

| Komponen | Versi |
| :--- | :--- |
| Bahasa | Kotlin native, tanpa AndroidX |
| AGP / Kotlin / Gradle | 8.5.2 / 1.9.24 / 8.7 |
| JDK | 17 |
| compileSdk / targetSdk / minSdk | 35 / 35 / 24 |

## Struktur Proyek

```text
devxtools/
├── app/src/main/
│   ├── AndroidManifest.xml          izin RUN_COMMAND + queries Termux
│   └── java/com/vyoker/devxtools/
│       ├── MainActivity.kt          UI 3 tab, WebView, panel Termux
│       └── TermuxResultService.kt   penerima hasil perintah Termux
└── .github/workflows/build-apk.yml  build APK + cache keystore + log Issue
```

## Ikut Mengembangkan

Devxtools terbuka untuk siapa saja yang coding dari HP. Cara ikut serta:

1. **Fork** repo ini, buat branch fitur/perbaikanmu.
2. Uji perubahanmu — push ke fork-mu memicu GitHub Actions membangun APK,
   atau build lokal dengan Gradle 8.7 + JDK 17 (`gradle assembleDebug`).
3. Kirim **Pull Request** dengan penjelasan singkat apa yang diubah dan kenapa.
4. Menemukan bug atau punya ide? Buka **Issue** — sertakan langkah reproduksi
   dan screenshot bila ada.

Panduan lengkapnya di [CONTRIBUTING.md](CONTRIBUTING.md). Ide yang paling
ditunggu ada di [Roadmap](#roadmap) di bawah.

## Roadmap

- [ ] GitHub native via API: status Actions, unduh & hapus artefak satu ketuk
- [ ] Notifikasi saat build selesai
- [ ] Shortcut unzip ZIP dari Downloads langsung push
- [ ] Template perintah per proyek

## Keamanan & Privasi

- Open-source berlisensi MIT, didistribusikan lewat GitHub Releases (bukan Play Store)
- Tidak menyimpan kata sandi, tidak menyuntik script ke halaman mana pun
- Token GitHub tidak disimpan; tab GitHub murni sesi cookie WebView
- Perintah Termux hanya berjalan atas ketukan pengguna, dengan izin
  `RUN_COMMAND` dan `allow-external-apps` sebagai gerbang ganda

---

<div align="center">

**Devxtools** · VyokerDEV · lisensi [MIT](LICENSE) · dibangun dari HP, untuk kerja dari HP

</div>
