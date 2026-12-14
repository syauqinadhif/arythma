"""Signal preprocessing shared by training and the phone app.

Every function here has a Kotlin twin under ``mobile/.../signal/`` and is covered by ``ml/golden/``.
Only operations that are easy to reproduce exactly are used: linear interpolation, second-order
sections run in Direct Form II transposed with zero initial state, and plain moments.
"""

from __future__ import annotations

import numpy as np
from scipy import signal as sps

from arythma_ml.config import SIGNAL

ECG_BAND_HZ = (0.5, 40.0)
ECG_FILTER_ORDER = 2


def resample_linear(x: np.ndarray, fs_in: float, fs_out: float) -> np.ndarray:
    """Linear interpolation onto ``k / fs_out``; length ``floor(len(x) * fs_out / fs_in)``.

    No anti-alias filter: when downsampling, band-limit first (e.g. ``bandpass_ecg`` before 500→300 Hz).
    """
    x = np.asarray(x, dtype=np.float64)
    if fs_in <= 0 or fs_out <= 0:
        raise ValueError("sampling rates must be positive")
    n_out = int(np.floor(len(x) * fs_out / fs_in + 1e-9))
    if n_out == 0 or len(x) == 0:
        return np.zeros(0)
    pos = np.arange(n_out, dtype=np.float64) * (fs_in / fs_out)
    i0 = np.minimum(np.floor(pos).astype(np.int64), len(x) - 1)
    i1 = np.minimum(i0 + 1, len(x) - 1)
    frac = pos - i0
    return x[i0] + (x[i1] - x[i0]) * frac


def butter_bandpass_sos(fs: float, low_hz: float, high_hz: float, order: int) -> np.ndarray:
    """Butterworth band-pass as second-order sections, rows ``[b0, b1, b2, 1, a1, a2]``."""
    if not 0 < low_hz < high_hz < fs / 2:
        raise ValueError(f"band {low_hz}-{high_hz} Hz invalid for fs={fs}")
    return sps.butter(order, [low_hz, high_hz], btype="bandpass", fs=fs, output="sos")


def sosfilt_zero(x: np.ndarray, sos: np.ndarray) -> np.ndarray:
    """Causal cascade, Direct Form II transposed, zero initial state (== ``scipy.signal.sosfilt``)."""
    return sps.sosfilt(sos, np.asarray(x, dtype=np.float64))


def filtfilt_padlen(n: int, fs: float) -> int:
    return int(min(n - 1, round(2 * fs)))


def filtfilt_sos(x: np.ndarray, sos: np.ndarray, padlen: int) -> np.ndarray:
    """Zero-phase filtering: odd extension of ``padlen`` samples, forward + backward ``sosfilt_zero``.

    Differs from ``scipy.signal.sosfiltfilt`` only in the initial state (zero instead of steady-state),
    which matters inside the padding, not in the returned span for a long enough ``padlen``.
    """
    x = np.asarray(x, dtype=np.float64)
    if len(x) < 2:
        return x.copy()
    padlen = max(0, min(padlen, len(x) - 1))
    head = 2 * x[0] - x[padlen:0:-1]
    tail = 2 * x[-1] - x[-2 : -padlen - 2 : -1]
    ext = np.concatenate([head, x, tail])
    y = sosfilt_zero(ext, sos)
    y = sosfilt_zero(y[::-1], sos)[::-1]
    return y[padlen : padlen + len(x)]


def bandpass(x: np.ndarray, fs: float, low_hz: float, high_hz: float, order: int) -> np.ndarray:
    sos = butter_bandpass_sos(fs, low_hz, high_hz, order)
    return filtfilt_sos(x, sos, filtfilt_padlen(len(x), fs))


def bandpass_ecg(x: np.ndarray, fs: float) -> np.ndarray:
    return bandpass(x, fs, *ECG_BAND_HZ, order=ECG_FILTER_ORDER)


def zscore(x: np.ndarray, eps: float = 1e-8) -> np.ndarray:
    """Population std (ddof=0); a flat signal maps to zeros."""
    x = np.asarray(x, dtype=np.float64)
    if len(x) == 0:
        return x.copy()
    return (x - x.mean()) / max(float(x.std()), eps)


def minmax01(x: np.ndarray) -> np.ndarray:
    """Scale to [0, 1] as in the DeepBeat paper; a flat signal maps to zeros."""
    x = np.asarray(x, dtype=np.float64)
    if len(x) == 0:
        return x.copy()
    span = float(x.max() - x.min())
    return np.zeros_like(x) if span == 0 else (x - x.min()) / span


def window(x: np.ndarray, fs: float, seconds: float, step_seconds: float) -> np.ndarray:
    """Shape ``(n_windows, round(seconds*fs))``; an incomplete tail is dropped."""
    x = np.asarray(x)
    size = int(round(seconds * fs))
    step = int(round(step_seconds * fs))
    if size <= 0 or step <= 0:
        raise ValueError("window and step must be positive")
    if len(x) < size:
        return np.zeros((0, size), dtype=x.dtype)
    starts = np.arange(0, len(x) - size + 1, step)
    return np.stack([x[s : s + size] for s in starts])


def crop_or_pad(x: np.ndarray, n: int) -> np.ndarray:
    """First ``n`` samples, zero-padded at the end when shorter."""
    x = np.asarray(x, dtype=np.float64)
    if len(x) >= n:
        return x[:n].copy()
    return np.concatenate([x, np.zeros(n - len(x))])


def preprocess_ecg(x: np.ndarray, fs: float) -> np.ndarray:
    """ECG model input: band-pass at ``fs`` → 300 Hz → first 30 s → z-score → zero-pad to 9000."""
    target_fs = SIGNAL.CINC_ECG_HZ
    n = target_fs * SIGNAL.ECG_WINDOW_S
    y = bandpass_ecg(x, fs)
    if fs != target_fs:
        y = resample_linear(y, fs, target_fs)
    return crop_or_pad(zscore(y[:n]), n)
