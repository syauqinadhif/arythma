"""Long-term ECG and wrist PPG with annotated AF (Bacevičius et al., Vilnius University / KTU, CC BY-NC-SA 4.0).

Zenodo 10.5281/zenodo.23921320 (v6): 39 patients with suspected paroxysmal AF, 5–8 days each. Per patient
``NNN_ECG.mat`` (Bittium Faros 500 Hz ECG, chest ACC 25 Hz, QRS indices, RR, beat-wise AF annotation) and
``NNN_PPG.mat`` (wrist green PPG 100 Hz, wrist ACC 50 Hz in g, one cell per segment, synced to the ECG clock).
Both are MATLAB 7.3 (HDF5) files.
"""

from __future__ import annotations

from collections.abc import Iterator
from dataclasses import dataclass
from pathlib import Path

import h5py
import numpy as np

ECG_HZ = 500
PPG_HZ = 100
ACC_HZ = 50
G = 9.80665


@dataclass(frozen=True)
class EcgTrack:
    """``qrs_s`` are R-peak times from the ECG start; ``af[i]`` labels the interval ``qrs_s[i]..qrs_s[i+1]``."""

    start_s: float
    qrs_s: np.ndarray
    af: np.ndarray


@dataclass(frozen=True)
class PpgSegment:
    """``offset_s`` is the segment start on the ECG clock; ``acc_ms2`` is ``(n, 3)`` at ``ACC_HZ``."""

    offset_s: float
    sync: str
    green: np.ndarray
    acc_ms2: np.ndarray


def _text(ds: h5py.Dataset) -> str:
    return "".join(chr(c) for c in ds[()].ravel())


def _clock_s(day: str, time_of_day: str) -> float:
    h, m, s = time_of_day.split(":")
    return (int(day) - 1) * 86_400 + int(h) * 3_600 + int(m) * 60 + float(s)


def read_ecg(path: str | Path) -> EcgTrack:
    with h5py.File(path, "r") as f:
        start = _clock_s(_text(f["recording_startday"]), _text(f["recording_starttime"]))
        # QRSindex is a MATLAB (1-based) sample index.
        qrs = (f["QRSindex"][:, 0] - 1) / ECG_HZ
        af = f["AF_annotation"][:, 0].astype(bool)
    if len(af) != len(qrs) - 1:
        raise ValueError(f"{path}: {len(af)} AF labels for {len(qrs)} QRS")
    return EcgTrack(start, qrs, af)


def read_ppg(path: str | Path, ecg_start_s: float) -> Iterator[PpgSegment]:
    with h5py.File(path, "r") as f:
        for i in range(f["PPG_GREEN"].shape[0]):
            ref = lambda key: f[f[key][i, 0]]  # noqa: E731
            start = _clock_s(_text(ref("recording_startday")), _text(ref("recording_starttime")))
            acc = np.stack([ref(f"Accelerometer_{a}")[()].ravel() for a in "XYZ"], axis=1) * G
            yield PpgSegment(start - ecg_start_s, _text(ref("sync_method")), ref("PPG_GREEN")[()].ravel(), acc)


def patients(root: str | Path) -> list[str]:
    """IDs that have both files."""
    root = Path(root)
    return sorted(p.name[:3] for p in root.glob("*_PPG.mat") if (root / f"{p.name[:3]}_ECG.mat").exists())


def af_fraction(track: EcgTrack, t0: float, t1: float) -> tuple[float, int]:
    """Share of ``[t0, t1)`` covered by AF-labelled RR intervals, and the number of R-peaks inside."""
    q = track.qrs_s
    lo, hi = np.searchsorted(q, t0), np.searchsorted(q, t1)
    if hi - lo < 2:
        return float("nan"), hi - lo
    a, b = max(lo - 1, 0), min(hi, len(track.af))
    starts, ends = np.maximum(q[a:b], t0), np.minimum(q[a + 1 : b + 1], t1)
    covered = np.clip(ends - starts, 0, None)
    total = covered.sum()
    return (float((covered * track.af[a:b]).sum() / total) if total > 0 else float("nan")), hi - lo
