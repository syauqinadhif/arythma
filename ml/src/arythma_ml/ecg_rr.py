"""ECG → R-peaks (NeuroKit2) → RR intervals, for the training-free AF baseline (DEVELOPMENT-GUIDES 7.2)."""

from __future__ import annotations

import numpy as np
import neurokit2 as nk

from arythma_ml.features import rr_irregularity_features


def r_peaks(ecg: np.ndarray, fs: int) -> np.ndarray:
    cleaned = nk.ecg_clean(np.asarray(ecg, dtype=np.float64), sampling_rate=fs)
    _, info = nk.ecg_peaks(cleaned, sampling_rate=fs)
    return np.asarray(info["ECG_R_Peaks"], dtype=np.int64)


def rr_ms(ecg: np.ndarray, fs: int) -> np.ndarray:
    peaks = r_peaks(ecg, fs)
    return np.diff(peaks) * 1000.0 / fs


def ecg_rr_features(ecg: np.ndarray, fs: int) -> dict[str, float]:
    return rr_irregularity_features(rr_ms(ecg, fs))
