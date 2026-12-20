# NEO56 - Render Pro

Aplikasi Android untuk produksi video musik kompilasi langsung dari HP:
gabungkan banyak lagu dengan background gambar/video, overlay, dan efek
visual yang mengikuti ketukan lagu — plus YouTube Tool untuk mengambil
audionya. Pengembangan dari BuKit Studio v2.0 (desktop).

Papan desain UI: [`docs/design-ui.html`](docs/design-ui.html)

## Fitur

### 🎬 Render Studio
- Pilih lagu dari file atau satu folder (Storage Access Framework)
- Background gambar/video (di-loop), overlay + opacity + Screen Mode
- Atur lagu per video & total output, nama batch
- Normalize Loudnorm 2-pass (-14 LUFS)
- Output MP4 **1280×720, 25 fps, H.264 + AAC** ke `Movies/NEO56`
- File tracklist otomatis (`<nama>_tracklist.txt` di `Download/NEO56`)
- Metadata output diacak (perangkat, tanggal, encoder) seperti versi desktop
- Render jalan sebagai foreground service: tetap berjalan saat aplikasi
  ditutup, ada notifikasi progres, bisa dibatalkan dari tab Antrian

### ✨ Efek Visual (lembar bawah)
- Deteksi BPM otomatis dari lagu (atau manual 60–180)
- Snow, Zoom Pulse mengikuti beat, Vignette, Ken Burns
- Color grade: Cinematic, Warm, Cool, B&W Dramatic, Golden Hour
- Particle FX: Snow, Rain, Bokeh + opacity

### ⬇️ YouTube Tool
- **Video**: download MP3 banyak link sekaligus (128/192/320 kbps),
  impor link dari TXT, histori anti-duplikat
- **Channel**: scraping daftar link video channel ke file TXT
- **Playlist**: video kompilasi ber-chapter dipotong otomatis jadi
  MP3 per lagu (fallback MP3 utuh bila tidak ada chapter)
- Folder output bisa dipilih sendiri; bawaan MP3 ke `Music/NEO56`,
  TXT ke `Download/NEO56`

### ☰ Antrian & Riwayat
- Semua proses (render/download) masuk antrian berurutan dengan
  progres, status, dan tombol batal
- Riwayat hasil selesai, ketuk **Buka** untuk memutar/melihat file

## Cara instal APK

1. Unduh `NEO56-Render-Pro-v1.0-debug.apk` dari halaman Releases
   (atau build sendiri, lihat di bawah).
2. Buka file APK di HP Android (8.0 / API 26 ke atas, prosesor
   arm64-v8a atau armeabi-v7a).
3. Izinkan "Instal aplikasi dari sumber ini" bila diminta.
4. Saat pertama dibuka, izinkan notifikasi agar progres render
   tampil. File lagu/background dipilih lewat pemilih file bawaan
   Android, jadi aplikasi tidak meminta izin penyimpanan luas.

> APK ini build **debug** (ditandatangani kunci debug), cukup untuk
> pemakaian pribadi/tes. Untuk rilis Play Store perlu signing key rilis.

## Cara build dari source

Prasyarat: JDK 17, Android SDK (platform 34, build-tools 34.0.0).

```bash
git clone https://github.com/neo56studio/NEO56-Render-Pro.git
cd NEO56-Render-Pro
./gradlew assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest   # unit test logika inti
```

Catatan: `gradle/wrapper/gradle-wrapper.jar` dan ikon PNG mipmap tidak ikut
ter-push lewat snapshot teks; build lewat GitHub Actions memakai Gradle 8.9
yang dipasang runner, dan ikon launcher memakai adaptive icon XML
(minSdk 26). Untuk build lokal tanpa wrapper jar, pakai Gradle 8.9 atau
buka proyek di Android Studio.

Teknologi: Kotlin + Jetpack Compose (Material 3), FFmpegKit
(fork `com.antonkarpenko:ffmpeg-kit-full-gpl`) untuk mesin render, dan
[youtubedl-android](https://github.com/yausername/youtubedl-android)
(yt-dlp + Python terbundel) untuk YouTube Tool.

## Struktur proyek

```
app/src/main/java/com/neo56/renderpro/
├── MainActivity.kt          # shell 4 tab (Render/YouTube/Antrian/Riwayat)
├── core/                    # logika murni + model + riwayat
│   ├── CoreLogic.kt         # tracklist, pembagian lagu, validasi URL, BPM
│   ├── Effects.kt           # pembangun filter FFmpeg (porting desktop)
│   └── Models.kt
├── engine/
│   ├── RenderEngine.kt      # pipeline render FFmpegKit
│   ├── YoutubeEngine.kt     # yt-dlp: MP3, scraping, chapter auto-cut
│   ├── RenderService.kt     # foreground service + notifikasi
│   └── JobQueue.kt          # antrian proses
└── ui/                      # layar Compose sesuai desain
```

## Keterbatasan v1.0 (jujur)

- Belum diuji di perangkat fisik/emulator oleh pengembang; `assembleDebug`
  sukses dan 10 unit test logika inti lolos, tes pertama di HP pengguna.
  Laporkan bug lewat Issues.
- Render 720p saja (belum ada pilihan resolusi/rasio, crop background,
  mode Mix background, dan pin audio seperti desktop).
- Efek lanjutan desktop (camera shake, glitch, glow, grain, heat haze,
  chromatic, particle dust/smoke/light leak) belum dibawa.
- Standardisasi audio berurutan (bukan paralel) demi hemat RAM HP;
  render batch besar tetap memakan waktu dan baterai — colok charger
  untuk batch panjang.
- yt-dlp terbundel bisa menua; bila download YouTube mulai gagal,
  aplikasi perlu diperbarui ke versi youtubedl-android terbaru.
- Hanya untuk konten yang kamu punya haknya. Mengunduh dari YouTube
  tunduk pada Ketentuan Layanan YouTube.

## Lisensi

Kode aplikasi ini untuk pemakaian pribadi Ragil. Komponen pihak ketiga
mengikuti lisensinya masing-masing: FFmpegKit full-GPL (FFmpeg berlisensi
GPL/LGPL), yt-dlp (Unlicense), AndroidX/Compose (Apache-2.0).
