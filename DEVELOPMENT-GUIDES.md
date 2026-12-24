# DEVELOPMENT-GUIDES.md — Arythma

Panduan pengembangan langkah demi langkah. Dikerjakan **berurutan per tahap**; setiap tahap punya tujuan, task (checkbox), dan kriteria selesai.

Konvensi label:
- **[HUMAN]** — harus dikerjakan manusia (device fisik, akun, download berlisensi, keputusan riset). Agent hanya menulis instruksi lalu menunggu.
- **[AGENT]** — bisa dikerjakan coding agent.
- **[DEVICE ✓]** — kriteria yang baru boleh dicentang setelah user mengonfirmasi hasilnya di jam/HP asli.

Aturan kerja agent: lihat `AGENTS.md` §9.

---

## Peta tahap

| Tahap | Nama | Hasil utama | Track |
|---|---|---|---|
| 0 | Persiapan lingkungan | 0A setup Mac (agent), 0B HP + jam + SDK (human) | AGENT + HUMAN |
| 1 | Skeleton repo | Multi-module Gradle (`mobile`, `wear`, `shared`) bisa build | Android |
| 2 | PoC sensor di jam | Data PPG/ACC/IBI tampil di Logcat | Android |
| 3 | Perekaman di jam | Foreground service + buffer + layar ECG | Android |
| 4 | Transport jam → HP | Batch sinyal & ECG sampai di HP | Android |
| 5 | Penyimpanan & export di HP | Room DB + export CSV + UI debug | Android |
| 6 | Setup ML & data | Env Python, dataset, loader, golden pipeline | ML |
| 7 | Baseline tanpa training | Rule-based IBI/RR + motion gate | ML + Android |
| 8 | Model PPG (DeepBeat) | `deepbeat.tflite` + evaluasi | ML |
| 9 | Model ECG (CinC 2017) | `ecg_cnn.tflite` + evaluasi | ML |
| 10 | Inference di HP | Preprocessing Kotlin + paritas + pipeline two-stage | Android |
| 11 | Fitur aplikasi | Dashboard, riwayat, viewer ECG, PDF, notifikasi | Android |
| 12 | Eksperimen accelerometer | Varian A/B/C + hasil perbandingan | ML + Android |
| 13 | Studi baterai | Tabel daya tahan per skema | HUMAN + Android |
| 14 | Validasi & evaluasi | Data Watch4 sendiri + metrik akhir | HUMAN + ML |
| 15 | Finalisasi | Release build, dokumentasi, bahan laporan | Semua |

Track Android (1–5) dan track ML (6–9) **bisa paralel**. Tahap 10 menyatukan keduanya.

---

## Tahap 0 — Persiapan lingkungan [AGENT + HUMAN]

**Tujuan:** Mac bisa build Android & Python, Watch4 bisa menerima install via ADB, SDK Samsung jalan.

Platform laptop: **macOS (zsh, Homebrew)**. Semua instalasi di 0A sengaja dipilih yang **tidak butuh `sudo`**.

### 0A — Setup Mac [AGENT]

Aturan untuk agent di tahap ini:
- Jangan menjalankan perintah yang butuh `sudo` atau password. Kalau sebuah perintah meminta password, hentikan dan minta user menjalankannya sendiri.
- Setiap langkah **idempotent**: cek dulu apakah sudah terpasang (`command -v`, `brew list`, `grep` di `~/.zshrc`) sebelum memasang/menambah.
- Jangan menimpa `~/.zshrc`; hanya **menambahkan** blok bertanda `# >>> arythma >>>` … `# <<< arythma <<<` bila belum ada.

- [x] 0A.1 Cek Homebrew: `command -v brew`. Jika tidak ada → **berhenti**, minta user menginstall Homebrew dari brew.sh (butuh password), lalu lanjut.
- [x] 0A.2 JDK 17 (formula, tanpa sudo):
  ```bash
  brew install openjdk@17
  ```
- [x] 0A.3 Android SDK command-line tools:
  ```bash
  brew install --cask android-commandlinetools
  ```
- [x] 0A.4 Tambahkan blok environment ke `~/.zshrc` (sekali saja), lalu `source ~/.zshrc`:
  ```bash
  # >>> arythma >>>
  export JAVA_HOME="$(brew --prefix openjdk@17)/libexec/openjdk.jdk/Contents/Home"
  export ANDROID_HOME="$HOME/Library/Android/sdk"
  export PATH="$JAVA_HOME/bin:$ANDROID_HOME/platform-tools:$ANDROID_HOME/cmdline-tools/latest/bin:$PATH"
  # <<< arythma <<<
  ```
