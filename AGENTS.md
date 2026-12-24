# AGENTS.md — Arythma

Panduan untuk AI coding agent (Claude Code, dll.) yang bekerja di repo ini.
Baca file ini sampai habis sebelum mengubah kode apa pun. Langkah kerja per tahap ada di `DEVELOPMENT-GUIDES.md`.

---

## 1. Tentang proyek

**Arythma**: Pengembangan dan Evaluasi Model Machine Learning Berbasis Data Atrial Fibrilasi pada Smartwatch sebagai Upaya Mendukung Pencegahan Stroke Berulang (proposal penelitian ISPO).

- **Tujuan:** mendeteksi **atrial fibrillation (AF)** pada penyintas stroke memakai Samsung Galaxy Watch4. AF adalah faktor risiko utama stroke berulang.
- **Bukan tujuan:** mendeteksi stroke akut. Aplikasi ini adalah **alat skrining penelitian**, bukan alat diagnosis. Jangan menulis teks UI, nama fungsi, atau dokumentasi yang mengklaim aplikasi "mendiagnosis" atau "mendeteksi stroke".
- **Inovasi utama:** pemakaian **accelerometer** untuk (a) memfilter window PPG yang tercemar gerakan (*motion gate*), (b) fusi PPG + accelerometer dalam model, dan (c) konteks aktivitas (diam/jalan/tidur) tiap episode.

### Alur sistem (two-stage)

```
[Watch4] PPG 25 Hz + ACC 25 Hz (continuous) ──Data Layer──► [HP]
[HP]  motion gate → model PPG (DeepBeat, LiteRT) → curiga AF berulang?
        └─ ya → notifikasi ke jam: "Rekam ECG"
[Watch4] ECG 500 Hz, 30 detik, on-demand (jari di tombol atas) ──► [HP]
[HP]  model ECG (CNN CinC 2017, LiteRT) → simpan episode → dashboard, riwayat, PDF
```

---

## 2. Hardware & batasan platform (WAJIB dipahami)

- **Device:** Samsung Galaxy Watch4 / Watch4 Classic (Wear OS Powered by Samsung) + HP Android, di-pair lewat app Galaxy Wearable.
- **Samsung Health Sensor SDK** (`samsung-health-sensor-api.aar`):
  - Hanya berjalan di **jam** (Galaxy Watch4 ke atas). **Tidak** berjalan di HP dan **tidak** di emulator.
  - Hanya berjalan kalau **Health Sensor Service Developer Mode** aktif di jam (atau app sudah terdaftar sebagai partner Samsung). Tanpa itu SDK memberi `SDK_POLICY_ERROR`.
  - File `.aar` di-download manual oleh developer dari developer.samsung.com dan ditaruh di `wear/libs/`. Agent **tidak** boleh mencoba men-download-nya atau membuat file `.aar` tiruan.
- **Spesifikasi tracker** (sumber: halaman Data Specifications Samsung Health Sensor SDK):

| Tracker | Mode | Rate | Catatan |
|---|---|---|---|
| `ACCELEROMETER_CONTINUOUS` | continuous, raw | 25 Hz | x, y, z. **Cek satuan/skala di API reference, jangan asumsikan m/s².** |
| `PPG_CONTINUOUS` | continuous, raw | 25 Hz | green / IR / red; kita pakai **green** |
| `HEART_RATE_CONTINUOUS` | continuous, processed | 1 Hz | berisi IBI (inter-beat interval) |
| `ECG_ON_DEMAND` | on-demand, raw | 500 Hz | foreground saja, ±30 detik, satu tracker on-demand dalam satu waktu; tracker continuous bisa invalid selama ECG berjalan → **pause tracker continuous saat ECG** |

