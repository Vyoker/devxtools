# Ikut Mengembangkan Devxtools

Terima kasih sudah mau ikut serta. Devxtools adalah meja kerja dev Android
(Muse · Termux · GitHub) yang dibangun dari HP, untuk kerja dari HP —
kontribusi sekecil apa pun berarti.

## Cara berkontribusi

1. **Fork** repo ini, lalu buat branch dari `main` untuk fitur/perbaikanmu.
2. Buat perubahanmu. Kode utama ada di
   `app/src/main/java/com/vyoker/devxtools/` (Kotlin native, tanpa AndroidX).
3. **Uji** sebelum kirim:
   - Push ke fork-mu — GitHub Actions otomatis membangun APK
     (workflow *Build Devxtools APK*), atau
   - Build lokal: Gradle 8.7 + JDK 17, jalankan `gradle assembleDebug`.
   - Instal APK-nya dan coba langsung di HP, terutama tab yang kamu ubah.
4. Kirim **Pull Request** ke `main` dengan penjelasan singkat:
   apa yang diubah, kenapa, dan bagaimana kamu mengujinya.

## Lapor bug & usul fitur

Buka **Issue** dan sertakan:

- Versi Devxtools dan versi Android/HP yang dipakai
- Langkah reproduksi bug-nya
- Screenshot atau output error bila ada

## Pedoman singkat

- Jaga aplikasi tetap ringan: Kotlin native, hindari menambah dependensi
  besar tanpa alasan kuat.
- Keamanan dulu: Devxtools memegang izin `RUN_COMMAND` Termux. Jangan
  menambahkan kode yang menjalankan perintah tanpa ketukan pengguna,
  menyimpan kata sandi/token, atau menyuntik script ke WebView.
- Teks antarmuka memakai Bahasa Indonesia.
- Satu PR untuk satu perubahan, supaya mudah ditinjau.

## Ide yang ditunggu

Lihat bagian **Roadmap** di [README](README.md): GitHub native via API,
notifikasi build selesai, shortcut unzip ZIP dari Downloads, dan template
perintah per proyek. Punya ide lain? Usulkan lewat Issue dulu sebelum
membangun yang besar, biar tidak bentrok arah.

Dengan berkontribusi, kamu setuju kontribusimu dirilis di bawah
[lisensi MIT](LICENSE) yang sama dengan proyek ini.
