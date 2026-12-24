# DECISIONS.md — Arythma

Catatan keputusan teknis (ADR singkat). Entri terbaru di bawah.

---

## ADR-001 — Lokasi Android SDK memakai `~/Android/sdk` (2026-12-14)

**Konteks:** `DEVELOPMENT-GUIDES.md` 0A.4 menyarankan `ANDROID_HOME=$HOME/Library/Android/sdk`. Di Mac ini `~/.zshrc` sudah mengekspor `ANDROID_HOME=$HOME/Android/sdk`, dan hanya SDK itu yang punya `cmdline-tools/latest`. Ada juga SDK kedua di `~/Library/Android/sdk` (bawaan Android Studio, tanpa cmdline-tools).

**Keputusan:** pakai SDK yang sudah ada di `~/Android/sdk`. Blok `# >>> arythma >>>` di `~/.zshrc` hanya menambah `cmdline-tools/latest/bin` dan CLI VS Code ke `PATH`; `JAVA_HOME`/`ANDROID_HOME` yang sudah ada tidak diubah. Lisensi SDK sudah pernah diterima user sebelumnya (`licenses/android-sdk-license`), jadi 0A.5 tidak dijalankan ulang.

**Konsekuensi:** Android Studio sebaiknya diarahkan ke `~/Android/sdk` (Settings → Languages & Frameworks → Android SDK) supaya tidak ada dua SDK yang berbeda isi.

## ADR-002 — Versi SDK terpasang (2026-12-14)

Terpasang di `~/Android/sdk` (dari `sdkmanager --list_installed`):

| Paket | Versi |
|---|---|
| platforms | android-34, android-35, android-36 |
| build-tools | 33.0.1, 34.0.0, 35.0.0, 36.0.0 |
| platform-tools | 35.0.2 |
| JDK | OpenJDK 17.0.14 (Homebrew `openjdk@17`) |
| Python | 3.11.18 (Homebrew `python@3.11`) |

Kandidat `compileSdk` untuk Tahap 1: **36** (platform tertinggi yang terpasang). Final ditetapkan di Tahap 1 sesuai versi AGP yang dipakai.

## ADR-003 — Package name & repo publik (2026-12-14)

**Keputusan:** `applicationId`/package root = `com.arythma` (default, dikonfirmasi user). Repo GitHub **publik**.

**Konsekuensi:**
- `com.arythma` tidak boleh diganti setelah commit pertama (dipakai untuk registrasi partner Samsung).
- `*.aar` dan `docs/vendor/samsung-health-sensor-sdk/` di-`.gitignore` karena SDK Samsung berlisensi; cara mendapatkannya ditulis di README.
- Dataset (`ml/data/`), checkpoint `.h5`, keystore, dan export CSV rekaman juga di-`.gitignore`.

## ADR-004 — Versi build Tahap 1 (2026-12-14)

| Komponen | Versi |
|---|---|
| Gradle wrapper | 8.14.3 |
| Android Gradle Plugin | 8.11.0 |
| Kotlin | 2.1.20 (KSP 2.1.20-2.0.1) |
| Hilt | 2.56.2 (via KSP) |
| kotlinx.serialization | 1.8.1 (ProtoBuf) |
| Compose BOM | 2025.06.00 |
| Wear Compose | 1.4.1 (`compose-material`) |
| play-services-wearable | 19.0.0 |
| Spotless / ktlint | 7.0.4 / 1.5.0 (`android_studio` style) |

`compileSdk = 36`, `targetSdk = 36`; `minSdk` wear 30, mobile 26. Versi dipilih dari yang sudah ada di cache Gradle lokal (AGP 8.11, Kotlin 2.1.20, Gradle 8.14.3) supaya build pertama pasti resolvable. Upgrade boleh dilakukan nanti sebagai commit tersendiri.

## ADR-005 — Bentuk modul `shared` & protokol v1 (2026-12-14)

- `shared` adalah **Android library** (bukan JVM murni) supaya `ArLog` (`android.util.Log`) bisa dipakai bersama `wear` dan `mobile`. Konstanta dan kelas protokol tetap tidak memakai API Android.
- `ArLog` memakai **satu tag `Arythma`** dengan prefix `[scope]` di pesan, supaya `adb logcat -s Arythma:*` (AGENTS §5) menangkap semuanya. `d`/`v` hanya aktif bila `BuildConfig.DEBUG`.
- Semua field protokol memakai `@ProtoNumber` eksplisit (nomor tidak boleh dipakai ulang dalam v1); array memakai `@ProtoPacked`.
- **Tipe sementara, wajib dicek di task 2.8:** `ppgGreen`, `accX/Y/Z` = `IntArray` (asumsi nilai mentah ADC), `EcgRecording.samples` = `FloatArray`, `leadOffFlags` = `IntArray` per sampel. Belum ada data yang dipertukarkan, jadi tipe ini masih boleh diubah di Tahap 2 tanpa melanggar aturan versi; setelah Tahap 4 berjalan, perubahan butuh path `v2`.
- `SignalConfigTest` membaca `ml/config/signal_config.json` dan membandingkan semua kunci dengan `SignalConfig.asMap()`.

## ADR-006 — Sumber data & lisensi (2026-12-14)

| Aset | Lisensi / syarat | Dipakai di |
|---|---|---|
| PhysioNet/CinC Challenge 2017 | Open access (ODC-By), wajib sitasi | Tahap 7, 9 |
| DeepBeat (`AshleyLab/deepbeat`, `deepbeat.h5`) | GPL-3.0 (kode); data Synapse syn21985690 non-komersial | Tahap 8 (dibatalkan, ADR-023) |
| MIMIC PERform AF v2.0 (Zenodo 10.5281/zenodo.15906524) | ODbL, wajib sitasi (Charlton dkk.) | Tahap 7.6 (aturan irama + SQI, ADR-024) |
| PPG-DaLiA (UCI 495) | CC BY 4.0, wajib sitasi (Reiss dkk. 2019) | Tahap 7.3 (motion gate, ADR-024), 12 |
| Kaunas wrist PPG AF (Zenodo 10.5281/zenodo.23921320, Bacevičius dkk., Vilnius University / KTU) | CC BY-NC-SA 4.0: non-komersial, wajib sitasi, turunan yang dibagikan memakai lisensi yang sama | Uji luar aturan PPI (ADR-029) |
| Samsung Health Sensor SDK | Lisensi Samsung, tidak didistribusikan di repo | `wear/` |

**Belum diputuskan:** lisensi repo ini. Repo sudah publik tanpa file `LICENSE`. Kalau kode/bobot turunan DeepBeat (GPL-3.0) masuk ke repo, lisensi repo perlu kompatibel dengan GPL-3.0.

## ADR-007 — Environment ML (2026-12-14)

- Python 3.11 (`ml/.venv`), paket `arythma_ml` di `ml/src/` di-install editable lewat `-e .` di `requirements.txt`.
- TensorFlow `~=2.18.0` + `tf_keras ~=2.18.0` (untuk memuat `deepbeat.h5` format Keras 2). TF 2.18 mensyaratkan NumPy < 2.1, jadi NumPy dikunci `<2.1` (terpasang 2.0.2).
- **SciPy dikunci `>=1.16.3,<1.17`**: wheel SciPy 1.15.3 gagal di-`dlopen` di macOS 27 (`section '__DATA/__thread_bss' has a zero-fill section type, but offset field is not zero`). 1.16.3 berjalan normal.
- Terpasang (diverifikasi import): TF 2.18.1, tf_keras 2.18.0, NumPy 2.0.2, SciPy 1.16.3, scikit-learn 1.6.1, pandas 2.3.3, NeuroKit2 0.2.13, wfdb 4.3.1.
- `tests/test_signal_config.py` membaca `SignalConfig.kt` dan membandingkan semua `const val` berangka dengan `signal_config.json` (pasangan dari `SignalConfigTest` di Kotlin).

## ADR-008 — Samsung Health Sensor SDK 1.4.1 (2026-12-14)

**Sumber:** `~/Downloads/samsung-health-sensor-sdk-v1.4.1.zip`, di-extract ke `docs/vendor/samsung-health-sensor-sdk/1.4.1/` (di-`.gitignore`).