- Data SDK berlabel **fitness & wellness**, bukan untuk diagnosis. Tampilkan disclaimer di app.
- **Jangan mengarang API SDK.** Nama kelas yang sudah diketahui: `HealthTrackingService`, `ConnectionListener`, `HealthTracker`, `HealthTrackerType`, `HealthTracker.TrackerEventListener`, `DataPoint`, `ValueKey`, `PpgType`. Untuk signature method, key data, permission, dan isi `AndroidManifest.xml`, **ikuti sample app dan API reference yang ikut di dalam paket SDK** (simpan salinannya di `docs/vendor/samsung-health-sensor-sdk/`). Kalau ragu, tanya ke user, jangan menebak.

---

## 3. Tech stack

| Bagian | Stack |
|---|---|
| App jam (`wear/`) | Kotlin, Compose for Wear OS, Samsung Health Sensor SDK, Foreground Service (`foregroundServiceType="health"`) + Ongoing Activity, Coroutines/Flow, Wearable Data Layer (`play-services-wearable`) |
| App HP (`mobile/`) | Kotlin, Jetpack Compose + Material 3, MVVM, Hilt, Room, DataStore, WorkManager, `WearableListenerService`, **LiteRT** (TensorFlow Lite), Vico (grafik), `PdfDocument` |
| Shared (`shared/`) | Kotlin JVM/Android library: data class pesan, konstanta sinyal, `kotlinx.serialization` (format ProtoBuf) |
| ML (`ml/`) | Python 3.11, TensorFlow/Keras (+ `tf_keras` untuk model `.h5` lama), NumPy, SciPy, pandas, wfdb, NeuroKit2, scikit-learn, matplotlib, pytest |
| Build | Gradle Kotlin DSL + version catalog (`gradle/libs.versions.toml`), JDK 17 |
| Backend | **Tidak ada.** Semua data lokal di HP. Jangan menambah network call, analytics, atau crash reporter yang mengirim data keluar. |

- `minSdk` wear = 30 (Wear OS 3). `minSdk` mobile = 26.
- `applicationId` module `mobile` dan `wear` **harus sama** (Data Layer mensyaratkan package name + signing key sama). Lihat `shared/.../AppIds.kt`.

---

## 4. Struktur repo

```
arythma/
├── AGENTS.md                  ← file ini
├── CLAUDE.md                  ← mengimpor AGENTS.md untuk Claude Code
├── DEVELOPMENT-GUIDES.md      ← langkah per tahap + checklist
├── docs/
│   ├── PROGRESS.md            ← log progres (agent menambah entri tiap selesai task)
│   ├── DECISIONS.md           ← catatan keputusan teknis (ADR singkat)
│   └── vendor/                ← dokumentasi & sample SDK (salinan lokal)
├── gradle/libs.versions.toml
├── shared/                    ← protokol pesan, SignalConfig, util murni (tanpa Android API bila bisa)
├── wear/                      ← app Galaxy Watch4
│   └── libs/samsung-health-sensor-api.aar   (di-.gitignore? lihat §8)
├── mobile/                    ← app HP
│   └── src/main/assets/models/              ← *.tflite + *.json metadata
└── ml/
    ├── requirements.txt
    ├── config/signal_config.json            ← cermin dari SignalConfig.kt
    ├── src/arythma_ml/                      ← kode Python yang bisa di-import & dites
    ├── notebooks/                           ← eksplorasi saja; logika final pindah ke src/
    ├── scripts/                             ← train_*.py, export_*.py, make_golden.py
    ├── tests/
    ├── data/        (di-.gitignore)
    ├── models/      (di-.gitignore kecuali *.tflite final kecil)
    └── golden/                              ← sampel input/output untuk tes paritas Kotlin↔Python
```

---

## 5. Perintah