- [x] 0A.5 **[HUMAN-CONFIRM]** Tampilkan ke user bahwa langkah berikut menerima lisensi Android SDK atas nama user, dan tunggu persetujuan. Setelah disetujui:
  ```bash
  mkdir -p "$ANDROID_HOME"
  yes | sdkmanager --sdk_root="$ANDROID_HOME" --licenses
  ```
- [x] 0A.6 Install paket SDK ke `$ANDROID_HOME` (pakai versi platform/build-tools stabil terbaru yang ada di `sdkmanager --list`; contoh di bawah untuk API 35):
  ```bash
  sdkmanager --sdk_root="$ANDROID_HOME" \
    "cmdline-tools;latest" "platform-tools" "platforms;android-35" "build-tools;35.0.0"
  ```
  Catat versi yang dipasang di `docs/DECISIONS.md` (dipakai `compileSdk` di Tahap 1).
- [x] 0A.7 Python & Git:
  ```bash
  brew install python@3.11 git
  ```
- [x] 0A.8 VS Code + extension:
  ```bash
  brew install --cask visual-studio-code
  code --install-extension JetBrains.kotlin-server
  code --install-extension ms-python.python
  code --install-extension ms-toolsai.jupyter
  code --install-extension vscjava.vscode-gradle
  ```
- [x] 0A.9 (Opsional, untuk alur hybrid) Android Studio: `brew install --cask android-studio`. Saat pertama dibuka, arahkan SDK location ke `~/Library/Android/sdk` (jangan download SDK kedua).
- [x] 0A.10 Struktur folder awal di root project (jika belum ada): `docs/vendor/`, `docs/PROGRESS.md`, `docs/DECISIONS.md`; `git init` jika belum.
- [x] 0A.11 Verifikasi dan laporkan hasilnya ke user:
  ```bash
  java -version            # harus 17
  echo $JAVA_HOME $ANDROID_HOME
  sdkmanager --sdk_root="$ANDROID_HOME" --list_installed
  adb version
  python3.11 --version
  git --version
  code --list-extensions | grep -Ei "kotlin|python|gradle|jupyter"
  ```

**0A selesai jika:** semua perintah verifikasi di 0A.11 berhasil, dan entri ditambahkan di `docs/PROGRESS.md`.

### 0B — HP, jam, dan SDK Samsung [HUMAN]

Catatan: Galaxy Watch4 (Wear OS) **tidak kompatibel dengan iPhone**. Wajib pakai **HP Android** (sebaiknya Samsung Galaxy) untuk pairing jam dan untuk app mobile.

**HP Android**
- [ ] 0B.1 Settings → About phone → Software information → tap **Build number** ±7× → Developer options aktif.
- [ ] 0B.2 Developer options → **USB debugging** ON. Colok ke Mac (kabel data) → izinkan popup "Allow USB debugging" (centang Always allow).
- [ ] 0B.3 `adb devices` menampilkan HP dengan status `device`.
- [ ] 0B.4 Install / buka app **Galaxy Wearable**.

**Galaxy Watch4**
- [ ] 0B.5 Pastikan jam sudah di-reset & tidak terkunci akun pemilik lama; pair lewat Galaxy Wearable; login akun Samsung & Google.
- [ ] 0B.6 Update software jam: Galaxy Wearable → Watch settings → Watch software update (ulang sampai tidak ada update).
- [ ] 0B.7 Sambungkan jam ke **Wi-Fi yang sama** dengan Mac.
- [ ] 0B.8 Jam: Settings → About watch → Software information → tap **Software version** berkali-kali → Developer options aktif.
- [ ] 0B.9 Jam: Settings → Developer options → **ADB debugging** ON + **Wireless debugging** (atau "Debug over Wi-Fi") ON.
- [ ] 0B.10 Pairing ADB nirkabel:
  ```bash
  adb pair <IP>:<PORT_PAIRING>     # dari "Pair new device" di jam, masukkan kode
  adb connect <IP>:<PORT_UTAMA>    # port di layar Wireless debugging (beda dengan port pairing)
  adb devices                      # jam + HP harus muncul
  ```
  Tips: kalau gagal, matikan Bluetooth jam sebentar agar jam memakai Wi-Fi. Setelah jam restart cukup `adb connect` lagi.

