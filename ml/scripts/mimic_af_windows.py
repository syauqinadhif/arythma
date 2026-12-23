"""Per-30 s window PPI (from PPG peaks at 25 Hz) and ECG RR features for MIMIC PERform AF → CSV."""

from __future__ import annotations

import argparse
import csv
from pathlib import Path

import numpy as np
from scipy.signal import decimate

from arythma_ml import ppg
from arythma_ml.config import ML_ROOT
from arythma_ml.datasets import mimic_perform_af as mp
from arythma_ml.ecg_rr import r_peaks
from arythma_ml.features import RR_FEATURES, rr_irregularity_features

WATCH_HZ = 25
WINDOW_S = 30
PAT_RANGE_S = (0.05, 0.8)


def beat_match(r_times: np.ndarray, p_times: np.ndarray) -> tuple[int, int, int]:
    """One-to-one: each R-peak claims the first unclaimed PPG peak within the pulse-arrival range."""
    used = np.zeros(len(p_times), dtype=bool)
    hits = 0
    for r in r_times:
        ok = np.where(~used & (p_times >= r + PAT_RANGE_S[0]) & (p_times <= r + PAT_RANGE_S[1]))[0]
        if len(ok):
            used[ok[0]] = True
            hits += 1
    return hits, len(r_times), len(p_times)


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--root", default=str(ML_ROOT / "data" / "mimic_perform_af"))
    ap.add_argument("--out", default=str(ML_ROOT / "data" / "mimic_perform_af" / "windows.csv"))
    a = ap.parse_args()
    cols = ["subject", "label", "w", "nan_frac", "ecg_beats", "ppg_peaks", "matched"]
    cols += [f"ppi_{k}" for k in RR_FEATURES] + ["ppi_sqi"] + [f"rr_{k}" for k in RR_FEATURES]
    rows = []
    for rec in mp.load(a.root):
        x = rec.signal
        nan = np.isnan(x)
        x25 = decimate(np.nan_to_num(x, nan=float(np.nanmean(x))), mp.FS // WATCH_HZ, zero_phase=True)
        nan25 = nan[:: mp.FS // WATCH_HZ][: len(x25)]
        ecg = np.nan_to_num(rec.extra["ecg"], nan=0.0)
        r_all = r_peaks(ecg, mp.FS) / mp.FS
        n_win = len(x25) // (WATCH_HZ * WINDOW_S)
        for w in range(n_win):
            s, e = w * WATCH_HZ * WINDOW_S, (w + 1) * WATCH_HZ * WINDOW_S
            t0, t1 = w * WINDOW_S, (w + 1) * WINDOW_S
            b = ppg.beats(x25[s:e], WATCH_HZ)
            peaks = b.times_s + t0
            r = r_all[(r_all >= t0) & (r_all < t1)]
            hits, n_r, n_p = beat_match(r, peaks)
            fp = rr_irregularity_features(ppg.ppi_ms(b))
            fr = rr_irregularity_features(np.diff(r) * 1000.0)
            rows.append([rec.subject_id, rec.label, w, float(nan25[s:e].mean()), n_r, n_p, hits]
                        + [fp[k] for k in RR_FEATURES] + [b.sqi] + [fr[k] for k in RR_FEATURES])
        print(rec.subject_id, rec.label, n_win, "windows")
    Path(a.out).parent.mkdir(parents=True, exist_ok=True)
    with open(a.out, "w", newline="") as f:
        csv.writer(f).writerows([cols, *rows])
    print("wrote", a.out, len(rows), "rows")


if __name__ == "__main__":
    main()
