# PROGRESS.md — Arythma

Log progres. Satu entri per task/kelompok task, terbaru di bawah.

---

## 2026-12-14 — Tahap 0A: Setup Mac

**Task:** 0A.1–0A.11

**Kondisi awal:** Homebrew, OpenJDK 17, Git, Android SDK (`~/Android/sdk` dengan cmdline-tools, platform 34–36, build-tools 33–36), Android Studio, dan VS Code sudah terpasang sebelumnya. Lisensi SDK sudah diterima.

**Yang dikerjakan:**
- `brew install python@3.11` → Python 3.11.18.
- Extension VS Code: `JetBrains.kotlin-server`, `ms-toolsai.jupyter` (yang lain sudah ada).
- Blok `# >>> arythma >>>` di `~/.zshrc`: menambah `$ANDROID_HOME/cmdline-tools/latest/bin` dan CLI `code` ke `PATH`.
- `docs/vendor/`, `docs/PROGRESS.md`, `docs/DECISIONS.md`; `git init` (branch `master`, belum ada commit).

**File berubah:** `~/.zshrc` (append), `docs/*`, `DEVELOPMENT-GUIDES.md` (checklist).

**Verifikasi (0A.11, di `zsh -i` baru):** `java -version` → 17.0.14; `ANDROID_HOME=~/Android/sdk`; `sdkmanager --list_installed` OK; `adb` 1.0.41; `python3.11` 3.11.18; `git` 2.48.1; extension kotlin/python/gradle/jupyter terdaftar.

**Menyimpang dari guide:** SDK di `~/Android/sdk`, bukan `~/Library/Android/sdk` (lihat `DECISIONS.md` ADR-001). 0A.5 (terima lisensi) dilewati karena lisensi sudah diterima sebelumnya.

**Tertunda:**
- Android Studio: arahkan SDK location ke `~/Android/sdk` (saat ini ada SDK kedua di `~/Library/Android/sdk`).
- Tahap 0B seluruhnya [HUMAN].

## 2026-12-14 — Repo publik & commit pertama

- Package `com.arythma` dan repo publik dikonfirmasi user (ADR-003).
- `.gitignore` (task 1.1) dibuat sebelum commit pertama: `*.aar`, SDK vendor, dataset, `.h5`, keystore, CSV export.
- Repo: https://github.com/syauqinadhif/arythma (branch `main`).

## 2026-12-14 — Tahap 1: Skeleton repo

**Task:** 1.2–1.10

**Yang dikerjakan:**
- Gradle multi-module (`:shared`, `:wear`, `:mobile`), version catalog, wrapper 8.14.3 (ADR-004).
- `shared`: `AppIds`, `SignalConfig`, `DataLayerPaths`, `SensorBatch`, `EcgRecording`, `Command`, `WatchStatus`, `ProtocolCodec` (ProtoBuf), `ArLog` (ADR-005).
- `wear`: Compose for Wear OS, `minSdk 30`, layar "Hello Arythma", `standalone=false`.
- `mobile`: Compose + Material 3, Hilt (`@HiltAndroidApp`, `@AndroidEntryPoint`), `minSdk 26`, layar "Hello Arythma" + disclaimer.
- `applicationId = "com.arythma"` di kedua app.
- Spotless + ktlint 1.5.0, `.editorconfig`.
- `ml/config/signal_config.json`, `README.md`, ADR-004..006.

**File berubah:** `settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`, `gradle/`, `gradlew*`, `.editorconfig`, `shared/`, `wear/`, `mobile/`, `ml/config/`, `README.md`, `docs/*`.

**Verifikasi:** `./gradlew assembleDebug test spotlessCheck lint` → BUILD SUCCESSFUL. 7 tes JVM lulus (`ProtocolRoundTripTest` 5, `SignalConfigTest` 2). Tes paritas dicek gagal bila `PPG_HZ` di JSON diubah ke 26, lalu dikembalikan.

**Tertunda:**
- [DEVICE ✓] Tahap 1: install kedua app ke jam & HP (butuh Tahap 0B selesai).
- Tipe array PPG/ACC/ECG di protokol diverifikasi di task 2.8.
- Lisensi repo belum dipilih (ADR-006).

## 2026-12-14 — Tahap 6.1: Setup ML

**Task:** 6.1

**Yang dikerjakan:** `ml/requirements.txt`, `ml/pyproject.toml` (paket `arythma_ml`, konfigurasi pytest), `ml/src/arythma_ml/config.py` (loader `signal_config.json`, `SEED = 42`), `ml/tests/test_signal_config.py`, folder `notebooks/`, `scripts/`, `golden/`.

**Verifikasi:** `cd ml && python3.11 -m venv .venv && .venv/bin/pip install -r requirements.txt && .venv/bin/pytest` → 3 passed. Import semua paket + satu operasi TF berhasil.

**Catatan:** SciPy 1.15 tidak bisa di-load di macOS 27, dikunci ke 1.16.3 (ADR-007).

**Tertunda:** 6.2 download dataset [HUMAN]; `adb devices` masih kosong (0B.2–0B.10 belum).

## 2026-12-14 — Tahap 0B.12: Extract SDK

**Yang dikerjakan:** zip SDK v1.4.1 di-extract ke `docs/vendor/samsung-health-sensor-sdk/1.4.1/` (tidak di-commit). Signature API publik diekstrak dengan `javap` ke `api-signatures-1.4.1.txt`. Hasil dicatat di ADR-008.

**Temuan:** zip tidak berisi sample app atau API reference offline (hanya link). 0B.14 butuh user men-download sample app dari situs Samsung. Tipe data `.aar` cocok dengan protokol v1.

**Status device:** HP terdeteksi lewat USB tapi `unauthorized`; jam belum tersambung (Debug over Wi-Fi "Unavailable").

## 2026-12-14 — Tahap 0B: device tersambung, sample SDK, install Tahap 1