**Samsung Health Sensor SDK**
- [ ] 0B.11 Download **Samsung Health Sensor SDK** (versi terbaru, mis. v1.4.1) dari developer.samsung.com → Health → Sensor SDK → "App creation process" (login akun Samsung + setujui lisensi). Biarkan zip di `~/Downloads/`.
- [x] 0B.12 **[AGENT]** Setelah user konfirmasi zip ada: extract ke `docs/vendor/samsung-health-sensor-sdk/` (docs, API reference, sample app), cari lokasi `samsung-health-sensor-api.aar`, catat versi SDK & path `.aar` di `docs/DECISIONS.md`. **Jangan** memindahkan `.aar` ke `wear/libs/` dulu (itu Tahap 2).
- [ ] 0B.13 Jam: Settings → Apps → **Health Sensor Service** (atau "Health Platform") → tap judul ±10× → **Developer mode** → setujui Samsung Health Partner Service & SDK License → ON.
- [ ] 0B.14 Tes sample app SDK di jam:
  - **[AGENT]** jika sample punya Gradle wrapper dan `adb devices` menampilkan jam: build & install sample ke jam (`./gradlew installDebug` di folder sample, pastikan target device = jam dengan `ANDROID_SERIAL=<serial-jam>`).
  - **[HUMAN]** di jam: beri izin sensor, mulai pengukuran, pastikan angka muncul. `SDK_POLICY_ERROR` = developer mode 0B.13 belum aktif.

**Akun (bisa disiapkan sekarang)**
- [ ] 0B.15 Akun **Synapse** (data DeepBeat, dipakai Tahap 6), akun **GitHub**, akun **Google** (Colab). CinC 2017 di PhysioNet open access, tidak perlu akun.

**Tahap 0 selesai jika:** 0A.11 lulus, `adb devices` menampilkan **HP dan jam**, SDK ada di `docs/vendor/samsung-health-sensor-sdk/`, dan sample app SDK menampilkan data sensor di jam.

---

## Tahap 1 — Skeleton repo [AGENT]

**Tujuan:** repo multi-module yang bisa di-build, dengan kontrak dasar sudah ada.

- [x] 1.1 Inisialisasi Git, `.gitignore` (Android, Gradle, Python, `ml/data/`, `ml/models/*.h5`, `*.keystore`, `local.properties`, `.venv/`).
- [x] 1.2 Buat Gradle multi-module dengan Kotlin DSL: `settings.gradle.kts` (`:mobile`, `:wear`, `:shared`), `gradle/libs.versions.toml`, Gradle wrapper.
- [x] 1.3 Tanyakan user package/applicationId final (default `com.arythma`). Set **applicationId yang sama** di `mobile` dan `wear`.
- [x] 1.4 Module `shared`: `AppIds.kt`, `SignalConfig.kt` (nilai di `AGENTS.md` §6.1), `DataLayerPaths.kt`, data class `SensorBatch`, `EcgRecording`, `Command`, `WatchStatus` dengan `kotlinx.serialization` ProtoBuf.
- [x] 1.5 Module `wear`: Compose for Wear OS, `minSdk 30`, satu layar "Hello Arythma".
- [x] 1.6 Module `mobile`: Compose + Material 3, `minSdk 26`, satu layar "Hello Arythma", Hilt terpasang.
- [x] 1.7 Spotless + ktlint; helper logging `ArLog`.
- [x] 1.8 Unit test `shared`: round-trip serialisasi tiap data class; tes nilai `SignalConfig`.
- [x] 1.9 Buat `docs/PROGRESS.md`, `docs/DECISIONS.md` (isi awal: pilihan stack & lisensi), `README.md` singkat (cara build, cara dapat `.aar`).
- [x] 1.10 `ml/config/signal_config.json` berisi nilai yang sama dengan `SignalConfig.kt`.

**Selesai jika:** `./gradlew assembleDebug test spotlessCheck` lulus. [DEVICE ✓] kedua app ter-install dan tampil di jam & HP.

---

## Tahap 2 — PoC sensor di jam [AGENT + HUMAN]

**Tujuan:** membuktikan data mentah keluar dari Watch4 lewat SDK.