- `.aar`: `docs/vendor/samsung-health-sensor-sdk/1.4.1/libs/samsung-health-sensor-api-1.4.1.aar`. Namanya **berversi**, bukan `samsung-health-sensor-api.aar` seperti di AGENTS §2; di Tahap 2.1 file ini yang ditaruh di `wear/libs/`.
- Manifest `.aar`: `minSdkVersion 26`, `<queries>` untuk `com.sec.android.app.samsungapps` dan `com.samsung.android.service.health`. Tidak mendeklarasikan permission apa pun; permission diambil dari sample app di Tahap 2.2.
- **Zip tidak berisi sample app maupun API reference.** `docs/*.html` dan `sample-codes/*.html` hanya redirect ke developer.samsung.com. Sebagai referensi lokal, signature API publik diekstrak dengan `javap` ke `docs/vendor/samsung-health-sensor-sdk/api-signatures-1.4.1.txt`.

**Tipe data dari `.aar` (menjawab sebagian task 2.8 / ADR-005):**

| Tracker | ValueKey | Tipe |
|---|---|---|
| `ACCELEROMETER_CONTINUOUS` | `AccelerometerSet.ACCELEROMETER_X/Y/Z` | `Integer` |
| `PPG_CONTINUOUS` | `PpgSet.PPG_GREEN` (+ `GREEN_STATUS`, IR, RED) | `Integer` |
| `HEART_RATE_CONTINUOUS` | `HeartRateSet.HEART_RATE`, `IBI_LIST`, `IBI_STATUS_LIST`, `HEART_RATE_STATUS` | `Integer`, `List<Integer>` |
| `ECG_ON_DEMAND` | `EcgSet.ECG_MV` (+ `MAX/MIN_THRESHOLD_MV`) | `Float` (mV) |
| | `EcgSet.LEAD_OFF`, `SEQUENCE`, `PPG_GREEN` | `Integer` |

- Tipe `IntArray` (PPG, ACC, IBI) dan `FloatArray` (ECG) di protokol v1 **cocok**. Yang masih terbuka untuk 2.8: satuan/skala ACC (nilainya raw `Integer`, bukan m/s²) dan arti nilai `*_STATUS`.
- `GREEN_STATUS` dan `IBI_STATUS_LIST` belum ada di `SensorBatch`. Kalau dibutuhkan, tambahkan sebagai field opsional baru (nomor proto baru), sesuai aturan AGENTS §6.2.
- `DataPoint.getTimestamp(): long` tersedia per titik data.
- Error: `HealthTracker.TrackerError` = `PERMISSION_ERROR`, `SDK_POLICY_ERROR`; `HealthTrackerException` kode `PACKAGE_NOT_INSTALLED` (0), `OLD_PLATFORM_VERSION` (1), dengan `hasResolution()`/`resolve(Activity)`.
- Capability: `HealthTrackingService.getTrackingCapability().getSupportHealthTrackerTypes()` (dipakai task 2.5).

## ADR-009 — Akses sensor di jam (Tahap 2) (2026-12-14)

Sumber: sample `HRTracker` + `ECGMonitor` (SDK 1.4.1), API reference online (`HealthTrackingService`, `HealthTrackerType`, `ValueKey.*`), halaman *permission-request* dan *data-specifications* di developer.samsung.com. Kutipan di bawah verbatim dari API reference.

**Permission** (dipilih dari `Build.VERSION.SDK_INT`, mengikuti kode di API reference dan sample):

| Tracker | ≤ API 35 | ≥ API 36 |
|---|---|---|
| `PPG_CONTINUOUS` / `PPG_GREEN` | `BODY_SENSORS` | `READ_ADDITIONAL_HEALTH_DATA` (Samsung) |
| `HEART_RATE_CONTINUOUS` | `BODY_SENSORS` | `android.permission.health.READ_HEART_RATE` |
| `ACCELEROMETER_CONTINUOUS` | `ACTIVITY_RECOGNITION` | `ACTIVITY_RECOGNITION` |
| `ECG_ON_DEMAND` | `BODY_SENSORS` | `READ_ADDITIONAL_HEALTH_DATA` |

`ACTIVITY_RECOGNITION` tidak ada di kedua sample, tapi wajib menurut `HealthTrackerType.ACCELEROMETER_CONTINUOUS` ("Manifest.permission.ACTIVITY_RECOGNITION is required").

**Pembuatan tracker:** `PPG_CONTINUOUS` wajib lewat `getHealthTracker(type, Set<PpgType>)` ("For PPG_CONTINUOUS and PPG_ON_DEMAND, you need to set the PPG types"); contoh di Programming Guide yang memakai overload satu argumen sudah usang. `getHealthTracker` bisa melempar `IllegalArgumentException`, `UnsupportedOperationException`, `IllegalStateException`; ketiganya dibungkus `SensorException`.

**Fallback PPG:** Watch4 dengan firmware lama tidak melaporkan `PPG_CONTINUOUS` di capability, hanya `PPG_GREEN` ("Deprecated. Use PPG_CONTINUOUS instead… PPG Green data… 25 Hz", permission sama). `ConnectionState.Connected.ppgSource` memilih `CONTINUOUS` kalau ada, kalau tidak `LEGACY_GREEN` (key `ValueKey.PpgGreenSet`).

**Arti nilai (untuk 2.8 dan pipeline):**
- ACC: "This is a raw data value. You can convert it to m/s² with: `9.81 / (16383.75 / 4.0)) * value`" (kurung tidak seimbang di dokumen asli; dibaca sebagai `value * 9.81 / 4095.94`, ≈ 4096 unit per g). Data-specifications: "Accelerometer data doesn't include gravity." Keduanya **dicek di device** (2.8).
- PPG: `PpgSet.PPG_GREEN` = "PPG green LED's ADC value". `GREEN_STATUS` (continuous): `0` normal, `-1` sensor prioritas lebih tinggi (mis. BIA) aktif. `PpgGreenSet.STATUS` (legacy): `0` normal, `-999` sensor prioritas lebih tinggi, `500` STATUS tidak didukung (firmware terlalu lama).
- HR: `HEART_RATE_STATUS` `1` sukses, `0` awal/sensor lain aktif, `-2` gerakan, `-3` jam dilepas, `-8` sinyal lemah/bergerak, `-10` sinyal terlalu lemah/terlalu banyak gerak, `-999` sensor prioritas lebih tinggi. `IBI_STATUS_LIST`: `0` normal, `-1` error. IBI dalam ms, 0–4 nilai per titik HR.
- ECG: `LEAD_OFF` `0` = elektroda tersentuh, nilai lain = tidak tersentuh (sample memakai `5`, tapi dokumen bilang "any other value"). 5 atau 10 DataPoint per callback; `ECG_MV` dalam mV.

**Threading:** `setEventListener`/`unsetEventListener` dipanggil di main looper (kedua sample memakai `Handler(Looper.getMainLooper())`); dokumentasi tidak menyebut aturan thread. `callbackFlow` + `flowOn(Dispatchers.Main)`, listener di-unset di `awaitClose`.

**Laju sampel** dihitung dari timestamp `DataPoint`, bukan waktu tiba, karena saat layar mati platform mengirim data per batch ("tracking continuous heart rate normally gives 600 samples every 10 minutes").

**Jam uji (SM-R890, firmware `R890XXU1EVA8`):** Health Platform awalnya `1.1.00.09` (koneksi gagal, minimum `1.6.05.03`), lalu ter-update ke `1.6.05.03` → koneksi sukses. Capability: `ACCELEROMETER, ACCELEROMETER_CONTINUOUS, BIA, BIA_ON_DEMAND, ECG, ECG_ON_DEMAND, HEART_RATE, HEART_RATE_CONTINUOUS, PPG_GREEN, PPG_IR, PPG_RED, SPO2, SPO2_ON_DEMAND, SWEAT_LOSS` (tanpa `PPG_CONTINUOUS`).

## ADR-010 — `BatchAssembler` & field `ibiStatus` (2026-12-14)

- **Protokol v1 ditambah field opsional** `SensorBatch.ibiStatus` (`@ProtoNumber(10)`, sejajar dengan `ibiMs`): `0` normal, `-1` error (`IBI_STATUS_LIST` SDK). Tanpa ini HP tidak bisa membedakan IBI valid. Field lama tidak berubah (AGENTS §6.2). Status yang hilang diisi `-1`.
- **Window 30 s diselaraskan ke `originMs`** (waktu mulai sesi) **berdasarkan timestamp sampel**, bukan waktu tiba; `startEpochMs` = awal window. **Asumsi yang wajib dicek di 2.8:** `DataPoint.getTimestamp()` berupa epoch ms (sebanding dengan `System.currentTimeMillis()`). Sampel sebelum `originMs` atau untuk window yang sudah ditutup dibuang dan dihitung (`droppedSamples`).
- **Penutupan window:** setelah semua stream yang diharapkan punya sampel ≥ akhir window (watermark), atau dipaksa bila stream terbaru sudah 12 menit melewati akhir window (data layar-mati dikirim per batch oleh platform).
- **Flag gap per stream:** kosong, atau jarak antar-sampel / ke tepi window > 2× periode nominal (PPG/ACC 40 ms → 80 ms; HR 1 s → 2 s). Batch terakhir saat `flush()` memakai sampel terbaru sebagai batas akhir.
- **Window tanpa data dilewati tanpa memakai `seq`**, sehingga `seq` yang loncat di HP (4.4) selalu berarti batch hilang, bukan periode off di mode interval.