**Device (`adb devices`):**
- HP: Galaxy A23 `SM-A235F`, Android 14, USB, serial `RR8TB05X45J`.
- Jam: Galaxy Watch4 Classic `SM-R890`, Android 11 / API 30, build `R890XXU1EVA8`, Wi-Fi `192.168.1.3:5555` (ditemukan lewat `adb mdns services`).

**Sample SDK:** `ECGMonitor.zip` dan `HRTracker.zip` di-extract ke `docs/vendor/samsung-health-sensor-sdk/samples/` (tidak di-commit). `.aar` di dalamnya identik (SHA-256 sama) dengan `.aar` di zip SDK. Kode sample discan: tidak ada panggilan jaringan/exec.

**0B.14 [AGENT]:** HRTracker di-build dengan Gradle 8.14.3 lokal (bukan `gradle-wrapper.jar` dari zip) dan ter-install ke jam. Koneksi ke Health Tracking Service **gagal**:
```
HealthTrackingConnector: packageInfo version : 110009001 min health version required :160503000
ConnectionManager: Could not connect to Health Tracking Service
```
Health Platform di jam `1.1.00.09`, SDK 1.4.1 butuh ≥ `1.6.05.03`. Penyebab: firmware jam lama (0B.6 belum dilakukan). → **0B.6 dan 0B.14 [HUMAN] belum selesai.**

**Tahap 1 di device:** `:wear:installDebug` (jam) dan `:mobile:installDebug` (HP) berhasil; log `Arythma: [wear] app started` dan `[mobile] app started`, tanpa crash. [DEVICE ✓] menunggu konfirmasi visual user.

## 2026-12-14 — Tahap 2: PoC sensor (kode)

**Task:** 2.1, 2.2, 2.4, 2.5 selesai (diverifikasi di jam); 2.3, 2.6, 2.7 kode selesai, menunggu uji di jam.

**Yang dikerjakan:**
- `wear/libs/samsung-health-sensor-api-1.4.1.aar` (dari zip SDK lokal, di-`.gitignore`), dependency `fileTree(libs/*.aar)` seperti sample.
- Manifest: `WAKE_LOCK`, `BODY_SENSORS`, `READ_HEART_RATE`, `ACTIVITY_RECOGNITION`, `READ_ADDITIONAL_HEALTH_DATA`, `<queries>` Health service, `taskAffinity=""` (dari sample).
- `wear/.../sensor/`: `HealthServiceConnector` (`StateFlow<ConnectionState>`, `resolve()` untuk update platform), `TrackerFlows` (`accelerometerFlow`, `ppgGreenFlow` dengan fallback `PPG_GREEN`, `heartRateIbiFlow`), `SensorPermissions`, `SampleRateEstimator`.
- `wear/.../debug/`: `SensorDebugViewModel` + `SensorDebugScreen` (status koneksi, tombol izin/update/Mulai-Berhenti, nilai terakhir & Hz per sensor, layar tetap nyala saat merekam). Log `[debug] rate ...` tiap detik (debug build).
- Keputusan & arti nilai: ADR-009.

**Verifikasi:** `./gradlew assembleDebug test spotlessCheck lint` lulus; 12 tes JVM (baru: `SampleRateEstimatorTest` 5). Di jam: koneksi ke Health Tracking Service sukses setelah Health Platform `1.6.05.03`, capability ter-log, tanpa crash.

**Tertunda:**
- [HUMAN] beri izin sensor di jam, tekan Mulai → cek ±25 Hz PPG & ACC, HR/IBI, 10 menit tanpa crash (kriteria Tahap 2).
- `PPG_CONTINUOUS` belum tersedia di firmware jam ini; sementara pakai `PPG_GREEN` (deprecated). Update firmware jam (0B.6) masih disarankan.
- 2.8 satuan ACC & PPG dari observasi.

## 2026-12-14 — Tahap 3.2 + 3.7: BatchAssembler (dikerjakan sambil jam di-update)

**Yang dikerjakan:** `wear/.../recording/BatchAssembler.kt` (window 30 s per timestamp sampel, watermark antar-stream, batas lag 12 menit, flag gap, `seq` tanpa lubang untuk window kosong, IBI + status). Field opsional `SensorBatch.ibiStatus` (proto 10). ADR-010.

**Verifikasi:** `./gradlew assembleDebug test spotlessCheck lint` lulus; 24 tes JVM (baru: `BatchAssemblerTest` 12; `ProtocolRoundTripTest` mencakup `ibiStatus`).

**Temuan:** repo DeepBeat tidak berisi kode preprocessing (ADR-011) → 6.4 `bandpass_ppg` ditunda sampai parameter dari paper dipastikan.

**Tertunda:** asumsi timestamp SDK = epoch ms dicek di 2.8; `BatchAssembler` belum dipakai service (3.1).

## 2026-12-14 — Tahap 3: perekaman di jam (kode)

**Task:** 3.3, 3.4 selesai (JVM test). 3.1, 3.5, 3.6 kode selesai, menunggu uji di jam.

**Yang dikerjakan:**
- `MonitoringSchedule` (continuous / interval, default 2/8), `FileQueue` + `PendingStore` (atomik, urut, batas 200 MB, evict terlama).
- `TrackerStream` (flush + stop tanpa kehilangan data), `ContinuousSession`, `RecordingEngine` (jadwal, flush, jeda ECG, stop graceful), `BatchAssembler.notePause`.
- `RecordingService` (foreground `health`, notifikasi, Ongoing Activity), `WearGraph`.
- `EcgCapture`, `EcgRecorder`, `EcgViewModel`, `EcgActivity` (instruksi, progres 30 s, indikator kontak).
- Layar debug: tombol rekam di latar / hentikan, Rekam ECG, status engine + jumlah antrean. ADR-012.

**Verifikasi:** `./gradlew assembleDebug test spotlessCheck lint` lulus; 49 tes JVM (baru: `MonitoringScheduleTest` 7, `PendingStoreTest` 7, `RecordingEngineTest` 5, `EcgCaptureTest` 5, `BatchAssemblerTest` +1).

