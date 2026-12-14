# Arythma

Prototipe penelitian untuk **skrining atrial fibrilasi (AF)** pada penyintas stroke memakai Samsung Galaxy Watch4: PPG + accelerometer secara kontinu, dikonfirmasi rekaman ECG 30 detik, diproses di HP Android.

> **Bukan alat diagnosis.** Data sensor Samsung Health Sensor SDK berlabel *fitness & wellness*. Aplikasi ini adalah alat skrining untuk penelitian.

## Struktur

| Folder | Isi |
|---|---|
| `wear/` | App Galaxy Watch4 (Wear OS 3+, Compose for Wear OS) |
| `mobile/` | App HP Android (Compose, Material 3, Hilt) |
| `shared/` | Konstanta sinyal, path Data Layer, pesan ProtoBuf, `ArLog` |
| `ml/` | Pipeline Python (dataset, preprocessing, training, export LiteRT) |
| `docs/` | `PROGRESS.md`, `DECISIONS.md`, salinan lokal SDK di `vendor/` |

Panduan kerja: [`AGENTS.md`](AGENTS.md) dan [`DEVELOPMENT-GUIDES.md`](DEVELOPMENT-GUIDES.md).

## Build

Butuh JDK 17 dan Android SDK (platform 36). Set `ANDROID_HOME` atau buat `local.properties` berisi `sdk.dir=...`.

```bash
./gradlew assembleDebug test spotlessCheck
./gradlew :wear:installDebug     # jam harus sudah `adb connect`
./gradlew :mobile:installDebug
```

`wear` dan `mobile` memakai `applicationId` yang sama (`com.arythma`) karena Wearable Data Layer mensyaratkan package name dan signing key yang sama.

## Samsung Health Sensor SDK

SDK berlisensi dan **tidak** ada di repo ini (`*.aar` di-`.gitignore`).

1. Login ke [developer.samsung.com](https://developer.samsung.com/health/sensor) → Health → Sensor SDK, setujui lisensi, download zip SDK.
2. Taruh `samsung-health-sensor-api.aar` di `wear/libs/`.
3. Di jam: Settings → Apps → Health Sensor Service (atau Health Platform) → tap judul ±10× → aktifkan **Developer mode**. Tanpa ini SDK memberi `SDK_POLICY_ERROR`.

Tanpa partnership Samsung, app jam hanya berjalan di jam yang Developer Mode-nya aktif.

## Dataset & lisensi

Dataset tidak di-commit. Sumber dan lisensi tiap aset dicatat di [`docs/DECISIONS.md`](docs/DECISIONS.md): PhysioNet/CinC Challenge 2017, DeepBeat (GPL-3.0, data Synapse non-komersial), MIMIC PERform AF, PPG-DaLiA.