## ADR-011 — Preprocessing DeepBeat belum diketahui (2026-12-14)

Repo `AshleyLab/deepbeat` hanya berisi bobot `.h5`, `utils.py` (fungsi metrik), dan notebook evaluasi yang memuat `test.npz` yang **sudah** diproses (`signal`, `qa_label`, `rhythm`, `parameters` = timestamp/stream/ID). Tidak ada kode filter, resampling, atau normalisasi. Parameter `bandpass_ppg` dan normalisasi (task 6.4 / 8.2) harus diambil dari paper DeepBeat (Torres-Soto & Ashley, npj Digital Medicine 2020) atau dikonfirmasi ke penulis; jangan ditebak.

Dari notebook: model multitask `deepbeat.h5` mengeluarkan `(predictions_qa, predictions_r)`; kelas ritme `argmax` dengan indeks 1 = AF; kualitas "excellent" = indeks 2 pada output QA. Metrik dilaporkan sebagai rata-rata tertimbang per individu (TPR/TNR/FPR/FNR) plus PPV/NPV/F1 per episode.

- **Update (paper, PMC7481177, dibaca 2026-12-14):** "All signals were standardized to [0, 1] bounds and bandpass filtered and downsampled by a factor of 4" — data asli 128 Hz (kohort kardioversi) → 32 Hz. **Cutoff, orde, dan urutan filter tidak disebut**, begitu juga apakah min-max per window atau per rekaman. Window 25 s tanpa overlap untuk evaluasi, overlap untuk augmentasi training. Metrik paper dihitung pada window berkualitas "excellent"; split tanpa overlap partisipan. Kualitas: excellent / acceptable / noise.
- Akibatnya `preprocess.minmax01` tersedia, tetapi pipeline PPG final (cutoff bandpass) **ditunda** sampai bisa dicocokkan dengan data DeepBeat dari Synapse (statistik sinyal yang sudah diproses) atau dikonfirmasi pembimbing. Tidak ada parameter yang ditebak.

## ADR-012 — Perekaman di jam (Tahap 3) (2026-12-14)

- **`RecordingEngine`** (pure, dites dengan waktu virtual) menjalankan jadwal: periode on → buka 3 tracker continuous → `BatchAssembler` → `PendingStore`. Akhir periode on: **`flush()` tracker dulu, baru unset listener**, karena dokumen Samsung: "If a watch's display is off, Health Platform provides batched tracking data. flush() gives the collected data instantly." Penghentian flow memakai `close()` channel (bukan cancel) supaya sampel yang sudah diterima tetap diproses.
- **Interval:** di akhir periode on, window yang tersisa langsung di-flush (periode berikutnya mulai di batas window 30 s yang baru, karena on/off dalam menit utuh).
- **Jeda ECG (`pauseFor`)**: tracker continuous di-flush + dihentikan sebelum ECG ("During on-demand tracker type data measurement, tracking a continuous tracker type can give invalid values"), interval jeda dicatat ke `BatchAssembler.notePause` → window yang tumpang tindih diberi `FLAG_PAUSED_FOR_ECG`. Window yang sedang berjalan **tidak** di-flush saat jeda, supaya sisa window setelah ECG tidak terbuang. Jeda maksimum 3 menit.
- **Stop** lewat pesan ke engine (graceful), bukan cancel; cancel tetap mem-flush assembler di `finally`.
- **`RecordingService`**: foreground service `health` (tipe diteruskan hanya di API 34+), notifikasi + Ongoing Activity, `START_NOT_STICKY` (restart otomatis setelah proses mati butuh konfigurasi yang disimpan — belum ada). `originMs = System.currentTimeMillis()` → bergantung pada asumsi timestamp SDK = epoch ms (cek di 2.8). Tidak memakai wakelock.
- **`WearGraph`**: satu `HealthServiceConnector`, `PendingStore`, dan engine aktif per proses; koneksi dibuka di `Application.onCreate`.
- **ECG**: `EcgActivity` (on-demand tracker harus foreground). 30 s dihitung **mulai kontak elektroda pertama** (`LEAD_OFF == 0`), lead-off dicatat per sampel, hanya rekaman lengkap 15.000 sampel yang disimpan; batas tunggu 90 s. Saturasi (`MAX/MIN_THRESHOLD_MV`) belum dipakai.
- `POST_NOTIFICATIONS` diminta di API 33+.

## ADR-013 — Transport jam → HP (Tahap 4) (2026-12-14)

- **Satu item per channel.** Jam membuka `ChannelClient` ke node HP (capability `arythma_phone`, utamakan `isNearby`) di path `/arythma/v1/batch` atau `/ecg`, menulis frame `[int32 panjang][ProtoBuf]` (`ChannelFraming`, maks 4 MiB), lalu menunggu **1 byte balasan di channel yang sama**: `ACK` (0x06) atau `NACK` (0x15). Ack di dalam channel dipilih supaya tidak perlu korelasi pesan terpisah.
- **Hapus setelah ack.** Item baru dihapus dari `PendingStore` jam setelah `ACK`, dan HP baru mengirim `ACK` setelah transaksi Room commit. Duplikat (`sessionId`+`seq` sudah ada, atau `id` ECG sudah ada) tetap di-`ACK` agar antrean tidak macet.
- **Urutan & retry.** ECG dikirim dulu, lalu batch urut kunci (waktu). Kegagalan pertama menghentikan putaran; retry backoff eksponensial 2 s → maks 5 menit; dipicu juga saat ada data baru dan tiap 5 menit. Timeout per item 30 s.
- **Payload tak terbaca** di HP disimpan ke `filesDir/quarantine/` lalu di-`ACK` (versi protokol tak cocok tidak boleh memblokir antrean selamanya, dan datanya tetap ada). Gagal simpan (DB/disk) → `NACK`.
- **Deteksi kehilangan (4.4).** `seq` tidak pernah dilewati di jam (ADR-010), jadi lubang `seq` di HP = batch hilang (mis. dibuang karena batas 200 MB antrean jam). Lubang dicatat di log saat batch masuk dan dihitung ulang dari Room (`SeqGaps.missing`) untuk UI.
- **Perintah HP → jam** lewat `MessageClient` ke capability `arythma_watch`, payload `Command`. Android 12+ melarang memulai foreground service dari background: kalau `start` ditolak, jam menampilkan notifikasi "Mulai perekaman" yang memulai service saat diketuk. `request_ecg` = notifikasi getar + full-screen intent ke `EcgActivity`.
- **Status jam** (`WatchStatus`) dikirim saat state engine / jumlah antrean / error berubah (debounce 1 s), setelah perintah, dan tiap 5 menit.
- **`WearableListenerService.onChannelOpened` di HP** melayani channel secara sinkron (`runBlocking` + timeout 30 s) karena callback berjalan di thread worker dan service bisa di-unbind setelah callback kembali.
- Backup Android dimatikan dan `dataExtractionRules` mengecualikan semua domain di kedua app (data kesehatan tidak boleh ikut cloud backup).

## ADR-014 — Penyimpanan & export di HP (Tahap 5) (2026-12-14)