**Tertunda [DEVICE ✓]:** rekaman 1 jam layar mati → ±120 batch berurutan (cek antrean di layar debug / logcat `[recording] batch seq=`); satu ECG ±15.000 sampel.

## 2026-12-14 — Tahap 4: transport jam → HP (kode)

**Task:** 4.1–4.5 selesai (JVM test). Kriteria [DEVICE ✓] (1 jam, semua batch sampai termasuk setelah Bluetooth putus) menunggu jam.

**Yang dikerjakan:**
- `shared`: `ChannelFraming` (frame `[int32 len][payload]` + balasan ACK/NACK), `DataLayerPaths.CMD_PREFIX`.
- Jam: `BatchSender` (ECG dulu lalu batch, hapus setelah ACK, backoff 2 s → 5 menit), `DataLayerPhoneLink`, `WatchMessageService` (start/stop/request_ecg; notifikasi bila FGS dilarang dari background), `WatchNotifications`, `StatusReporter`, wiring di `WearGraph`, capability `arythma_watch`.
- HP: `ArythmaListenerService` (channel + status), `IncomingHandler` (decode → simpan → ACK; payload rusak dikarantina), `SeqGaps`, `WatchCommander`, `WatchStatusRepository`, capability `arythma_phone`.
- Backup Android dimatikan + `dataExtractionRules` di kedua app. ADR-013.

**Verifikasi:** `./gradlew assembleDebug test spotlessCheck lint` lulus, lint bersih.
- Tes baru: `ChannelFramingTest` 5, `BatchSenderTest` 7, `IncomingHandlerTest` 7, `SeqGapsTest` 3.

## 2026-12-14 — Tahap 5: penyimpanan & export di HP (kode)

**Task:** 5.1–5.5 selesai (JVM test + pytest). Kriteria [DEVICE ✓] (export dari HP dibaca script Python, plot wajar) menunggu jam.

**Yang dikerjakan:**
- Room v1 (`mobile/schemas/` di-commit): `session`, `sensor_batch` (gzip ProtoBuf, unik `sessionId+seq`), `ecg_recording`, `episode`, `window_result`.
- `RecordingRepository` (implementasi `IncomingStore`), `RetentionPolicy` (14 hari, sesi "penelitian" dikecualikan, hanya batch mentah), `RetentionWorker` harian (WorkManager).
- Export: `SessionExportWriter` (format v1: `meta.json`, `batches.csv`, `ppg.csv`, `acc.csv`, `ibi.csv`, `ecg_<id>.csv`) → zip di cache → share sheet via `FileProvider`.
- UI debug HP: status jam, Mulai kontinu/interval, Stop, Minta ECG, daftar sesi (batch, jumlah hilang, toggle penelitian, Export), daftar ECG.
- Python: `arythma_ml/watch_export.py` (`load_export` untuk zip/dir) + `scripts/load_watch_export.py` (ringkasan, `--plot out.png`).
- Fixture bersama `ml/tests/fixtures/watch_export_v1/` dibuat oleh tes Kotlin dan dibaca pytest. Regenerasi: `ARYTHMA_UPDATE_FIXTURES=1 ./gradlew :mobile:testDebugUnitTest --rerun`.

**Verifikasi:**
- `./gradlew assembleDebug test spotlessCheck lint` lulus: 75 tes JVM (baru: `SessionExportWriterTest` 3, `GzipTest` 1).
- `pytest`: 12 lulus.

**Catatan:** `t_ms` PPG/ACC di export bersifat nominal (awal batch + indeks / rate), karena timestamp per sampel tidak dikirim (ADR-010).

## 2026-12-14 — Tahap 6–10 bagian tanpa data/device

**Task selesai:** 6.5, 6.6, 7.1, 7.4, 7.5, 9.2, 9.3, 10.7. Sebagian: 6.3 (loader CinC & PPG-DaLiA; DeepBeat & MIMIC menunggu file), 6.4 (semua kecuali cutoff `bandpass_ppg`, ADR-011), 7.2/7.3 (kode & skrip siap, butuh data), 9.4–9.6 (skrip training/export siap, butuh CinC), 10.1/10.4 (loader + validasi metadata + `EcgClassifier` siap, belum ada model), 10.5 (engine selesai; konfigurasi DataStore menyusul di 11.6).

**Yang dikerjakan:**
- Python:
  - `preprocess.py` (resample linear, Butterworth SOS zero-phase portabel, z-score, min-max, window, `preprocess_ecg`).
  - `datasets/` (CinC 2017, PPG-DaLiA), `split.py` + `scripts/make_splits.py`.
  - `features.py` (RR & motion), `rules.py` (AfRule, MotionGate, `fit_threshold` Youden), `ecg_rr.py` (NeuroKit2), `metrics.py`.
  - `models/ecg_cnn.py` (ResNet-1D, 1,05 jt parameter), `augment.py`, `export.py`.
  - Skrip `eval_rr_baseline_cinc.py`, `train_ecg_cnn.py`, `export_ecg_cnn.py`.
- Golden: `ml/golden/preprocess.json` dan `features.json`, dengan tes basi di pytest.
- Kotlin:
  - `signal/Preprocess.kt`, `signal/Features.kt`, `inference/Rules.kt`, `EpisodeEngine`.
  - `BatchAnalyzer` + `AnalysisPipeline` (batch → fitur → `window_result` → episode → `request_ecg`).
  - `ModelMetadata` + `EcgClassifier` (LiteRT 1.4.2).
- Paper DeepBeat (PMC7481177) dibaca: min-max [0,1], bandpass (cutoff tidak disebut), downsample ×4 128→32 Hz → ADR-011 diperbarui. ADR-015, ADR-016.

**Verifikasi:**
- `./gradlew assembleDebug test spotlessCheck lint` lulus, lint bersih.
- Paritas golden Kotlin↔Python lulus (≤1e-4 relatif rentang untuk preprocessing, ≤1e-6 untuk fitur). Tes paritas terbukti gagal saat resample sengaja digeser.
- `pytest`: 50 lulus, termasuk training 1 epoch + export TFLite float32/float16/int8 pada data sintetis kecil.