- [x] 2.1 [HUMAN] Taruh `.aar` di `wear/libs/` dan salin sample SDK ke `docs/vendor/`.
- [x] 2.2 Tambahkan `.aar` sebagai dependency `wear`. Salin permission & elemen manifest yang dipakai **sample app SDK** (jangan menebak).
- [x] 2.3 Alur runtime permission (body sensors, dll. sesuai sample).
- [x] 2.4 `HealthServiceConnector` (`wear/.../sensor/`): bungkus `HealthTrackingService` + `ConnectionListener` menjadi state `StateFlow<ConnectionState>`; tangani error SDK (termasuk `SDK_POLICY_ERROR` → pesan "aktifkan Developer Mode").
- [x] 2.5 Cek kapabilitas tracker yang tersedia di device, log hasilnya.
- [x] 2.6 Wrapper tracker → `Flow`: `accelerometerFlow()`, `ppgGreenFlow()`, `heartRateIbiFlow()`; listener di-unset saat flow dibatalkan.
- [x] 2.7 Layar debug: tombol Start/Stop, angka terakhir PPG/ACC/HR, jumlah sampel per detik.
- [x] 2.8 Catat di `docs/DECISIONS.md`: satuan & rentang nilai ACC dan PPG yang sebenarnya (dari API reference + observasi).

**Selesai jika:** [DEVICE ✓] Logcat menampilkan ±25 sampel/detik untuk PPG & ACC dan nilai HR/IBI, tanpa crash selama 10 menit.

---

## Tahap 3 — Perekaman di jam [AGENT]

**Tujuan:** perekaman tahan lama di background + perekaman ECG.

- [x] 3.1 `RecordingService`: foreground service `foregroundServiceType="health"` + notifikasi + Ongoing Activity; start/stop dari UI dan (nanti) dari perintah HP.
- [x] 3.2 `RingBuffer`/`BatchAssembler`: kumpulkan PPG, ACC, IBI per **30 detik** → `SensorBatch` (dengan `seq`, `sessionId`, timestamp awal, flag sampel hilang).
- [x] 3.3 Penyimpanan sementara di jam (file kecil/Room) untuk batch yang belum terkirim; hapus setelah HP konfirmasi.
- [x] 3.4 Skema monitoring: `CONTINUOUS` dan `INTERVAL(onMin, offMin)` (default 2/8).
- [x] 3.5 Layar ECG: instruksi "tempelkan jari ke tombol atas", progress 30 detik, indikator lead-off; **pause tracker continuous selama ECG**, lanjutkan setelahnya.
- [x] 3.6 `EcgRecording` disimpan lokal sampai terkirim.
- [x] 3.7 Unit test `BatchAssembler` (urutan, jumlah sampel, batas window, sampel hilang).

**Selesai jika:** test lulus; [DEVICE ✓] rekaman 1 jam dengan layar mati menghasilkan ±120 batch berurutan; satu rekaman ECG ±15.000 sampel (500 Hz × 30 s). — ✓ 24 Des 2026, Watch6 (PROGRESS).

---

## Tahap 4 — Transport jam → HP [AGENT]

**Tujuan:** data sampai di HP dengan andal.

- [x] 4.1 Jam: `BatchSender` memakai `ChannelClient` ke node HP; retry dengan backoff; tandai batch terkirim setelah ack.
- [x] 4.2 HP: `ArythmaListenerService : WearableListenerService` menerima `/arythma/v1/batch` dan `/arythma/v1/ecg`, kirim ack.
- [x] 4.3 Perintah HP → jam via `MessageClient`: `start`, `stop`, `request_ecg`; status jam → HP.
- [x] 4.4 Deteksi kehilangan data: HP mengecek `seq` yang loncat dan mencatatnya.
- [x] 4.5 Tes unit: encode/decode pesan, logika ack & retry (dengan fake client).

**Selesai jika:** [DEVICE ✓] perekaman 1 jam → semua batch sampai di HP (seq lengkap), termasuk setelah Bluetooth sempat putus lalu tersambung lagi.

---

## Tahap 5 — Penyimpanan & export di HP [AGENT]

**Tujuan:** data tersimpan rapi dan bisa dianalisis di Python.

