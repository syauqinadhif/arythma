"""Pulse beats and pulse-to-pulse intervals (PPI) from PPG; Kotlin twin is ``mobile/.../signal/PpgPeaks.kt``.

Beat time is the steepest point of the systolic upstroke, which is sharper than the rounded peak at 25 Hz.
"""

from __future__ import annotations

import math
from dataclasses import dataclass

import numpy as np

from arythma_ml import preprocess as pp

PPG_BAND_HZ = (0.5, 4.0)
PPG_FILTER_ORDER = 2
MIN_PEAK_DISTANCE_S = 0.33
MIN_PEAK_HEIGHT_FRAC = 0.3
ARTIFACT_HEIGHT_FACTOR = 3.0
UPSTROKE_SEARCH_S = 0.6
PPI_RANGE_MS = (300.0, 2000.0)
MISSED_BEAT_FACTOR = 1.7
MISSED_BEAT_MIN_INTERVALS = 4


@dataclass(frozen=True)
class Beats:
    times_s: np.ndarray
    artifact: np.ndarray


def bandpass_ppg(x: np.ndarray, fs: float) -> np.ndarray:
    x = np.asarray(x, dtype=np.float64)
    # Watch PPG sits on a ~2e6 offset; filtering it from a zero state rings for seconds at the window edges.
    return pp.bandpass(x - x.mean(), fs, *PPG_BAND_HZ, PPG_FILTER_ORDER) if len(x) else x


def peak_indices(y: np.ndarray, fs: float) -> np.ndarray:
    """Local maxima above zero, kept tallest-first with a refractory distance, then pruned by relative height."""
    y = np.asarray(y, dtype=np.float64)
    n = len(y)
    cand = [i for i in range(1, n - 1) if y[i] > y[i - 1] and y[i] >= y[i + 1] and y[i] > 0.0]
    min_dist = math.ceil(MIN_PEAK_DISTANCE_S * fs)
    kept: list[int] = []
    for i in sorted(cand, key=lambda k: (-y[k], k)):
        if all(abs(i - k) >= min_dist for k in kept):
            kept.append(i)
    if not kept:
        return np.zeros(0, dtype=np.int64)
    ref = float(np.median([y[k] for k in kept]))
    kept = [k for k in kept if y[k] >= MIN_PEAK_HEIGHT_FRAC * ref]
    return np.array(sorted(kept), dtype=np.int64)


def _parabolic(a: float, b: float, c: float) -> float:
    den = a - 2.0 * b + c
    return 0.5 * (a - c) / den if den != 0.0 else 0.0


def beats(x: np.ndarray, fs: float, invert: bool = False) -> Beats:
    """Max-slope beat times (s) and an artifact flag for peaks over ``ARTIFACT_HEIGHT_FACTOR`` × median height."""
    y = bandpass_ppg(x, fs)
    if invert:
        y = -y
    idx = peak_indices(y, fs)
    if len(idx) == 0:
        return Beats(np.zeros(0), np.zeros(0, dtype=bool))
    dy = np.diff(y)
    search = math.ceil(UPSTROKE_SEARCH_S * fs)
    times = np.empty(len(idx), dtype=np.float64)
    for j, i in enumerate(idx):
        lo = int(idx[j - 1]) if j > 0 else max(0, int(i) - search)
        seg = dy[lo:i]
        if len(seg) == 0:
            times[j] = i / fs
            continue
        k = int(np.argmax(seg))
        m = lo + k
        off = _parabolic(dy[m - 1], dy[m], dy[m + 1]) if 0 < k < len(seg) - 1 else 0.0
        times[j] = (m + 0.5 + off) / fs
    med = float(np.median(y[idx]))
    return Beats(times, y[idx] > ARTIFACT_HEIGHT_FACTOR * med)


def ppi_ms(b: Beats) -> np.ndarray:
    """Intervals between consecutive beats, dropping those touching an artifact, out of range, or a missed beat."""
    if len(b.times_s) < 2:
        return np.zeros(0)
    d = np.diff(b.times_s) * 1000.0
    ok = ~(b.artifact[1:] | b.artifact[:-1]) & (d >= PPI_RANGE_MS[0]) & (d <= PPI_RANGE_MS[1])
    if ok.sum() >= MISSED_BEAT_MIN_INTERVALS:
        ok &= d <= MISSED_BEAT_FACTOR * float(np.median(d[ok]))
    return d[ok]


def ppi_from_ppg(x: np.ndarray, fs: float, invert: bool = False) -> np.ndarray:
    return ppi_ms(beats(x, fs, invert))