```bash
# Android (dari root repo)
./gradlew assembleDebug                 # build semua module
./gradlew :wear:installDebug            # install ke jam (jam harus sudah `adb connect`)
./gradlew :mobile:installDebug          # install ke HP
./gradlew test                          # unit test JVM (wajib lulus sebelum task dianggap selesai)
./gradlew lint                          # Android lint
./gradlew spotlessCheck                 # format ktlint (spotlessApply untuk memperbaiki)
adb devices                             # cek device yang terhubung
adb -s <serial> logcat -s Arythma:*     # log app (semua Log tag diawali "Arythma")

# ML
cd ml && python -m venv .venv && source .venv/bin/activate
pip install -r requirements.txt
pytest -q
python scripts/make_golden.py           # regenerasi file golden untuk tes paritas
```

Agent boleh menjalankan `assembleDebug`, `test`, `lint`, `spotless*`, dan `pytest` kapan saja. Perintah `installDebug` dan `adb` hanya dijalankan kalau `adb devices` menunjukkan device; kalau tidak ada, minta user yang menjalankan.

---

## 6. Kontrak data (jangan diubah tanpa update kedua sisi)

### 6.1 Konstanta sinyal — satu sumber kebenaran
`shared/src/main/kotlin/.../SignalConfig.kt` **dan** `ml/config/signal_config.json` harus selalu identik:

| Konstanta | Nilai |
|---|---|
| `PPG_HZ` | 25 |
| `ACC_HZ` | 25 |
| `ECG_HZ` | 500 |
| `DEEPBEAT_HZ` | 32 |
| `DEEPBEAT_WINDOW_S` | 25 (→ 800 sampel) |
| `CINC_ECG_HZ` | 300 |
| `ECG_WINDOW_S` | 30 |

Ada unit test di kedua sisi yang membandingkan nilai ini. Kalau mengubah satu, ubah keduanya dan jalankan semua tes.

### 6.2 Protokol Data Layer
Semua path & payload didefinisikan di `shared/` dan diserialisasi dengan `kotlinx.serialization` ProtoBuf.

| Path | Arah | Isi |
|---|---|---|
| `/arythma/v1/batch` | jam → HP (`ChannelClient`) | `SensorBatch { seq, sessionId, startEpochMs, ppgGreen: IntArray/FloatArray, acc: x,y,z arrays, ibiMs: IntArray, flags, ppgGapIndex }` |
| `/arythma/v1/ecg` | jam → HP (`ChannelClient`) | `EcgRecording { id, startEpochMs, sampleHz, samples, leadOffFlags }` |
| `/arythma/v1/cmd/start` · `/stop` | HP → jam (`MessageClient`) | mulai/berhenti monitoring + skema (continuous/interval) |
| `/arythma/v1/cmd/request_ecg` | HP → jam (`MessageClient`) | minta user merekam ECG (jam bergetar + buka layar ECG) |
| `/arythma/v1/status` | jam → HP (`MessageClient`) | baterai jam, state service, error SDK |

Aturan: versi di path (`v1`). Field baru boleh ditambah (opsional); field lama tidak boleh dihapus/diubah artinya dalam versi yang sama.

### 6.3 Paritas preprocessing Kotlin ↔ Python
Model dilatih dengan preprocessing Python. Kotlin harus menghasilkan angka yang sama.
- Setiap fungsi preprocessing (resample, bandpass, normalisasi, windowing, fitur motion gate) punya pasangan di `ml/src/arythma_ml/preprocess.py` dan `mobile/.../signal/`.
- `ml/scripts/make_golden.py` menyimpan pasangan input/output ke `ml/golden/*.json`; tes JUnit membaca file itu dan mengecek selisih maksimum ≤ `1e-4` (relatif ke rentang sinyal).
- Model `.tflite` selalu ditemani `<model>.json` berisi: sampling rate, panjang window, mean/std normalisasi, urutan kelas, versi dataset, tanggal export, hash file.

---

## 7. Konvensi kode