- [x] 5.1 Room: entitas `Session`, `SensorBatchEntity` (sinyal disimpan sebagai BLOB terkompresi), `EcgRecordingEntity`, `EpisodeEntity` (dipakai Tahap 10), `WindowResultEntity`.
- [x] 5.2 Repository + ViewModel; kebijakan retensi (mis. hapus sinyal mentah > 14 hari, kecuali sesi ditandai "penelitian").
- [x] 5.3 Export CSV per sesi: `ppg.csv`, `acc.csv`, `ibi.csv`, `ecg_<id>.csv`, `meta.json` (device, versi app, sampling rate) → share sheet Android.
- [x] 5.4 UI debug sederhana: daftar sesi, jumlah batch, tombol export, tombol Start/Stop monitoring & "Minta ECG".
- [x] 5.5 Script `ml/scripts/load_watch_export.py` untuk membaca export ini (dipakai Tahap 12–14).

**Selesai jika:** test lulus; [DEVICE ✓] export dari HP bisa dibaca script Python dan plot PPG/ACC/ECG terlihat wajar.

---

## Tahap 6 — Setup ML & data [AGENT + HUMAN]

**Tujuan:** lingkungan Python dan pipeline data yang dapat diulang.

- [x] 6.1 `ml/requirements.txt`, struktur `ml/src/arythma_ml/`, `pytest` jalan.
- [ ] 6.2 [HUMAN] Download dataset ke `ml/data/` (jangan di-commit):
  - **PhysioNet/CinC Challenge 2017** (ECG single-lead, 300 Hz, label N/A/O/~). Pakai label versi revisi terbaru.
  - **DeepBeat** repo (`github.com/AshleyLab/deepbeat`, berisi `deepbeat.h5`) + data di **Synapse syn21985690** (butuh akun & persetujuan penggunaan non-komersial).
  - **MIMIC PERform AF** (Zenodo; PPG+ECG 125 Hz, 35 subjek) — untuk uji tambahan.
  - **PPG-DaLiA** (PPG + ACC pergelangan saat aktivitas) — untuk motion gate.
- [ ] 6.3 Loader per dataset → format seragam: `{signal: np.ndarray, fs: int, label, subject_id, record_id}`.
- [ ] 6.4 `preprocess.py`: `resample(x, fs_in, fs_out)`, `bandpass_ppg`, `bandpass_ecg (0.5–40 Hz)`, `zscore`, `window(x, fs, seconds, step)`. Implementasi harus **mudah di-port ke Kotlin** (hindari fungsi SciPy yang sulit ditiru; dokumentasikan koefisien filter).
- [x] 6.5 `ml/scripts/make_golden.py`: hasilkan `ml/golden/*.json` (input acak + sinyal contoh → output tiap fungsi preprocessing).
- [x] 6.6 Split per subjek (train/val/test) disimpan sebagai file daftar ID, seed 42.

**Selesai jika:** `pytest` lulus; tes memastikan tidak ada subjek yang muncul di dua split.

---

## Tahap 7 — Baseline tanpa training [AGENT]

**Tujuan:** alur end-to-end jalan **sebelum** ada model ML, sekaligus jadi pembanding.

- [x] 7.1 Python: `rr_irregularity_features(ibi_ms)` → RMSSD, CoV, sample entropy, dll.; `af_rule(features, thresholds)`.
- [x] 7.2 Python: deteksi R-peak ECG dengan NeuroKit2 → fitur RR → `af_rule`. Evaluasi di split test CinC 2017.
- [x] 7.3 Python: fitur motion gate dari ACC: magnitude `sqrt(x²+y²+z²)`, std per window, energi pita frekuensi; `is_clean(window)` berbasis threshold. Tentukan threshold awal dari PPG-DaLiA. (`mag_std` ≤ 0,75 m/s², ADR-024)
- [x] 7.4 Kotlin (`mobile/.../signal/` & `.../inference/`): port fitur RR, `af_rule`, dan motion gate; tes paritas memakai golden.
- [x] 7.5 Sambungkan ke pipeline HP: batch masuk → gate → aturan IBI → simpan `WindowResult` → episode sederhana.
- [x] 7.6 [HUMAN] Tetapkan threshold awal bersama pembimbing (catat di `DECISIONS.md`). — Didelegasikan user ke agent 24 Des 2026 (ADR-024); masih perlu ditinjau pembimbing.

**Selesai jika:** paritas lulus; [DEVICE ✓] HP menampilkan hasil per window (clean/noisy, irregular/regular) dari data jam secara live. — ✓ 24 Des 2026, Watch6 + A23 (PROGRESS).

---

## Tahap 8 — Model PPG: DeepBeat [DIBATALKAN — ADR-023]

**Tujuan:** model PPG siap pakai di HP.