- **Room v1, skema di-export** ke `mobile/schemas/`. Belum ada migrasi; mulai v2 wajib menulis `Migration` (tanpa `fallbackToDestructiveMigration`, karena berisi data penelitian).
- **Batch disimpan sebagai gzip dari ProtoBuf asli** (bukan kolom per sampel): sederhana, tetap kecil, dan jadi sumber export. Kolom ringkasan (`seq`, `startEpochMs`, `flags`, jumlah sampel) untuk query/UI.
- **Kehilangan batch** dihitung `maxSeq + 1 − jumlah batch` (UI) atau `SeqGaps.missing` (export), mulai dari seq 0.
- **Retensi:** hanya batch mentah > 14 hari yang dihapus; sesi bertanda "penelitian" tidak disentuh. ECG, episode, dan hasil window tidak dihapus otomatis (kecil dan dibutuhkan riwayat). Batas hari belum bisa diubah dari UI (Tahap 11.6).
- **Format export v1** (`formatVersion` di `meta.json`): zip berisi `meta.json`, `batches.csv`, `ppg.csv`, `acc.csv`, `ibi.csv`, `ecg_<id>.csv`. ECG yang masuk ke export adalah yang mulai di dalam rentang batch sesi. Nilai PPG/ACC mentah (integer SDK). Fixture `ml/tests/fixtures/watch_export_v1/` dibuat oleh tes Kotlin dan dibaca pytest, jadi perubahan format di salah satu sisi gagal di tes.
- Export hanya terjadi atas aksi user (tombol Export → share sheet). File sementara di `cacheDir/exports/` dihapus tiap export baru.

## ADR-015 — Preprocessing portabel & golden (Tahap 6.4–6.6) (2026-12-14)

- **Resample = interpolasi linear** ke `k / fs_out`, panjang `floor(n·fs_out/fs_in)`. Tanpa anti-alias: saat downsampling, sinyal di-band-limit dulu (ECG: bandpass 0.5–40 Hz sebelum 500→300 Hz).
- **Filter = Butterworth** (`scipy.signal.butter`, output SOS) dijalankan **Direct Form II transposed dengan state awal nol** (`sosfilt`), zero-phase dengan perpanjangan ganjil `min(n−1, round(2·fs))` sampel, maju lalu mundur. Bukan `sosfiltfilt` SciPy (state awal steady-state, padlen 15) supaya mudah ditiru persis di Kotlin. Koefisien SOS dicatat di `ml/golden/preprocess.json` (`filters`).
- **ECG model input** (`preprocess_ecg`): bandpass @fs → resample 300 Hz → 30 s pertama → z-score (ddof 0) → pad nol di akhir sampai 9000. Rekaman pendek di-z-score sebelum di-pad agar nol padding tidak mengubah statistik.
- **Golden**: `python scripts/make_golden.py` → `ml/golden/preprocess.json` (12 digit signifikan). `tests/test_golden.py` gagal kalau file golden basi terhadap kode.
- **Split per subjek** (`split.py`): stratifikasi per label subjek (label mayoritas), seed 42, file `ml/splits/<dataset>.json` dibuat oleh `scripts/make_splits.py` setelah data diunduh. CinC 2017 tidak punya ID pasien → tiap rekaman dianggap satu subjek (keterbatasan dataset).
- **Loader**: CinC 2017 (WFDB, utamakan `REFERENCE-v3.csv`), PPG-DaLiA (pickle per subjek; struktur diambil dari readme dataset, wajib dicek dengan file asli). Loader DeepBeat & MIMIC PERform AF menunggu file aslinya bisa dilihat.

## ADR-016 — Pipeline analisis di HP (Tahap 7.5 & 10.5) (2026-12-14)

- **Unit analisis = 1 batch 30 s** (bukan window DeepBeat 25 s) untuk tahap tanpa-model: motion gate dari ACC batch (dikonversi ke m/s² dengan faktor SDK, ADR-009, belum diverifikasi 2.8), lalu aturan IBI pada IBI ber-status 0. Batch `PAUSED_FOR_ECG` dilewati; batch `ACC_GAP` dianggap tidak bersih.
- **Threshold tidak ditanam di kode.** Dibaca dari `assets/models/thresholds.json` (`BaselineThresholds`: `source`, `afRule`, `motionGate`). Selama file itu belum ada (menunggu 7.6), HP tetap menyimpan fitur per window (`window_result.featuresJson`) dengan `clean`/`rhythm` = null, sehingga window bisa dinilai ulang setelah threshold disepakati. Threshold Python dicari dengan Youden's J di split train (`rules.fit_threshold`).
- **EpisodeEngine** (murni, tanpa jam internal): k dari n window bersih terakhir AF (default 3/5, umur maksimum 15 menit), cooldown permintaan ECG 30 menit, batas tunggu ECG 10 menit → `INCONCLUSIVE`. Hasil ECG: AF → `CONFIRMED_AF`; normal/other → `NOT_AF`; noisy → `INCONCLUSIVE`. ECG yang direkam sebelum permintaan diabaikan.
- Analisis berjalan setelah data commit (`IncomingListener`), di dalam jalur terima channel; kegagalannya hanya di-log dan tidak pernah menjadi NACK.
- **Keterbatasan sementara:** state engine (episode yang menunggu ECG) hanya di memori, jadi episode yang sedang menunggu tetap `SUSPECTED` kalau proses HP mati. Klasifikasi ECG menunggu model (10.4), jadi sampai saat itu episode akan berakhir `INCONCLUSIVE` karena timeout. Konfigurasi k/n/cooldown belum dari DataStore (11.6).
- Skema Room v1 diubah langsung (kolom `rhythm`, `featuresJson`, `clean` nullable) karena belum ada instalasi yang menyimpan data. Mulai sekarang perubahan skema wajib menaikkan versi dan menulis migrasi (ADR-014).

## ADR-017 — Bobot DeepBeat (Tahap 8.1) (2026-12-14)

- **Sumber:** `deepbeat.h5` dari github.com/AshleyLab/deepbeat (GPL-3.0), SHA-256 `6df126f8…4eee3` (lengkap di `ml/scripts/fetch_deepbeat.py`). Disimpan di `ml/models/` (di-.gitignore); unduh ulang dengan `python scripts/fetch_deepbeat.py`.
- **Pemeriksaan keamanan:** konfigurasi `.h5` dibaca dulu tanpa load. Isinya hanya `Conv1D`, `BatchNormalization`, `LeakyReLU`, `MaxPooling1D`, `Dropout`, `Flatten`, `Dense`, tanpa `Lambda`/custom layer. `load_deepbeat` menolak file dengan layer lain.
- **Arsitektur:** Keras 2.2.4, 111.629 parameter. Input `(800, 1)` = 25 s @ 32 Hz. Dua output:
  - `qa_output`: 3 kelas, softmax.
  - `rhythm_output`: 2 unit, **sigmoid** (loss binary crossentropy, loss weight QA 0.2 / rhythm 5.0).
- **Arti output** (dari `utils.py` & `table_2.ipynb` repo, bukan tebakan):
  - Rhythm kolom 1 = AF; keputusan = `argmax`.
  - QA `argmax == 2` = "excellent". Paper dan notebook menghitung metrik hanya pada window excellent.
  - Arti QA indeks 0/1 tidak dinyatakan eksplisit; paper menyebut kategori excellent / acceptable / noise.
- **TFLite:** konversi float32 (463 KB) dan float16 (246 KB) berhasil. **Urutan output TFLite tidak sama dengan Keras** (output 0 = rhythm `[1,2]`, output 1 = QA `[1,3]`), jadi kode HP harus memetakan output berdasarkan bentuk, bukan indeks.
- Evaluasi 8.3 butuh `test.npz` DeepBeat dari Synapse (`signal`, `qa_label`, `rhythm`, `parameters` = timestamp/stream/ID).

## ADR-018 — Model ECG v1 & baseline RR (Tahap 7.2, 9) (2026-12-15)

- **Data:** CinC 2017 `training2017.zip` + `REFERENCE-v3.csv` dari physionet.org/files/challenge-2017/1.0.0 (open access, wajib sitasi Clifford et al. 2017). 8528 rekaman: N 5076, A 758, O 2415, ~ 279. Split stratified per rekaman (tidak ada ID pasien): train 5969, val 1279, test 1280 (`ml/splits/cinc2017.json`, seed 42).
- **Baseline RR (7.2):** R-peak NeuroKit2 → nRMSSD; threshold 0,1658 (Youden di train). Test: sens 0,920, spes 0,622, F1 AF 0,316. Spesifisitas rendah karena kelas O.
- **ECG CNN v1:**
  - ResNet-1D 1,05 jt parameter; class weight seimbang; augmentasi noise/skala/baseline wander; Adam 1e-3, ReduceLROnPlateau, EarlyStopping (val_loss, patience 8).
  - Berhenti di epoch 38, dilatih di CPU M4 Pro sekitar 40 s/epoch.
  - Test F1: N 0,906, **A 0,836** (sens 0,903, spes 0,975), O 0,769, ~ 0,649; makro N/A/O 0,837.