**Tertunda:**
- Data CinC 2017 → `make_splits.py`, `eval_rr_baseline_cinc.py`, `train_ecg_cnn.py` (Colab/CPU), `export_ecg_cnn.py`.
- PPG-DaLiA → verifikasi struktur pickle + threshold motion gate.
- Threshold 7.6 (bersama pembimbing) → `assets/models/thresholds.json`.
- `deepbeat.h5` untuk Tahap 8.

## 2026-12-15 — DeepBeat 8.1, CinC 2017, baseline RR, model ECG v1

**Task selesai:** 8.1, 7.2, 9.1, 9.4, 9.5, 9.6, 10.1, 10.4.

**Yang dikerjakan:**
- `deepbeat.h5` diunduh (hash dipin, layer diperiksa sebelum load), output dipetakan dari kode repo DeepBeat (ADR-017).
- CinC 2017 diunduh ke `ml/data/cinc2017/`, lalu split dibuat (`ml/splits/cinc2017.json`).
- Baseline RR dievaluasi: test F1 AF 0,316.
- ECG CNN dilatih 38 epoch: test F1 AF 0,836, makro N/A/O 0,837.
- Export float16 dipasang di `mobile/src/main/assets/models/ecg_cnn.{tflite,json}`.
- Laporan: `ml/reports/ecg_eval.md`, `rr_baseline_vs_ecg_cnn.md`, `ecg_export_parity.json`. ADR-018.

**Verifikasi:**
- `./gradlew assembleDebug test spotlessCheck lint` lulus, termasuk `BundledModelTest`.
- `pytest` 52 lulus.

**Tertunda:**
- [DEVICE ✓] ECG nyata dari jam → klasifikasi di HP (cek waktu inference di logcat `[ecg-model]`).
- Evaluasi domain Watch4 (tahap validasi).
- Evaluasi DeepBeat 8.3–8.4 menunggu data Synapse.

## 2026-12-15 — Tahap 11: UI HP (tanpa jam)

**Task selesai:** 11.1, 11.2, 11.4, 11.6, 11.8. 11.3 sebagian.

**Yang dikerjakan:**
- Tema baru yang mudah dibaca dan komponen bersama (`ui/theme`, `ui/components`).
- Onboarding + disclaimer + persetujuan (`ui/onboarding`).
- Beranda (`ui/home`):
  - status jam (baterai, antrean, error, peringatan data basi);
  - mulai/berhenti dan "Rekam ECG sekarang";
  - ringkasan hari ini;
  - kejadian terakhir;
  - kontak.
- Riwayat + detail kejadian (`ui/history`).
- Daftar + viewer ECG bergaya kertas EKG dengan zoom dan hasil model (`ui/ecg`).
- Pengaturan di DataStore: skema, kontak, retensi, mode peneliti dengan k/n/cooldown + layar teknis (`settings/`, `ui/settings`).
- Navigasi bawah (`ui/AppRoot.kt`); `MainActivity` kini hanya memanggil `AppRoot`.
- Pipeline analisis memakai k/n/cooldown dari pengaturan; retensi dari pengaturan. ADR-019.

**Verifikasi:** `./gradlew assembleDebug test spotlessCheck lint` lulus, lint 0 peringatan. Tes baru: `SettingsSanitizeTest`.

**Tertunda:**
- 11.3: grafik PPG di detail kejadian, pengisian konteks aktivitas.
- 11.5: laporan PDF.
- 11.7: UI jam.
- [DEVICE ✓] tinjau tampilan di HP (A23) dan alur demo lengkap.

## 2026-12-24 — Setup ulang di Galaxy Watch6

**Yang dikerjakan:**
- Pair ADB nirkabel dengan Watch6 (SM-R930) dan otorisasi USB HP.
- Install `wear-debug.apk` dan `mobile-debug.apk`.
- Health Platform diupdate user ke 1.6.05.03; Dev mode diaktifkan. ADR-020.

**Verifikasi di device (log + DB HP):**
- App jam tersambung ke Health Tracking Service; PPG source LEGACY_GREEN.
- Rekaman continuous: batch 30 dtk berisi sekitar 750 sampel PPG (≈ 25 Hz).
  - Batch pertama `flags=3` (celah PPG/ACC saat sensor baru menyala), batch berikutnya `flags=0`.
  - Batch terkirim lewat ChannelClient.
- HP menyimpan 1 sesi dan 3 batch ke Room; analisis berjalan (3 window, belum diberi skor karena `thresholds.json` belum ada).

**Tertunda:**
- [DEVICE ✓] dari user: uji 10 menit dengan jam dipakai (kriteria Tahap 2).
- Perintah start/stop dari HP (Tahap 4).
- Rekam ECG di jam lalu cek klasifikasi di HP (`[ecg-model]`).
- Tinjau tampilan UI baru di HP.

## 2026-12-24 — Tahap 2 lulus di Watch6

**Task selesai:** 2.3, 2.6, 2.7, 2.8. Kriteria Tahap 2 terpenuhi: 10 menit jam dipakai, PPG/ACC sekitar 25 Hz, HR/IBI keluar, tanpa crash.

**Verifikasi:**
- Logcat 600 dtk: PPG dan ACC 24,9–25,0 Hz di 597/597 detik; HR status 1 di 586 detik.
- Tidak ada `FATAL`/`AndroidRuntime`, dan PID app sama dari awal sampai akhir.
- Baterai jam turun dari 10% ke 7% selama 10 menit.

**Tertunda:**
- Verifikasi nilai IBI (ADR-021).
- Tahap 3: rekaman latar 1 jam dengan layar mati, serta ECG.

## 2026-12-24 — Ambang awal tahap 1 (7.3, 7.6) dan DeepBeat dibatalkan