> Dibatalkan 24 Des 2026: data uji DeepBeat tidak bisa didapat, sehingga model tidak bisa diverifikasi. Tahap 1 memakai aturan interval puncak PPG (Tahap 7, ADR-022/024). Task di bawah disimpan sebagai arsip.

- [x] 8.1 Load `deepbeat.h5` (`tf_keras` / TF versi lama bila perlu), cetak `model.summary()`; dokumentasikan input (harapan: 800×1 = 25 s @ 32 Hz) dan **semua** output (kualitas sinyal + ritme) di `DECISIONS.md`. Jangan menebak arti output — cocokkan dengan kode/notebook repo DeepBeat.
- [ ] 8.2 Tiru preprocessing DeepBeat persis (lihat kode repo) di `preprocess.py`.
- [ ] 8.3 Evaluasi model asli di test set DeepBeat → harus mendekati angka paper; kalau jauh, preprocessing salah.
- [ ] 8.4 Simulasi domain Watch4: resample data DeepBeat ke 25 Hz lalu kembali ke 32 Hz → evaluasi ulang (ukur dampak sampling rate jam).
- [ ] 8.5 Export `deepbeat.tflite` (float16 & int8), bandingkan output dengan Keras (selisih kecil), tulis `deepbeat.json` (metadata, lihat `AGENTS.md` §6.3).
- [ ] 8.6 (Opsional) Fine-tune bila performa turun signifikan di 8.4.

**Selesai jika:** laporan `ml/reports/deepbeat_eval.md` berisi metrik (AUROC, F1, sensitivitas, spesifisitas) untuk model asli vs TFLite vs simulasi 25 Hz.

---

## Tahap 9 — Model ECG: CNN CinC 2017 [AGENT]

**Tujuan:** model konfirmasi ECG 30 detik.

- [x] 9.1 Preprocessing: resample 500→300 Hz (untuk data jam), bandpass 0.5–40 Hz, z-score, crop/pad 30 s (9.000 sampel).
- [x] 9.2 Model 1D-CNN/ResNet-1D kecil (target < 2 MB setelah kuantisasi), 4 kelas N/A/O/~.
- [x] 9.3 Tangani ketidakseimbangan kelas (class weight / oversampling); augmentasi ringan (noise, scaling, baseline wander).
- [x] 9.4 Training di Colab; simpan config & seed; evaluasi per kelas (F1, confusion matrix) di test split.
- [x] 9.5 Bandingkan dengan baseline rule-based Tahap 7.2.
- [x] 9.6 Export `ecg_cnn.tflite` + `ecg_cnn.json`; verifikasi output TFLite vs Keras.

**Selesai jika:** `ml/reports/ecg_eval.md` lengkap; F1 kelas AF dilaporkan apa adanya (jangan dibulatkan/dipercantik).

---

## Tahap 10 — Inference di HP [AGENT]

**Tujuan:** pipeline two-stage berjalan di HP.

- [x] 10.1 Taruh `*.tflite` + `*.json` di `mobile/src/main/assets/models/`; loader membaca metadata dan memvalidasi hash/sampling rate.
- [ ] 10.2 Port preprocessing DeepBeat & ECG ke Kotlin; **tes paritas golden wajib lulus**.
- [ ] 10.3 `PpgClassifier` (LiteRT): input window 25 s → output kualitas + probabilitas AF.
- [x] 10.4 `EcgClassifier` (LiteRT): input 30 s → 4 kelas + probabilitas.
- [ ] 10.5 `EpisodeEngine`: window clean (gate ACC) → PPG → jika **k dari n** window terakhir AF (default 4/5 sejak ADR-024, konfigurasi di DataStore) → kirim `request_ecg` ke jam (dengan cooldown, mis. maks 1×/30 menit) → hasil ECG menentukan status episode (`SUSPECTED`, `CONFIRMED_AF`, `NOT_AF`, `INCONCLUSIVE`).
- [ ] 10.6 Inference di background (WorkManager/coroutine `Dispatchers.Default`); ukur waktu inference per window dan log.
- [x] 10.7 Unit test `EpisodeEngine` dengan skenario sintetis (AF berulang, noise, cooldown).

**Selesai jika:** semua test lulus; [DEVICE ✓] demo end-to-end: monitoring → (simulasi/rekaman) PPG tidak teratur → notifikasi rekam ECG → hasil ECG tersimpan sebagai episode. — ✓ 24 Des 2026, Watch6 + A23 lewat replay (PROGRESS).