- **Varian yang dipasang:** TFLite **float16** (2,1 MB), identik dengan Keras di seluruh test (argmax 100%, selisih prob maksimum < 0,001). int8 (1,1 MB) sedikit turun (F1 A 0,831, argmax sama 98,7%). Target "< 2 MB" sedikit terlewati; dipilih akurasi. Ganti dengan `export_ecg_cnn.py --ship int8` bila ukuran lebih penting.
- `BundledModelTest` (JVM) memvalidasi hash, rate, window, dan urutan kelas model yang dibundel di setiap `./gradlew test`.
- **Keterbatasan:** CinC = AliveCor 300 Hz. ECG Watch4 500 Hz → bandpass → resample 300 Hz belum dievaluasi; angka di atas tidak boleh diklaim berlaku untuk jam sebelum validasi.

## ADR-019 — UI HP & pengaturan (Tahap 11) (2026-12-15)

- **Pengguna sasaran = penyintas stroke**, jadi:
  - palet tetap berkontras tinggi (tanpa dynamic color);
  - teks dasar 18 sp;
  - target sentuh ≥ 48 dp;
  - status selalu berupa teks + warna, tidak pernah warna saja.
- **Navigasi:** navigation-compose dengan 4 tab (Beranda, Riwayat, ECG, Pengaturan). Rute detail (`episode/{id}`, `ecg/{id}`, `debug`, `intro`) memakai tombol kembali di app bar. Layar debug lama hanya bisa dibuka lewat mode peneliti.
- **Onboarding** wajib sekali, berisi:
  - penjelasan cara kerja;
  - disclaimer "alat skrining penelitian, bukan diagnosis";
  - arahan ke IGD/119 bila ada gejala stroke;
  - persetujuan (checkbox).
  Bisa dibaca ulang dari Pengaturan.
- **Pengaturan** disimpan di DataStore Preferences (`SettingsRepository`):
  - Nilai dijepit ke rentang aman dan k ≤ n (`sanitize`, dites).
  - `AnalysisPipeline` membangun ulang `EpisodeEngine` bila k/n/cooldown berubah. Ini menutup keterbatasan "konfigurasi belum dari DataStore" di ADR-016.
  - `RetentionWorker` membaca hari retensi dari pengaturan.
- **Kontak dokter/keluarga** hanya disimpan lokal dan dibuka lewat `ACTION_DIAL`; app tidak memanggil langsung dan tidak mengirim ke mana pun.
- **Viewer ECG** digambar dengan Canvas, bukan Vico. Alasannya: grid kertas EKG standar (25 mm/dtk, 10 mm/mV, kotak 1/5 mm) dan arsiran lead-off tidak didukung chart library umum.
  - Sinyal tampilan di-bandpass 0,5–40 Hz.
  - Klasifikasi tetap memakai sampel mentah lewat `EcgClassifierProvider`, singleton yang memuat model sekali.
  - Zoom: 2,5 / 5 / 10 dtk per baris.

## ADR-020 — Perangkat uji pindah ke Galaxy Watch6 (2026-12-24)

- **Alasan:** Watch4 Classic (SM-R890) macet di ODIN mode "SVB Fail" setelah update software resmi, sehingga tidak bisa dipakai.
- **Perangkat pengganti:** Galaxy Watch6 40 mm **SM-R930**, Wear OS 4 / API 33, firmware `R930XXU1AWG1`, CSC XSE. HP tetap Galaxy A23 (SM-A235F).
- **Health Platform:** bawaan jam 1.5.00.11, sehingga SDK menolak dengan `PLATFORM_OUTDATED`. Setelah diupdate lewat store ke **1.6.05.03**, app tersambung. Firmware **tidak** diupdate.
- **Tracker:** capability 1.4.01.00.
  - `PPG_CONTINUOUS` **tidak tersedia**, jadi app memakai `PPG_GREEN` (LEGACY_GREEN), sama seperti di Watch4.
  - ACC continuous, HR continuous (IBI), ECG on-demand, PPG IR/red, BIA, dan skin temperature tersedia.
- **Dev mode Health Platform:** di jam, Settings → Apps → Health Platform → tap **judul "Health Platform"** di bagian atas dengan cepat sekitar 10× sampai muncul "[Dev mode]".
  - Di Watch6 tidak muncul dialog lisensi.
  - Tanpa Dev mode, PPG langsung gagal dengan `SDK_POLICY_ERROR` dan rekaman berhenti.
- **Aturan selama penelitian:** firmware jam dan Health Platform **tidak diupdate** selama pengambilan data, supaya data konsisten dan perangkat tidak berisiko rusak lagi.
- AGENTS.md dan proposal masih menyebut Watch4. Kode tidak bergantung pada model (Watch4 ke atas). Perlu diputuskan bersama pembimbing apakah teks proposal diubah.

## ADR-021 — Observasi sensor nyata di Watch6 (Tahap 2.8) (2026-12-24)

Sumber data: 10 menit mode debug, jam dipakai user dalam keadaan duduk, sebanyak 597 baris log per detik.

- **Rate:** PPG dan ACC 24,9–25,0 Hz di semua 597 detik; HR 1 Hz. Tidak ada jeda lebih dari 1 dtk, tidak ada crash, dan proses yang sama berjalan sepanjang 10 menit.
- **ACC:** raw integer, x −1481…1912, y −4099…2705, z 115…4236.
  - Dengan faktor ADR-009 `9,81 / (16383,75 / 4)`, magnitudo rata-ratanya 9,91 m/s² (rentang 8,34–10,96).
  - Di rekaman latar HP: `mag_mean` sekitar 9,8 m/s².
  - Ini mengonfirmasi faktor konversi: saat diam, magnitudonya sama dengan gravitasi.
- **PPG green (LEGACY_GREEN):** raw integer sekitar 1,92–2,56 juta, status selalu 0. Offset DC-nya besar, jadi preprocessing wajib bandpass dan normalisasi.
- **HR:** status 1 di 586/597 detik dan −10 di 11 detik; nilai 91–106 bpm.
- **Masalah terbuka (IBI):**
  - 951 IBI dalam 600 dtk. Jumlahnya cocok dengan HR (~97 bpm), tapi **median nilainya 359 ms** (78% berada di 300–399 ms), dan total nilainya hanya 349 dtk dari 600 dtk.
  - Seharusnya sekitar 620 ms per detak. Jadi nilai IBI sekitar 0,58× dari yang diharapkan.
  - Log debug belum mencetak `IBI_STATUS_LIST`.
  - **Hasil verifikasi** (rekaman latar 3 menit, duduk; 6 batch):

    | Sumber | Nilai |
    |---|---|
    | Nadi manual user | 50 / 30 dtk = **100 bpm** (600 ms) |
    | Puncak PPG mentah (bandpass 0,5–4 Hz, `find_peaks`) | median **640 ms ≈ 94 bpm**, 275 interval |
    | IBI Samsung status 0 | hanya **8** dari 269, median 346 ms (≈ 173 bpm) |
    | IBI Samsung status ≠ 0 | 261, median 361 ms |

  - Distribusi IBI per batch tidak wajar: 220 IBI di batch pertama, 0 di batch 1–3, dan 48 di batch 5. Ini perlu dicek: kemungkinan data HR dikirim tracker secara berkelompok saat layar mati, atau cara `BatchAssembler` membagi IBI per batch.
  - **Kesimpulan:** IBI Samsung di Watch6 ini tidak layak dipakai untuk deteksi AF. PPG mentah akurat terhadap nadi manual (selisih sekitar 6 bpm, masih dalam ketidakpastian hitungan manual 30 dtk). Usulan: IBI dihitung sendiri dari puncak PPG.

## ADR-022 — IBI dihitung dari puncak PPG (2026-12-24)

- **Keputusan user:** analisis irama di HP memakai interval antar-puncak PPG (PPI) yang dihitung sendiri, bukan `IBI_LIST` Samsung (ADR-021).
- **Metode:**
  - bandpass 0,5–4 Hz;
  - deteksi puncak dengan jarak minimum dan prominence;
  - interpolasi parabola posisi puncak, karena 25 Hz = 40 ms per sampel terlalu kasar untuk RMSSD;
  - interval di luar 300–2000 ms dibuang;
  - hanya window yang lolos motion gate.
- Implementasi Python ↔ Kotlin wajib paritas golden (AGENTS §6.3).
- **Protokol v1 tidak berubah:** `ibiMs`/`ibiStatus` Samsung tetap dikirim sebagai pembanding.
- **Keterbatasan:**
  - *pulse deficit* pada AF bisa membuat detak terlewat;
  - threshold aturan IBI dari RR ECG CinC (7.2/7.6) perlu dicek ulang untuk PPI.