**Task selesai:**
- 7.3 dan 7.6. Ambang dipilih agent atas delegasi user (ADR-024), masih perlu ditinjau pembimbing.
- Tahap 8 dibatalkan (ADR-023).

**Yang berubah:**
- `ml/src/arythma_ml/ppg.py` + `mobile/.../signal/PpgPeaks.kt`: SQI template per window (median korelasi denyut dengan template), dengan paritas golden (`ml/golden/ppg.json`, kasus `noisy_morphology`).
- `rules.py` + `Rules.kt`/`Thresholds.kt`: `min_sqi`/`minSqi`. Window dengan SQI rendah menjadi `INSUFFICIENT`.
- `BatchAnalyzer.kt`: memasukkan `sqi` ke fitur, sehingga ikut tersimpan di `featuresJson`.
- Data:
  - `datasets/mimic_perform_af.py` (loader baru);
  - `datasets/ppg_dalia.py`: R-peak ECG dada, satuan ACC g.
- `arythma_ml/episode.py`: twin `EpisodeEngine` untuk simulasi.
- Skrip baru:
  - `mimic_af_windows.py`, `fit_ppi_rule.py`, `fit_motion_gate.py`, `write_thresholds.py`;
  - laporan di `ml/reports/`.
- `ml/config/thresholds.json` dan salinannya di `mobile/src/main/assets/models/thresholds.json`.
- `AppSettings`: default episode 4/5.

**Verifikasi:**
- `pytest`: 67 lulus.
- `./gradlew assembleDebug test spotlessCheck lint`: lulus, termasuk `PpgGoldenTest`, `BundledThresholdsTest` (aset = config, default episode = config) dan `BatchAnalyzerTest` (SQI rendah → tidak dinilai).
- 18 batch rekaman Watch6 (duduk, sinus), dinilai ulang dengan ambang final: 16 reguler, 2 tidak dinilai, 0 ditandai.

**Tertunda:**
- [DEVICE ✓] kriteria Tahap 7: HP menampilkan hasil per window secara live dari jam.
- Tinjauan ambang oleh pembimbing.
- HP user masih menyimpan k = 3 di DataStore, perlu diubah ke 4 di Pengaturan.

## 2026-12-24 — Kriteria Tahap 7 terpenuhi di device

**Verifikasi:** rekaman latar sekitar 7 menit di Watch6 (user duduk), dengan ambang ADR-024 dan k = 4.
- Log HP mencatat bahwa ambang yang dimuat adalah `ppi_rule_v1` (ADR-024).
- 11 window pertama yang diperiksa:
  - 8 bersih dan reguler: HR 86–99 bpm, SQI 0,96–0,99, pNN50 maksimal 0,32;
  - 2 tidak dinilai karena batch memiliki celah PPG/ACC (`flags=3`: sensor baru menyala dan 1 jeda sekitar 1 dtk);
  - 1 ditolak motion gate (`mag_std` 0,93).
- Tidak ada episode dan tidak ada permintaan ECG.
- Screenshot Beranda HP: "34 potongan dianalisis · 12 cukup tenang untuk dinilai · 0 tampak tidak teratur", termasuk sesi lain hari ini. Riwayat: belum ada kejadian.

**Tertunda:**
- Tanggal di Beranda tampil dalam bahasa Inggris (mengikuti locale HP).
- Tahap 3: rekaman 1 jam layar mati dan ECG di jam.

## 2026-12-24 — Tahap 3 lulus di Watch6 (ECG + rekaman tidur 1 jam)

**Task selesai:** 3.1, 3.5, 3.6, dan kriteria [DEVICE ✓] Tahap 3.

**ECG:**
- **Tes 1:** 15.000 sampel. PPG/ACC/HR dijeda selama ECG lalu jalan lagi, dan ECG tersimpan di HP.
  - Model membaca *noisy* (0,97) karena jari terlepas sekitar 1 dtk di detik ke-6, yang menimbulkan lonjakan besar.
  - Bagian bersih (detik 7–30) dibaca *normal* 0,87–0,96 oleh model yang sama.
  - Lead-off tercatat 90%, padahal aslinya sekitar 3%. Penyebabnya: SDK hanya mengisi `LEAD_OFF` di 1 dari 10 titik, sisanya -1. Ini sesuai sample SDK yang membaca `list.get(0)`.
  - Diperbaiki di commit `bbef4f1`: flag yang tidak dilaporkan mewarisi laporan terakhir (`LeadOff` di `shared`), dan kontak yang lepas mengulang hitungan 30 dtk.
- **Tes 2** (setelah perbaikan): 15.000 sampel, 1 kali restart, lead-off 0%. Model: **normal 0,90**. R-peak ≈ 81 bpm, teratur.

**Rekaman tidur** (sesi `57394c5f`, mulai 04:45:50, jam dipakai tidur, layar mati, data via Bluetooth). Satu jam pertama:
- **120 batch, seq 0–119 berurutan**, jarak antar-awal batch tepat 30 dtk, tanpa batch hilang. Listrik/Wi-Fi sempat mati dan tidak berpengaruh, karena Bluetooth tidak terdampak.
- Total sampel PPG 88.771 dari 90.000 (98,6%).
- Penilaian HP: 118 window. Rinciannya:
  - 88 bersih dan reguler (HR 69–93 bpm, pNN50 maksimal 0,40, SQI ≥ 0,952);
  - 13 ditolak motion gate (gerak saat tidur);
  - 17 tidak dinilai karena celah sampel;
  - 2 batch dijeda untuk ECG.
- 0 episode, 0 permintaan ECG.