- **Kotlin:** ikuti Kotlin coding conventions + ktlint (via Spotless). Compose: state hoisting, ViewModel tidak memegang `Context` Activity.
- **Package:** `com.arythma.<module>.<fitur>` (contoh `com.arythma.wear.sensor`, `com.arythma.mobile.inference`). Ganti `com.arythma` hanya di Tahap 1 sebelum commit pertama — setelah itu jangan diubah (package name dipakai untuk registrasi partner Samsung).
- **Logging:** pakai satu helper `ArLog` dengan tag berawalan `Arythma`. Jangan log nilai sinyal mentah dalam jumlah besar di release build.
- **Coroutines:** jangan `GlobalScope`. Service memakai `lifecycleScope`/scope milik service; cancel di `onDestroy`.
- **Sensor & baterai:** setiap tracker yang di-`setEventListener` wajib di-`unsetEventListener` saat berhenti. Jangan menahan wakelock tanpa batas waktu.
- **Python:** logika final di `ml/src/arythma_ml/` dengan type hints; notebook hanya untuk eksplorasi. Seed acak tetap (`42`). Split data **per pasien/subjek**, tidak pernah per window.
- **Commit:** Conventional Commits (`feat(wear): ...`, `fix(mobile): ...`, `ml: ...`, `docs: ...`). Satu commit = satu perubahan logis.

---

## 8. Data, model, dan privasi

- Jangan commit dataset (`ml/data/`), checkpoint besar, atau data rekaman manusia. Pastikan ada di `.gitignore`.
- `.aar` SDK Samsung: tanyakan ke user apakah repo publik. Kalau publik, `.aar` di-.gitignore dan cara mendapatkannya ditulis di README.
- Lisensi: DeepBeat (GPL-3.0, data via Synapse dengan perjanjian non-komersial), PhysioNet CinC 2017 (open access, wajib sitasi). Catat sumber & lisensi setiap aset di `docs/DECISIONS.md`.
- Data subjek penelitian (Tahap validasi) bersifat sensitif: tidak boleh di-commit, tidak boleh dikirim ke layanan luar, export CSV hanya atas aksi user.

---

## 9. Cara agent bekerja di repo ini

1. **Satu task kecil dalam satu waktu.** Ambil task berikutnya yang belum dicentang di `DEVELOPMENT-GUIDES.md` (kecuali user menyebut task lain).
2. **Baca dulu:** bagian tahap terkait di `DEVELOPMENT-GUIDES.md`, file yang akan diubah, dan (untuk kode SDK) sample/API reference di `docs/vendor/`.
3. **Rencanakan singkat**, lalu implementasi. Jangan mengerjakan tahap berikutnya "sekalian".
4. **Verifikasi:** `./gradlew assembleDebug test` (dan `pytest` untuk ML) harus lulus.
5. **Tugas [HUMAN]** (install SDK, developer mode, pairing, tes di jam/HP fisik, akun dataset, etik): jangan dikerjakan atau dianggap selesai. Tulis instruksi jelas untuk user dan berhenti menunggu konfirmasi.
6. **Jangan mencentang** kriteria yang butuh device fisik sebelum user mengonfirmasi hasil di device.
7. **Setelah selesai:** centang task di `DEVELOPMENT-GUIDES.md`, tambahkan entri di `docs/PROGRESS.md` (tanggal, task, file yang berubah, cara verifikasi, hal yang tertunda), dan catat keputusan penting di `docs/DECISIONS.md`.
8. **Kalau ragu** soal API SDK, perilaku device, atau keputusan riset (threshold, metrik, label): tanya user. Jangan mengarang angka hasil evaluasi.

### Definition of Done (setiap task)
- [ ] Build & test lulus
- [ ] Tidak ada TODO tanpa nomor task/issue
- [ ] Kontrak data (§6) tidak berubah, atau kedua sisi sudah di-update + tes paritas lulus
- [ ] `DEVELOPMENT-GUIDES.md` dicentang dan `docs/PROGRESS.md` diperbarui
- [ ] Teks UI baru tidak mengklaim diagnosis