## ADR-023 — DeepBeat tidak dipakai (2026-12-24)

- **Keputusan user:** penulis DeepBeat sudah dihubungi untuk data uji Synapse tapi tidak membalas, sehingga tahap 1 tidak memakai DeepBeat.
- **Alasan teknis:**
  1. **Tidak bisa diverifikasi.** Paper tidak menyebut cutoff filter PPG (ADR-011), dan tanpa `test.npz` kita tidak bisa memastikan preprocessing kita sama dengan saat training (8.2–8.3). Memasang model yang tidak bisa diuji ke studi penelitian tidak bisa dipertanggungjawabkan.
  2. **Domain berbeda.** DeepBeat dilatih dengan PPG pergelangan dari perangkat lain (128 Hz, diturunkan ke 32 Hz). Sampling rate sebenarnya **bukan** penghalang utama: PPG 25 Hz bisa di-resample ke 32 Hz karena isi sinyal denyut jauh di bawah 12,5 Hz. Penghalangnya adalah perbedaan sensor dan perangkat yang tidak bisa diukur tanpa data uji.
  3. **Lisensi.** Kode/bobot GPL-3.0 dan data berlisensi non-komersial akan mengikat app bila dibundel.
- **Pengganti:** aturan irama dari interval puncak PPG (ADR-022, ADR-024). Aturan ini bisa dijelaskan, divalidasi di data publik, dan identik di Python/Kotlin.
- Bobot `deepbeat.h5` tetap di `ml/models/` (di-gitignore) dan skripnya tetap ada, bila data Synapse suatu saat didapat.
- **Untuk judul "model ML":** opsi lanjutan adalah melatih klasifikasi ringan sendiri (mis. regresi logistik pada fitur PPI) dari MIMIC PERform AF + data jam. Ini bisa dijadikan varian pembanding di Tahap 12 tanpa DeepBeat.

## ADR-024 — Ambang awal tahap 1: aturan PPI, SQI, motion gate, 4 dari 5 (2026-12-24)

- **Status:** dipilih agent atas delegasi user ("pakai yang paling sesuai, kasih alasannya"). Ini memenuhi 7.6 untuk sementara. **Perlu ditinjau bersama pembimbing** sebelum validasi Tahap 12.
- **File:** `ml/config/thresholds.json`, dengan salinan identik di `mobile/src/main/assets/models/thresholds.json`, dibuat oleh `ml/scripts/write_thresholds.py`. Laporan pendukung: `ml/reports/ppi_rule_mimic.json` dan `ml/reports/motion_gate_dalia.json`.

| Bagian | Nilai | Data |
|---|---|---|
| Aturan irama | pNN50 > 0,550 **dan** nRMSSD > 0,134, minimal 15 interval | MIMIC PERform AF (19 AF + 16 non-AF, 1342 window 30 dtk) |
| Kualitas pulsa (SQI) | median korelasi tiap denyut dengan template ≥ 0,873 (diganti 0,94, ADR-029) | MIMIC PERform AF |
| Motion gate | `mag_std` ACC ≤ 0,75 m/s² | PPG-DaLiA (15 subjek, 36 jam) + rekaman Watch6 |
| Episode | 4 dari 5 window bersih terakhir, cooldown 30 menit | simulasi `arythma_ml.episode` (twin `EpisodeEngine`) |

**Metode PPI final** (memperbarui rincian ADR-022): waktu denyut = titik upstroke tercuram (bukan puncak), denyut dengan tinggi > 3× median dianggap artefak, dan interval > 1,7× median dibuang sebagai denyut terlewat. Di MIMIC, sensitivitas denyut terhadap ECG 0,94 (AF) dan 0,97 (non-AF), PPV 0,98.

**Prinsip.** Tahap 1 hanya meminta ECG; ECG 30 dtk yang memutuskan. AF yang terlewat berarti faktor risiko stroke berulang yang tidak terlihat, sedangkan alarm palsu hanya membuat user merekam ECG 30 dtk. Karena itu semua ambang irama dipotong dari sisi AF (persentil bawah window AF), bukan dioptimalkan untuk spesifisitas. Jumlah alarm palsu ditekan di tahap kualitas sinyal (SQI, gate) dan episode (k dari n).

**1. Aturan irama (pNN50, nRMSSD).**
- pNN50 dan nRMSSD dipilih karena AUC window-nya tertinggi di MIMIC (0,969 dan 0,958). SampEn hanya 0,70 karena 30 dtk terlalu pendek.
- Ambang pNN50 = persentil 5 window AF, sehingga target sensitivitas window sekitar 95%.
- Ambang nRMSSD = persentil 1 window AF. Ini lantai untuk menolak window yang pNN50-nya tinggi hanya karena jitter kecil.
- **Stabil:** pada leave-one-subject-out (LOSO), pNN50 berkisar 0,548–0,568 dan nRMSSD 0,133–0,151.
- **Hasil LOSO** (window yang dinilai): sensitivitas 0,942, spesifisitas 0,954.

**2. SQI template (fitur baru di `ppg.beats` / `PpgPeaks.beats`, paritas golden).**
- **Kenapa perlu:** di DaLiA (semua subjek sinus), aturan PPI menandai sekitar 26% window duduk/kerja. Aturan yang **sama** pada RR dari ECG dada subjek yang sama hanya menandai 2,1%. Jadi alarm palsunya berasal dari error timing denyut PPG, bukan sinus aritmia asli.
- Window yang ditandai keliru memiliki SQI median 0,91, sedangkan window yang tidak ditandai 0,986.
- **Ambang** = persentil 5 SQI window AF MIMIC. Denyut AF tetap mirip bentuknya, jadi hanya sekitar 7% window AF yang tidak dinilai (non-AF: 2%). LOSO: 0,871–0,890.
- **Efek:**
  - false flag DaLiA duduk/kerja turun dari 26,2% ke 19,3%;
  - MIMIC non-AF: permintaan ECG palsu turun dari 0,40 ke 0,20 per jam;
  - semua 19 subjek AF tetap memicu permintaan ECG.
- **Watch6:** semua batch dengan sinyal utuh memiliki SQI 0,96–0,99.
- Window dengan SQI rendah dianggap `INSUFFICIENT` (tidak dihitung di k dari n), bukan reguler.

**3. Motion gate `mag_std` ≤ 0,75 m/s².**
- Persentil `mag_std` di DaLiA:

  | Aktivitas | Persentil |
  |---|---|
  | Duduk | p90 = 0,44 |
  | Kerja di meja | p75 = 0,52 |
  | Jalan | p5 = 1,76 |
  | Tangga | p5 = 1,85 |
  | Sepeda | p5 = 0,94 |

  Ambang 0,75 meloloskan hampir semua kondisi diam dan tetap menolak ≥ 95% window lokomosi.
- Di rekaman Watch6 sambil duduk (18 batch), `mag_std` 0,05–0,60. Dengan 0,5, sepertiga batch duduk yang sinyalnya bagus (SQI ≥ 0,96) akan terbuang; dengan 0,75 semuanya lolos.
- **Biaya:** di DaLiA, permintaan ECG palsu naik dari 0,33 per jam (≤ 0,5) ke 0,36 per jam (≤ 0,75). Error HR median tetap 1,2 bpm.
- Ambang lebih ketat tidak menyelesaikan masalah. Pada ≤ 0,1, false flag window masih 12%, karena sumber utamanya kualitas PPG E4, bukan gerak.

**4. Episode 4 dari 5 (default `AppSettings` diubah dari 3/5).**

| k/5 | Subjek AF MIMIC terpicu | Waktu ke permintaan (median) | Palsu MIMIC non-AF | Palsu DaLiA |
|---|---|---|---|---|
| 3/5 | 19/19 | 1,0 menit | 0,20/jam | 0,64/jam |
| **4/5** | **19/19** | **1,5 menit** | **0,20/jam** | **0,36/jam** |
| 5/5 | 17/19 | 2,0 menit | 0,20/jam | 0,20/jam |

- 4/5 mempertahankan semua subjek AF dan memangkas hampir separuh alarm palsu DaLiA dibanding 3/5.
- 5/5 mulai kehilangan subjek AF.
- Satu-satunya subjek non-AF MIMIC yang memicu adalah `non_af_014`, yang PPG-nya buruk.
- Cooldown 30 menit membatasi permintaan ECG maksimal 2 per jam.

