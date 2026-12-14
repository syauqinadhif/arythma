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
