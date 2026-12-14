"""RR-irregularity and accelerometer features; Kotlin twins live in ``mobile/.../signal/``."""

from __future__ import annotations

import numpy as np

RR_FEATURES = ("n", "mean_rr", "sdnn", "rmssd", "cov", "nrmssd", "pnn50", "sampen")
MOTION_FEATURES = ("mag_mean", "mag_std", "band_energy")
SAMPEN_M = 2
SAMPEN_R_FACTOR = 0.2
MOTION_BAND_HZ = (0.5, 5.0)


def sample_entropy(x: np.ndarray, m: int = SAMPEN_M, r: float | None = None) -> float:
    """Richman & Moorman SampEn with Chebyshev distance, ``r = 0.2·std`` by default.

    Templates of length m and m+1 both start at indices ``0..n-m-1``; NaN when undefined.
    """
    x = np.asarray(x, dtype=np.float64)
    n = len(x)
    if n <= m + 1:
        return float("nan")
    tol = SAMPEN_R_FACTOR * float(x.std()) if r is None else r
    count_m = 0
    count_m1 = 0
    for i in range(n - m - 1):
        for j in range(i + 1, n - m):
            if np.max(np.abs(x[i : i + m] - x[j : j + m])) <= tol:
                count_m += 1
                if j + m < n and abs(x[i + m] - x[j + m]) <= tol:
                    count_m1 += 1
    if count_m == 0 or count_m1 == 0:
        return float("nan")
    return float(-np.log(count_m1 / count_m))


def rr_irregularity_features(ibi_ms: np.ndarray) -> dict[str, float]:
    rr = np.asarray(ibi_ms, dtype=np.float64)
    n = len(rr)
    if n < 2:
        return {k: (float(n) if k == "n" else float("nan")) for k in RR_FEATURES}
    diff = np.diff(rr)
    mean_rr = float(rr.mean())
    sdnn = float(rr.std(ddof=1))
    rmssd = float(np.sqrt(np.mean(diff**2)))
    return {
        "n": float(n),
        "mean_rr": mean_rr,
        "sdnn": sdnn,
        "rmssd": rmssd,
        "cov": sdnn / mean_rr,
        "nrmssd": rmssd / mean_rr,
        "pnn50": float(np.mean(np.abs(diff) > 50.0)),
        "sampen": sample_entropy(rr),
    }


def band_energy(x: np.ndarray, fs: float, low_hz: float, high_hz: float) -> float:
    """Mean-removed power in [low, high] Hz from a direct DFT, ``sum |X_k|² / n²`` over k in band."""
    x = np.asarray(x, dtype=np.float64)
    n = len(x)
    if n == 0:
        return 0.0
    x = x - x.mean()
    k_lo = int(np.ceil(low_hz * n / fs - 1e-9))
    k_hi = int(np.floor(high_hz * n / fs + 1e-9))
    k_hi = min(k_hi, n // 2)
    t = np.arange(n)
    total = 0.0
    for k in range(max(k_lo, 1), k_hi + 1):
        angle = 2 * np.pi * k * t / n
        re = float(np.dot(x, np.cos(angle)))
        im = float(np.dot(x, np.sin(angle)))
        total += re * re + im * im
    return total / (n * n)


def motion_features(acc_xyz_ms2: np.ndarray, fs: float) -> dict[str, float]:
    """Features of one window of tri-axial acceleration in m/s², shape ``(n, 3)``."""
    acc = np.asarray(acc_xyz_ms2, dtype=np.float64).reshape(-1, 3)
    if len(acc) == 0:
        return {k: float("nan") for k in MOTION_FEATURES}
    mag = np.sqrt((acc**2).sum(axis=1))
    return {
        "mag_mean": float(mag.mean()),
        "mag_std": float(mag.std()),
        "band_energy": band_energy(mag, fs, *MOTION_BAND_HZ),
    }
