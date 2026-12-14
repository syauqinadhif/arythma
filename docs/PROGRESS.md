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
