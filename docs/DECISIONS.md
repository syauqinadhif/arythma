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
| DeepBeat (`AshleyLab/deepbeat`, `deepbeat.h5`) | GPL-3.0 (kode); data Synapse syn21985690 non-komersial | Tahap 8 |
| MIMIC PERform AF | Zenodo, lisensi dicek saat download | Uji tambahan |
| PPG-DaLiA | Lisensi dicek saat download | Tahap 7.3, 12 |
| Samsung Health Sensor SDK | Lisensi Samsung, tidak didistribusikan di repo | `wear/` |

**Belum diputuskan:** lisensi repo ini. Repo sudah publik tanpa file `LICENSE`. Kalau kode/bobot turunan DeepBeat (GPL-3.0) masuk ke repo, lisensi repo perlu kompatibel dengan GPL-3.0.

## ADR-007 — Environment ML (2026-12-14)

- Python 3.11 (`ml/.venv`), paket `arythma_ml` di `ml/src/` di-install editable lewat `-e .` di `requirements.txt`.
- TensorFlow `~=2.18.0` + `tf_keras ~=2.18.0` (untuk memuat `deepbeat.h5` format Keras 2). TF 2.18 mensyaratkan NumPy < 2.1, jadi NumPy dikunci `<2.1` (terpasang 2.0.2).
- **SciPy dikunci `>=1.16.3,<1.17`**: wheel SciPy 1.15.3 gagal di-`dlopen` di macOS 27 (`section '__DATA/__thread_bss' has a zero-fill section type, but offset field is not zero`). 1.16.3 berjalan normal.
- Terpasang (diverifikasi import): TF 2.18.1, tf_keras 2.18.0, NumPy 2.0.2, SciPy 1.16.3, scikit-learn 1.6.1, pandas 2.3.3, NeuroKit2 0.2.13, wfdb 4.3.1.
- `tests/test_signal_config.py` membaca `SignalConfig.kt` dan membandingkan semua `const val` berangka dengan `signal_config.json` (pasangan dari `SignalConfigTest` di Kotlin).