**Temuan untuk ditindaklanjuti:**
1. **Celah sampel periodik.** Setiap 6–7 batch (sekitar 3,3 menit) ada batch dengan `flags=3` (celah PPG+ACC) yang berisi sekitar 725 dari 750 sampel, jadi kurang lebih 1 dtk hilang. Karena `FLAG_ACC_GAP` membuat window tidak bersih, 14% window terbuang. Usulan: toleransi celah pendek (misalnya ≥ 95% sampel).
2. **Latensi kirim saat layar mati.** Rata-rata 230 dtk dan maksimal 761 dtk (12,7 menit), karena batch dikirim berkelompok. Akibatnya permintaan ECG bisa terlambat beberapa menit dari kejadian.
3. HP belum mengirim notifikasi hasil ECG, dan layar ECG di jam belum tentu terbuka otomatis (dicatat saat menyusun alur pakai).

## 2026-12-24 — Backup rekaman tidur + window bercelah pendek tetap dinilai

**Backup:** `~/Arythma-backup/2026-12-24_phone-A23_tidur/` (di luar iCloud, 11/11 checksum OK). Isinya semua data di HP: 5 sesi, 372 batch, 2 ECG.
- Rekaman tidur lengkap: 327 batch (04:45:50–07:29:20), tanpa seq hilang.
- Dari 325 window: 254 bersih dan reguler (HR 60–93), 26 ditolak gerak, 45 tidak dinilai karena celah. 0 episode.

**Task:** temuan 1 dari entri Tahap 3 (celah sampel periodik). Lihat ADR-025.

**File:**
- `shared/.../SensorBatch.kt`: `ppgGapIndex` dan `FLAG_GAPS_INDEXED`.
- `wear/.../BatchAssembler.kt`: `gapIndices`.
- `mobile/.../PpgPeaks.kt`: `segments` dan `ppiAndSqi`.
- `mobile/.../BatchAnalyzer.kt`: `MIN_COVERAGE`.
- `ml/src/arythma_ml/ppg.py` dan `golden.py`, `ml/golden/ppg.json` (`gap_cases`).
- Tes: `test_ppg.py`, `PpgGoldenTest`, `BatchAnalyzerTest`, `BatchAssemblerTest`, `ProtocolRoundTripTest`, `RecordingEngineTest`.

**Verifikasi:**
- `pytest` lulus.
- Unit test shared, wear, dan mobile lulus.
- Cek celah buatan pada 243 window tidur nyata (lihat ADR-025).

**Tertunda:** perlu dicek di jam bahwa batch baru membawa `ppgGapIndex` dan window `flags=3` kini dinilai (pasang ulang app jam dan HP).

## 2026-12-24 — Latensi batch, notifikasi HP, layar ECG terbuka sendiri

**1. Latensi kirim saat layar mati** (ADR-026)
- Batch di rekaman tidur tiba berkelompok, dan dua di antaranya tertahan ±725 dtk, yaitu batas paksa 12 menit.
- Penyebabnya: `BatchAssembler` menunggu stream HR, yang saat layar mati dikirim platform per ~10 menit.
- Perbaikan: HR kini hanya ditunggu 5 dtk waktu-data. HR yang terlambat dibuang (IBI Samsung tidak dipakai).
- File: `wear/.../BatchAssembler.kt`, `BatchAssemblerTest`, `RecordingEngineTest` (data dikirim per detik bergantian, seperti di jam).

**2. Notifikasi di HP** (`mobile/.../notify/`)
- **Saat episode meminta ECG:** "Irama tidak teratur terlihat berulang", berisi cara merekam. Kalau jam tidak terjangkau, teksnya menyuruh membuka Arythma di jam. Ketuk → detail kejadian.
- **10 menit tanpa ECG:** "ECG belum direkam". Notifikasi ini menggantikan notifikasi permintaan untuk kejadian yang sama.
- **Hasil ECG siap:** judul per kelas (normal / pola AF / irama lain / berderau). Tiap teks menyebut "bukan diagnosis"; untuk AF dan irama lain: "tunjukkan rekaman ini ke dokter". Ketuk → viewer ECG.
- Izin `POST_NOTIFICATIONS` diminta sekali setelah onboarding. Channel: "Pengingat ECG & hasil skrining" (prioritas tinggi).
- File: `Alert.kt`, `AlertNotifier.kt`, `AnalysisPipeline.kt`, `MainActivity.kt` (extra route + `onNewIntent`), `AppRoot.kt`, `AndroidManifest.xml`, `strings.xml`, `ic_stat_pulse.xml`, `AlertTest`.

**3. Layar ECG di jam terbuka sendiri** (11.7 sebagian)
- `EcgActivity` kini `showWhenLocked` dan `turnScreenOn`, supaya full-screen intent bisa menyalakan layar dan membuka layar ECG.
- Di Android 14+, full-screen intent hanya otomatis untuk app telepon/alarm.
  - Jam mencatat `full-screen allowed=` di log setiap ada permintaan ECG.
  - Kalau belum diizinkan, layar utama app jam menampilkan tombol "Izinkan layar ECG terbuka sendiri", yang membuka pengaturan izinnya. Tombol hanya muncul bila jam punya layar pengaturan itu.
- File: `FullScreenAccess.kt`, `WatchNotifications.kt`, `MainActivity.kt`, `SensorDebugScreen.kt`, `AndroidManifest.xml`, `strings.xml`.

**Verifikasi:**
- `./gradlew assembleDebug test spotlessCheck lint` lulus, lint mobile dan wear 0 isu.
- `pytest` lulus.

**Tertunda [DEVICE]:** pasang ulang app jam dan HP, lalu cek:
- latensi batch saat layar mati;
- window `flags=3` kini dinilai;
- notifikasi HP muncul (tombol "Rekam ECG sekarang" memicu permintaan, tapi notifikasi permintaan hanya muncul dari episode; hasil ECG bisa dites dengan merekam ECG manual);
- layar ECG di jam terbuka sendiri saat layar mati.

## 2026-12-24 — Cek di device: layar ECG terbuka sendiri + notifikasi hasil ECG