> Catatan demo: untuk menguji tanpa pasien AF, sediakan **mode replay** di build debug: HP memutar ulang sinyal dari dataset (mis. segmen AF DeepBeat/CinC) seolah-olah datang dari jam. *(Ada sejak 24 Des, ADR-027: `ml/scripts/make_replay.py` + kartu "Replay dataset" di layar Debug HP.)*

---

## Tahap 11 — Fitur aplikasi [AGENT]

**Tujuan:** aplikasi yang layak didemokan ke juri.

- [x] 11.1 Onboarding + **disclaimer** (alat skrining penelitian, bukan diagnosis; hubungi dokter/IGD bila ada gejala).
- [x] 11.2 Dashboard: status monitoring, baterai jam, AF burden hari ini, episode terakhir.
- [ ] 11.3 Riwayat episode: waktu, durasi, status, **konteks aktivitas** (diam/jalan/tidur dari ACC), grafik PPG. *(Sebagian: daftar + detail + tautan ECG sudah ada; grafik PPG dan pengisian konteks aktivitas belum.)*
- [x] 11.4 Viewer ECG 30 s (grid kertas ECG, zoom) dengan Vico/Canvas.
- [ ] 11.5 Laporan PDF (`PdfDocument`): identitas, rentang tanggal, ringkasan episode, strip ECG → share sheet.
- [x] 11.6 Pengaturan: skema monitoring, parameter k/n & cooldown (mode peneliti), kontak dokter/keluarga, retensi data.
- [ ] 11.7 Jam: layar status ringkas, tombol "Rekam ECG", getar + layar ECG saat diminta HP; Tile (opsional). *(Sebagian: getar + full-screen intent ke layar ECG, layar ECG boleh tampil di atas kunci dan menyalakan layar, tombol izin full-screen di Android 14+. Dicek di Watch6 24 Des: layar ECG terbuka 0,13 dtk setelah permintaan HP, dan getar 3 × 500 ms terasa di tangan. Tile belum.)*
- [x] 11.8 Aksesibilitas dasar (ukuran teks, kontras) — pengguna adalah penyintas stroke.

**Selesai jika:** [DEVICE ✓] skenario demo lengkap berjalan mulus di Watch4 + HP; teks UI sudah ditinjau (tanpa klaim diagnosis).

---

## Tahap 12 — Eksperimen inovasi accelerometer [AGENT + HUMAN]

**Tujuan:** membuktikan accelerometer mengurangi false alarm.

| Varian | Isi |
|---|---|
| A (baseline) | PPG saja |
| B (gating) | PPG + motion gate (window bergerak dibuang) |
| C (fusion) | PPG + ACC masuk model bersama (multimodal) |

- [ ] 12.1 Python: kerangka eksperimen `ml/scripts/compare_variants.py` dengan metrik: sensitivitas, spesifisitas, F1, AUROC, **false alarm per jam**, % window dibuang.
- [ ] 12.2 Varian B: optimalkan threshold gate di data validasi (bukan test).
- [ ] 12.3 Varian C: model fusi ringan (mis. cabang PPG DeepBeat beku + cabang ACC kecil, atau 1D-CNN/Bi-GRU dua kanal); training di data yang punya PPG+ACC.
- [ ] 12.4 [HUMAN] Rekam relawan sehat (Tahap 14.2) untuk mengukur false alarm per jam di Watch4.
- [ ] 12.5 Bila C unggul, export `fusion.tflite` dan tambahkan sebagai opsi di `EpisodeEngine` (feature flag).

**Selesai jika:** `ml/reports/accel_variants.md` berisi tabel A vs B vs C + interpretasi jujur (termasuk bila hasilnya tidak signifikan).

---

## Tahap 13 — Studi baterai [HUMAN + AGENT]

- [ ] 13.1 [AGENT] Mode eksperimen di app: log baterai jam & HP tiap 5 menit ke DB, bisa di-export.
- [ ] 13.2 [HUMAN] Uji tiap skema dari baterai penuh sampai ≤15%: `CONTINUOUS`, `INTERVAL 2/8`, `INTERVAL 1/4`, `ONLY_WHEN_STILL` (gate ACC). Kondisi sama (layar, notifikasi).
- [ ] 13.3 [AGENT] Script analisis → tabel jam per skema + grafik.

**Selesai jika:** `ml/reports/battery.md` lengkap dengan kondisi uji tercatat.

---

## Tahap 14 — Validasi & evaluasi [HUMAN + AGENT]