**Keterbatasan (wajib disebut di laporan):**
- MIMIC = pasien ICU dengan PPG jari (125 Hz, diturunkan ke 25 Hz), bukan pergelangan. Populasinya cenderung tua dengan HRV rendah, mirip target (penyintas stroke), tapi sensornya berbeda.
- DaLiA = dewasa muda sehat dengan Empatica E4. PPG E4 jelas lebih bising daripada Watch6 (SQI dan false flag). Angka alarm palsu DaLiA adalah batas atas yang pesimistis, bukan perkiraan untuk Watch6.
- Data Watch6 baru 18 batch dari satu orang dalam irama sinus. Hasilnya 16 reguler dan 2 tidak dinilai, tanpa satu pun yang ditandai. Belum ada data AF dari jam.
- Ambang **belum pernah** diuji di data penyintas stroke. Validasi Tahap 12 (Watch6 + ECG referensi) yang menentukan sensitivitas dan alarm palsu sebenarnya. Jangan menyetel ulang ambang di subjek uji yang sama.
- Install lama menyimpan k = 3 di DataStore. Default baru hanya berlaku di install baru, atau setelah diubah di Pengaturan (mode peneliti).

## ADR-025 — Window dengan celah sampel pendek tetap dinilai (2026-12-24)

- **Masalah:** pada rekaman tidur Watch6, sekitar setiap 3,3 menit ada batch yang kehilangan ±1 dtk PPG dan ACC sekaligus (`flags=3`, sekitar 725 dari 750 sampel). Sebelumnya batch seperti itu tidak dinilai, sehingga 14% window terbuang (45 dari 325 window diam pada rekaman 2,7 jam).
- **Kenapa tidak cukup hanya menyambung sampel:** satu interval yang melintasi celah memendek sampai sekitar 1 dtk. Akibatnya pNN50 naik. Pada 243 window bersih rekaman tidur yang diberi celah buatan 1 dtk, cara ini mengubah 3 keputusan aturan AF.
- **Keputusan:**
  - Jam menambahkan field opsional `SensorBatch.ppgGapIndex` (ProtoNumber 11), berisi indeks sampel setelah jeda > 80 ms. Jam juga mengirim `FLAG_GAPS_INDEXED` (bit 4) supaya HP tahu daftar itu bisa dipercaya. Field ini baru dan opsional, jadi protokol tetap `v1`.
  - HP memotong PPG di titik celah. Denyut dideteksi per segmen (segmen < 5 dtk dibuang), dan denyut yang terpotong celah dianggap artefak. PPI digabung tanpa melintasi celah, dan SQI diambil dari segmen terburuk (`ppg.ppi_and_sqi` / `PpgPeaks.ppiAndSqi`, paritas golden `gap_cases`).
  - Window dinilai bila sampel ≥ 95% (`BatchAnalyzer.MIN_COVERAGE`). ACC dengan celah juga diterima bila ≥ 95%, karena fitur gerak tidak sensitif terhadap sambungan.
  - Batch dari app jam versi lama, yang tidak mengirim indeks, tetap tidak dinilai.
- **Cek pada data nyata:** dengan celah buatan dan pemotongan ini, median perubahan pNN50 0,021 (sebelumnya 0,056 tanpa pemotongan). Hanya 1 dari 243 keputusan yang berubah, yaitu window 06:38 yang memang sudah di batas (pNN50 0,538, ambang 0,550). Satu window tidak cukup untuk memicu episode (perlu 4 dari 5).
- Ambang ADR-024 tidak berubah.

## ADR-026 — Penyusun batch di jam tidak menunggu HR (2026-12-24)

- **Masalah:** pada rekaman tidur, batch tiba di HP berkelompok. Latensi rata-rata 230 dtk dan maksimal 731 dtk.
  - Kelompok besar (misalnya seq 28–48) dirilis bersamaan.
  - Dua batch keluar setelah ±725 dtk, persis batas paksa `DEFAULT_MAX_LAG_MS` (12 menit).
  - Log jam menunjukkan batch terkirim ±1 dtk setelah dibuat. Jadi penundaannya terjadi di `BatchAssembler`, bukan di Bluetooth.
- **Penyebab:** window baru ditutup bila **semua** stream sudah melewati akhir window. Saat layar mati, HR dikirim platform dalam burst sekitar 10 menit (komentar di kode, sesuai spesifikasi SDK), padahal IBI Samsung tidak dipakai untuk analisis (ADR-021).
- **Keputusan:**
  - HR hanya ditunggu 5 dtk waktu-data (`DEFAULT_HR_WAIT_MS`). PPG dan ACC tetap ditunggu sampai batas 12 menit.
  - Sampel HR yang datang setelah window-nya tertutup dibuang dan dihitung di `droppedSamples`. Batch tersebut membawa `FLAG_IBI_GAP`.
- **Akibat:** saat layar mati, IBI Samsung di batch akan sering kosong. Hal ini tidak memengaruhi penilaian irama, yang memakai PPI dari PPG.
- **Belum terverifikasi di jam:** kalau PPG/ACC juga di-burst oleh platform, latensi turun hanya sampai periode burst PPG. Dugaan dari celah `flags=3` (ADR-025): sekitar 3,3 menit.

## ADR-027 — Mode replay dataset di HP (2026-12-24)

- **Kebutuhan:** user sehat tidak akan memicu alur AF. Alur AF (episode, permintaan ECG ke jam, notifikasi, hasil ECG AF, riwayat) perlu bisa didemokan dan dicek tanpa pasien. Ini catatan demo Tahap 10.
- **Keputusan:**
  - `ml/scripts/make_replay.py` membuat file JSON di `ml/data/replay/` (di-.gitignore, tidak di-commit). File dikirim ke `files/replay/` milik app lewat `adb ... run-as`.
  - Layar Debug di HP memutar file itu melalui `IncomingHandler`, jalur yang sama dengan data dari jam: decode, simpan, `BatchAnalyzer`, `EpisodeEngine`, notifikasi.
    - PPG diputar 1 batch 30 dtk per detik, dengan stempel waktu yang berakhir saat tombol ditekan dan ACC pergelangan diam.
    - ECG dimasukkan sebagai rekaman baru dengan kontak penuh.
  - Semua ID diawali `replay-`. Tombol "Hapus data replay" menghapus sesi, batch, window, episode, dan ECG replay saja.
- **Isi file:**
  - `ppg_af.json`: MIMIC PERform AF `mimic_perform_af_002`, 10 menit.
  - `ppg_sinus.json`: `mimic_perform_non_af_001`, 10 menit.
  - `ecg_af.json`: CinC 2017 `A00054`, split test.
  - `ecg_normal.json`: CinC `A00003`, split test.
  - PPG diturunkan 125→25 Hz dan dibalik ke polaritas jam.
- **Bukan bukti akurasi.**
  - Potongan PPG dipilih sebagai blok 10 menit dengan panggilan "tidak teratur" terbanyak (AF) atau tersedikit (sinus).
  - MIMIC adalah data yang dipakai untuk menyetel ambang (ADR-024).
  - ECG AF dipilih sebagai rekaman test pertama yang dibaca model sebagai AF. Rekaman sebelumnya, `A00005`, dibaca "irama lain".
  - Pemilihan ini tercatat di field `selection` file replay. Akurasi tetap mengacu ke laporan evaluasi dan validasi Tahap 12.
- **Lisensi:** MIMIC PERform AF ODbL dan CinC 2017 ODC-By (ADR-006). File tidak didistribusikan lewat repo.

## ADR-028 — Batas tunggu ECG dari waktu kirim; ECG berderau tidak menutup kejadian (2026-12-24)

- **Temuan dari replay di device (24 Des):**
  - Permintaan ECG terkirim 09:35:19, tetapi batas tunggu 10 menit dihitung dari stempel waktu window. Window replay berstempel 10 menit ke belakang, jadi batasnya hampir habis saat permintaan dikirim. Hal yang sama bisa terjadi pada data jam asli yang tertunda sampai 12 menit (ADR-026).
  - ECG pertama user dibaca NOISY (0,98) dan langsung menutup kejadian sebagai INCONCLUSIVE. ECG berikutnya (replay AF, 0,99) tidak lagi tercatat.
- **Keputusan (`EpisodeEngine`):**
  - `onWindow(window, nowEpochMs)`: waktu kirim permintaan (`requestedAtEpochMs`) = jam HP saat window diproses. Batas tunggu dan syarat "ECG direkam setelah permintaan" memakai waktu ini. Cooldown tetap memakai waktu window.
  - ECG NOISY dilampirkan ke kejadian, tetapi kejadian tetap SUSPECTED, sehingga user bisa merekam ulang dalam batas tunggu. Kalau sampai batas tidak ada ECG yang terbaca, kejadian menjadi INCONCLUSIVE dengan ECG berderau terlampir.
  - ECG yang datang setelah batas tunggu tidak lagi menetapkan status. Kejadian dicatat INCONCLUSIVE.