Dicek setelah app jam (Watch6, Android 13 / API 33) dan app HP dipasang ulang.
- **Izin full-screen intent di jam:** `USE_FULL_SCREEN_INTENT granted=true` (otomatis di API 33). Jadi tombol izin tidak tampil.
- **Alur ECG di jam:**
  - 09:09:43.098: jam menerima `request_ecg` dari tombol "Rekam ECG sekarang" di HP.
  - 09:09:43.231: `EcgActivity` dibuka oleh sistem lewat full-screen intent, tanpa diketuk; tampil 398 ms kemudian.
  - ECG terekam 15.000 sampel dengan 1 restart (jari sempat lepas).
- **Hasil di HP:**
  - ECG diterima 09:10:29 dan dibaca model NORMAL (N 0,95) dalam 200 ms.
  - Notifikasi `ecg-47391df9…` terpasang di channel `arythma_alerts`.
  - Ketukan notifikasi 09:10:45 membuka `MainActivity` dengan extra route (`BAL_ALLOW_PENDING_INTENT`).
  - User mengonfirmasi bahwa ketukan langsung membuka grafik ECG rekaman itu.
- **Belum terlihat di device:**
  - notifikasi "irama tidak teratur berulang", karena hanya dipicu episode;
  - latensi batch saat layar mati dan window `flags=3`, karena perlu rekaman panjang dengan app jam baru.
- **Catatan:** setelah ECG, log jam menulis `ecg: dropped 10 samples, collector too slow`. Hitungan 15.000 sampel tetap lengkap, jadi kemungkinan sampel itu datang setelah tracker berhenti.

## 2026-12-24 — Mode replay dataset (ADR-027)

**Task:** catatan demo Tahap 10 (mode replay), atas permintaan user.

**File:**
- `ml/scripts/make_replay.py` (baru).
- `mobile/.../replay/ReplayFile.kt`, `Replayer.kt` (baru).
- `data/db/Daos.kt` (`setNote` dan query hapus untuk ID `replay-`).
- `debug/DebugViewModel.kt`, `DebugScreen.kt` (kartu "Replay dataset"), `ui/AppRoot.kt`, `strings.xml`.
- Tes: `ReplayFileTest`.

**Cara pakai:**
1. `cd ml && PYTHONPATH=src .venv/bin/python scripts/make_replay.py`. Skrip mencetak perintah `adb` untuk mengirim file ke HP.
2. Di HP: Pengaturan → Debug → kartu "Replay dataset". Hentikan rekaman di jam dulu.
   - **Putar `ppg_af.json`:** 20 batch dalam 20 dtk. Setelah 4 window tidak teratur, episode terbuka, jam diminta merekam ECG, dan notifikasi HP muncul.
   - **Putar `ecg_af.json`:** dilakukan dalam 10 menit setelah permintaan. Model membaca pola AF, episode menjadi `CONFIRMED_AF`, dan notifikasi hasil muncul.
   - **Putar `ppg_sinus.json`:** pembanding. Hasil yang diharapkan: tidak ada episode.
3. Setelah selesai: "Hapus data replay".

**Verifikasi:**
- `./gradlew assembleDebug test spotlessCheck lint` lulus (lint 0 isu), `pytest` lulus.
- Hasil yang diharapkan dari skrip: `ppg_af` 20/20 window tidak teratur, `ppg_sinus` 0/20. Model TFLite: `ecg_af` A 0,991, `ecg_normal` N 0,869.
- File sudah dikirim ke HP A23.

**Tertunda [DEVICE]:** jalankan alur di atas di HP dan cek notifikasi, permintaan ECG ke jam, serta status episode.

## 2026-12-24 — Replay dicoba di device; perbaikan getar dan logika ECG kejadian

**Hasil replay (HP A23 + Watch6):**
- `ppg_af.json` 09:35:15: 20/20 window IRREGULAR. Kejadian 1 terbuka, dan permintaan ECG terkirim 4 dtk kemudian.
- Di jam, `EcgActivity` terbuka otomatis 0,08 dtk setelah perintah diterima, tetapi tanpa getar (lihat ADR-028).
- ECG asli user dibaca NOISY 0,98. Amplitudo setelah filter sekitar 12, padahal rekaman bagus pagi tadi sekitar 0,8, jadi memang berderau.
- `ecg_af.json` dibaca AF 0,99. Namun kejadian sudah ditutup INCONCLUSIVE oleh ECG berderau sebelumnya.

**Perbaikan (ADR-028):**
- `EpisodeEngine`: batas tunggu dihitung dari waktu kirim, dan ECG NOISY tidak menutup kejadian. `AnalysisPipeline` mengirim jam HP.
- `WatchNotifications`: jam bergetar sendiri saat menerima permintaan ECG. Ditambah izin `VIBRATE`.
- Tes: `EpisodeEngineTest` (4 tes baru, tes NOISY diubah).

**Verifikasi:** `./gradlew assembleDebug test spotlessCheck lint` lulus (lint 0 isu). App jam dan HP sudah dipasang ulang.

**Tertunda [DEVICE]:** ulangi replay `ppg_af.json` (hapus data replay dulu) dan cek:
- jam bergetar;
- ECG berderau tidak menutup kejadian;
- `ecg_af.json` membuat kejadian berstatus CONFIRMED_AF.

## 2026-12-24 — Dataset AF pergelangan Kaunas dan uji luar aturan PPI (ADR-029)

**Yang dikerjakan:**
- Mencari dataset PPG pergelangan berlabel AF yang terbuka. Yang dipakai: Zenodo 10.5281/zenodo.23921320 (CC BY-NC-SA 4.0). Pulsewatch tidak publik, DeepBeat dibatasi lewat Synapse, dan PhysioNet "wrist" serta GalaxyPPG tidak berisi AF.
- Mengunduh 70 file (57 GB) ke `ml/data/kaunas_af_wrist/raw/`. Semuanya cocok dengan MD5 Zenodo.
- Pembaca dataset, pelabelan window 30 dtk dari anotasi AF per denyut, dan evaluasi aturan PPI, motion gate, serta 4 dari 5 tanpa mengubah ambang.