- [ ] 14.1 [HUMAN] Ajukan **ethical clearance** (KEPK RS/kampus mitra) — mulai sedini mungkin, prosesnya bisa lama.
- [ ] 14.2 [HUMAN] Relawan sehat: protokol diam / jalan / mengetik / tidur; Watch4 disiapkan tim (jangan minta relawan mengaktifkan developer mode).
- [ ] 14.3 [HUMAN] (Jika ada RS mitra) pasien AF & non-AF memakai Watch4 bersamaan dengan Holter/ECG standar; label dari dokter = ground truth.
- [ ] 14.4 [HUMAN] Pembanding tambahan: hasil model ECG vs app ECG bawaan Samsung untuk rekaman yang sama (bila tersedia di wilayah).
- [ ] 14.5 [AGENT] Script sinkronisasi waktu jam ↔ referensi, pelabelan window, dan evaluasi akhir → `ml/reports/final_eval.md` (metrik dengan confidence interval, jumlah subjek, batasan studi).

**Selesai jika:** laporan akhir berisi metrik di data publik **dan** data Watch4, beserta batasan (ukuran sampel, domain shift, populasi).

---

## Tahap 15 — Finalisasi [SEMUA]

- [ ] 15.1 Release build: keystore rilis (simpan di luar repo), `minifyEnabled` + aturan ProGuard untuk LiteRT & SDK Samsung; uji release build di device.
- [ ] 15.2 Ingat: tanpa partnership Samsung, app jam hanya jalan dengan Developer Mode — cukup untuk prototipe/kompetisi. Catat di README.
- [ ] 15.3 README final: arsitektur, cara build, cara dapat SDK, dataset & lisensi, sitasi (CinC 2017, DeepBeat, MIMIC PERform, PPG-DaLiA).
- [ ] 15.4 Bahan laporan/proposal: diagram arsitektur, alur two-stage, tabel hasil Tahap 8/9/12/13/14, screenshot app.
- [ ] 15.5 Video demo end-to-end.

---

## Lampiran A — Prompt contoh untuk Claude Code

Gunakan prompt pendek dan spesifik per task:

```
Baca AGENTS.md dan bagian Tahap 0A di DEVELOPMENT-GUIDES.md.
Kerjakan 0A.1 sampai 0A.11 di Mac ini. Jangan pakai sudo; minta konfirmasi saya
sebelum menerima lisensi Android SDK (0A.5). Akhiri dengan hasil verifikasi 0A.11.
```

```
Zip Samsung Health Sensor SDK sudah ada di ~/Downloads. Kerjakan task 0B.12,
lalu 0B.14 bagian [AGENT] (jam sudah muncul di adb devices).
```

```
Baca AGENTS.md dan bagian Tahap 1 di DEVELOPMENT-GUIDES.md.
Kerjakan task 1.1 sampai 1.4 saja. Tanyakan package name sebelum 1.3.
Jalankan ./gradlew assembleDebug test, lalu update checklist dan docs/PROGRESS.md.
```

```
Kerjakan task 2.4–2.6. Gunakan HANYA API yang ada di docs/vendor/samsung-health-sensor-sdk
(sample app + API reference). Kalau ada yang tidak jelas, berhenti dan tanya saya.
```

```
Kerjakan task 10.2. Port preprocessing DeepBeat dari ml/src/arythma_ml/preprocess.py ke Kotlin,
lalu buat tes JUnit yang membaca ml/golden/*.json. Jangan ubah SignalConfig.
```

## Lampiran B — Timeline acuan (±21 minggu)

| Minggu | Track Android | Track ML |
|---|---|---|
| 1 | Tahap 0 | Tahap 0 |
| 2–3 | Tahap 1–2 | Tahap 6 |
| 4–5 | Tahap 3–4 | Tahap 7 (Python) |
| 6–7 | Tahap 5, 7 (Kotlin) | Tahap 8 |
| 8–9 | Tahap 10 | Tahap 9 |
| 10–12 | Tahap 11 | Tahap 12 |
| 13–14 | Tahap 13 | Tahap 12 |
| 15–19 | Tahap 14 | Tahap 14 |
| 20–21 | Tahap 15 | Tahap 15 |

Jika waktu mepet, prioritas minimum: **Tahap 1–5, 7, 9, 10, 12 (varian A vs B), 14.2** — sudah cukup membuktikan inovasi accelerometer.
