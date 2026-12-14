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