**File berubah:** `ml/src/arythma_ml/datasets/kaunas_af_wrist.py`, `ml/scripts/kaunas_windows.py`, `ml/scripts/eval_kaunas.py`, `ml/tests/test_kaunas_af_wrist.py`, `ml/reports/ppi_rule_kaunas.json`, `docs/DECISIONS.md` (ADR-006, ADR-029).

**Verifikasi:** `pytest` lulus (75 tes). `python scripts/kaunas_windows.py && python scripts/eval_kaunas.py` → 452.661 window dari 35 pasien. Sensitivitas window 0,991, spesifisitas 0,728. 22 dari 23 pasien AF mendapat permintaan ECG saat AF. Permintaan palsu 0,64 per jam non-AF.

**Tertunda:**
- Keputusan user/pembimbing: tetap memakai SQI 0,873, atau menyetel ulang dengan leave-one-subject-out pada data ini (batas 0,93 tampak menjanjikan: 0,27 palsu per jam, 23/23 pasien).
- SQI template yang merugikan AF bisa diganti dengan ukuran kualitas yang tidak bergantung pada bentuk denyut. Perlu keputusan dulu.

## 2026-12-24 — Setel ulang SQI dengan leave-one-subject-out di data Kaunas

**File berubah:** `ml/scripts/fit_sqi_kaunas.py`, `ml/reports/sqi_loso_kaunas.json`, `docs/DECISIONS.md` (ADR-029).

**Verifikasi:** `python scripts/fit_sqi_kaunas.py` → batas 0,94 (rentang fold 0,94–0,95). Pada pasien yang ditahan: alarm palsu 0,64 → 0,23 per jam, pasien AF terpicu 22/23 → 21/23, kejadian AF terpicu 96 → 71 dari 169.

**Tertunda:** —

## 2026-12-24 — SQI 0,94 diterapkan ke app

**Yang dikerjakan:** `write_thresholds.py` mengambil `minSqi` dari laporan LOSO Kaunas, lalu menulis ulang `ml/config/thresholds.json` dan `mobile/src/main/assets/models/thresholds.json` (identik). Skrip evaluasi Kaunas menghitung keputusan aturan dari fitur dengan aturan MIMIC, jadi laporannya tidak ikut berubah saat ambang app berubah.

**File berubah:** `ml/scripts/write_thresholds.py`, `ml/scripts/eval_kaunas.py`, `ml/scripts/fit_sqi_kaunas.py`, `ml/tests/test_thresholds_file.py`, `ml/config/thresholds.json`, `mobile/src/main/assets/models/thresholds.json`, `ml/reports/*_kaunas.json`, `docs/DECISIONS.md`.

**Verifikasi:** `pytest` lulus (75). `./gradlew assembleDebug test spotlessCheck lint` exit 0. Keputusan aturan hasil hitung ulang identik dengan kolom `call` (452.661 window). Di rekaman tidur Watch6, 273 dari 274 window bersih tetap dinilai. File replay tidak berubah.

**Tertunda:** pasang build baru di HP (`./gradlew :mobile:installDebug`) dan cek alarm palsu di rekaman Watch berikutnya.

## 2026-12-24 — Replay ulang di device setelah ADR-028 (kriteria demo Tahap 10)

**Hasil (Watch6 + A23, 15:25):**
- Replay `ppg_af` membuat kejadian, dan permintaan ECG terkirim 4 dtk setelah replay mulai.
- Jam bergetar 3 × 500 ms (usage ALARM, 2 dtk penuh di riwayat vibrator) dan membuka layar ECG. User mengonfirmasi getarnya terasa.
- ECG user masuk 2,5 menit setelah permintaan, NORMAL 0,97. Kejadian menjadi NOT_AF, dan notifikasi kejadian serta hasil ECG muncul di HP.
- Replay `ecg_af` dibaca AF 0,99. Karena kejadian sudah tertutup, ECG ini tersimpan tanpa kejadian.

**Catatan:**
- Cabang ECG NOISY belum teruji di device. Jam mengulang perekaman setiap jari lepas (3 kali di tes ini), jadi ECG yang sampai ke HP sudah utuh.
- `scale: 0.00` di `dumpsys vibrator_manager` muncul di semua getaran jam, termasuk getaran sistem. Itu format log Samsung, bukan getaran yang diredam.

**Status:** kriteria [DEVICE ✓] Tahap 10 dicentang. 11.7 tetap "sebagian" karena Tile belum ada.

## 2026-12-25 — Tes pemakaian biasa dengan SQI 0,94 (Watch6 + A23, 24 Des 15:30–17:25)

**Hasil (dari database HP; logcat sudah kosong):**
- Durasi hanya 1,9 jam. Batch terakhir masuk 17:24:56, lalu jam mati.
- Pengiriman: 230 batch, seq 0–229 lengkap, tidak ada jeda > 30 dtk. Latensi dari akhir window sampai diterima HP: median 11,6 dtk, p99 40 dtk, maksimum 60 dtk.
- Gerak: siang hari aktif, median `mag_std` 1,09 m/s². Akibatnya 189 dari 230 window ditolak motion gate.
- 41 window bersih:
  - 18 REGULAR (HR 82–108), 1 IRREGULAR (15:33, SQI 0,945, pNN50 0,62), 22 INSUFFICIENT.
  - Dari 22 itu, 16 punya SQI 0,873–0,94, jadi akan dinilai dengan ambang lama.
  - SQI window bersih siang hari: median 0,939, persentil 5 = 0,832. Saat tidur 24 Des medianya 0,995.
- Tidak ada kejadian dan tidak ada permintaan ECG.
- IBI Samsung kosong di 180 batch (layar mati, ADR-021). Tidak berpengaruh karena PPI dihitung dari PPG (ADR-022).

**Catatan:** dengan SQI 0,94, siang hari yang aktif hanya sedikit window yang dinilai (19 dari 230). Perlu rekaman lebih panjang, termasuk tidur, untuk menilai cakupan dan alarm palsu. Konsumsi baterai jam juga perlu dicatat (Tahap 13).