- **Getar di jam:** UI Samsung hanya menggetarkan notifikasi saat kartunya ditampilkan, sedangkan full-screen intent melewati kartu itu. Di riwayat vibrator jam tidak ada getaran pukul 09:35. Karena itu jam sekarang bergetar sendiri (3 × 500 ms, usage ALARM, izin `VIBRATE`) setiap menerima `request_ecg`. Usage ALARM dipilih supaya getar tetap terasa dalam mode senyap.

## ADR-029 — Uji luar aturan PPI pada data AF pergelangan Kaunas (2026-12-24)

- **Data:** Zenodo 10.5281/zenodo.23921320 (v6), 39 pasien dengan dugaan AF paroksismal, 5–8 hari per pasien. Isinya Holter ECG 500 Hz dengan anotasi AF per denyut, PPG green pergelangan 100 Hz, dan ACC pergelangan 50 Hz (g). Segmen PPG sudah disinkronkan ke jam ECG (`sync_method` beat ±0,05 dtk atau coarse ±1 dtk). Pasien 024, 025, 034, dan 037 tidak punya PPG, jadi yang dipakai 35 pasien. Hanya 1 pasien punya riwayat stroke/TIA. File (57 GB) ada di `ml/data/kaunas_af_wrist/raw/` (di-.gitignore) dan dicek dengan MD5 dari Zenodo.
- **Cara:**
  - `arythma_ml.datasets.kaunas_af_wrist` membaca file MATLAB 7.3.
  - `scripts/kaunas_windows.py` menurunkan PPG 100→25 Hz dan ACC 50→25 Hz (×9,80665 → m/s²), lalu menjalankan `ppi_and_sqi`, motion gate, dan aturan dari `config/thresholds.json` tanpa diubah.
  - Label window 30 dtk: AF kalau ≥ 90% waktunya AF, non-AF kalau ≤ 10%, selain itu dibuang. Window dibuang kalau ECG putus (RR > 3 dtk) atau PPG mentok di 2²¹−1 (gelang lepas).
  - `scripts/eval_kaunas.py` menyimulasikan permintaan ECG 4 dari 5 dengan cooldown 30 menit → `ml/reports/ppi_rule_kaunas.json`.
- **Polaritas:** berbeda dari jam, PPG perangkat ini sudah naik di tiap denyut. Tanpa dibalik, denyut jatuh median 0,19 dtk setelah R-peak (upstroke). Kalau dibalik, 0,43 dtk (sisi turun). Jadi data ini dipakai tanpa dibalik.
- **Hasil** (452.661 window, 3.764 jam, 35 pasien):

| | Nilai |
|---|---|
| Window AF yang dinilai (lolos gate, ≥ 15 interval, SQI ≥ 0,873) | 22,8% |
| Window non-AF yang dinilai | 36,7% |
| Sensitivitas window yang dinilai | 0,991 |
| Spesifisitas window yang dinilai | 0,728 |
| Pembanding: aturan yang sama pada RR ECG | sensitivitas 0,964, spesifisitas 0,888 |
| Kejadian AF ≥ 5 menit yang memicu permintaan ECG | 96 dari 169 |
| Pasien dengan kejadian AF yang mendapat permintaan saat AF | 22 dari 23 |
| Median waktu ke permintaan pertama | 15,8 menit |
| Permintaan ECG palsu | 0,64 per jam non-AF (median per pasien 0,67) |

- **Pembacaan:**
  - Kalau window dinilai, aturan hampir tidak melewatkan AF. Masalahnya ada di cakupan dan alarm palsu.
  - SQI template merugikan AF. Bentuk denyut berubah-ubah saat AF, sehingga di window bersih median SQI AF 0,78 vs non-AF 0,88. 62% window AF bersih dibuang karena SQI, sedangkan non-AF 46%.
  - Window non-AF yang salah ditandai kebanyakan bukan ektopik di ECG. SQI-nya lebih rendah (0,92 vs 0,99 pada 2 pasien pertama), jadi yang lolos ke aturan adalah PPG yang kurang bersih.
  - Alarm palsu 0,64 per jam hampir dua kali lipat perkiraan DaLiA (0,36 per jam, ADR-024). Data ini rekaman harian 24 jam dari pasien dengan banyak ektopik: spesifisitas RR ECG sendiri hanya 0,888.
- **Eksplorasi batas SQI (tidak diterapkan; dipilih pada data uji, jadi bukan hasil validasi):**

| Batas SQI | Spesifisitas | Kejadian AF terpicu | Pasien AF terpicu | Palsu per jam |
|---|---|---|---|---|
| 0,873 (sekarang) | 0,728 | 96/169 | 22/23 | 0,64 |
| 0,90 | 0,777 | 89/169 | 22/23 | 0,44 |
| 0,93 | 0,828 | 80/169 | 23/23 | 0,27 |
| 0,95 | 0,863 | 66/169 | 21/23 | 0,19 |

- **Keputusan:** ambang di `thresholds.json` tidak diubah. Mengganti SQI atau aturan adalah keputusan riset untuk user dan pembimbing. Kalau ambang disetel ulang dengan data ini, setelannya harus memakai leave-one-subject-out, dan data ini tidak lagi menjadi uji luar.
- **Lisensi:** CC BY-NC-SA 4.0. Pakai hanya untuk riset non-komersial dengan sitasi. Model atau ambang yang dilatih dari data ini dan dibagikan kemungkinan harus memakai lisensi yang sama. File data tidak didistribusikan lewat repo. Laporan hanya berisi angka agregat.
- **Setel ulang SQI dengan leave-one-subject-out** (`ml/scripts/fit_sqi_kaunas.py` → `ml/reports/sqi_loso_kaunas.json`):
  - Kriteria per fold: dari batas 0,85–0,98, pilih yang alarm palsunya paling sedikit, dengan syarat ≥ 95% pasien AF di data latih tetap mendapat permintaan ECG saat AF. Bagian lain aturan tidak diubah.
  - Batas terpilih 0,94 di 33 fold dan 0,95 di 2 fold. Kalau disetel di semua pasien, hasilnya 0,94.

| Pada pasien yang ditahan (LOSO) | SQI 0,873 (sekarang) | SQI hasil LOSO |
|---|---|---|
| Permintaan ECG palsu per jam non-AF | 0,64 | 0,23 |
| Pasien AF yang terpicu saat AF | 22/23 | 21/23 |
| Kejadian AF ≥ 5 menit yang terpicu | 96/169 | 71/169 |
| Sensitivitas / spesifisitas window | 0,991 / 0,728 | 0,989 / 0,846 |

  - Pasien yang terlewat: 008 (AF hanya 0,2 jam, juga terlewat di batas sekarang) dan 006 (AF 2,6 jam dari 5,3 jam pemakaian).
  - Alarm palsu turun hampir 3×, tetapi kejadian AF yang terpicu turun dari 57% ke 42%.
  - **Diterapkan atas keputusan user (24 Des):** `minSqi` = 0,94 di `ml/config/thresholds.json` dan salinannya di HP. Nilainya diambil `write_thresholds.py` dari `floor_fit_on_all` di `sqi_loso_kaunas.json`. pNN50, nRMSSD, minimal 15 interval, motion gate, dan 4 dari 5 tetap dari ADR-024.
  - `eval_kaunas.py` dan `fit_sqi_kaunas.py` sekarang menghitung keputusan aturan dari fitur (hasilnya identik dengan kolom `call` dari `kaunas_windows.py`) dan memakai aturan MIMIC dari `ppi_rule_mimic.json`. Jadi `ppi_rule_kaunas.json` tetap menjadi uji luar aturan ADR-024, dan batas di bawah 0,873 di grid LOSO sekarang dihitung dengan benar.
  - Data Kaunas sekarang dipakai untuk menyetel SQI, jadi tidak lagi menjadi uji luar untuk aturan baru ini. Angka LOSO di atas adalah perkiraannya. Bukti berikutnya harus datang dari data Watch (Tahap 12–14).
  - Di rekaman tidur Watch6 (24 Des), median SQI window bersih 0,995 dan persentil 5-nya 0,973. Dengan 0,94, 273 dari 274 window tetap dinilai. File replay tidak berubah (AF 20/20 tidak teratur, sinus 0/20).

