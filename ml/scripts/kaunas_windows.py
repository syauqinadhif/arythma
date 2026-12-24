"""Per-30 s window features of the Kaunas wrist PPG AF dataset, labelled by the Holter's beat-wise AF annotation.

Signals are brought to what the phone receives from the watch: PPG 100→25 Hz, wrist ACC 50→25 Hz in m/s².
The rule and gate from ``config/thresholds.json`` are applied as in ``BatchAnalyzer``, so the CSV holds the app's call.
"""

from __future__ import annotations

import argparse
import csv
import math
from concurrent.futures import ProcessPoolExecutor
from pathlib import Path

import numpy as np
from scipy.signal import decimate

from arythma_ml import ppg
from arythma_ml.config import ML_ROOT
from arythma_ml.datasets import kaunas_af_wrist as k
from arythma_ml.features import MOTION_FEATURES, RR_FEATURES, motion_features, rr_irregularity_features
from arythma_ml.rules import AfRule, MotionGate, load_thresholds

WATCH_HZ = 25
WINDOW_S = 30
# 2^21 - 1: the PPG ADC rails when the band is off the wrist.
PPG_SATURATED = 2_097_151
# Unlike the watch, this device's green channel already rises with each pulse: with it upright the max-slope beat
# lands ~0.19 s after the R-peak (the systolic upstroke); flipped it lands ~0.43 s (the downstroke).
INVERT = False
COLUMNS = (["subject", "seg", "sync", "t_s", "af_frac", "ecg_beats", "ecg_max_rr_s", "ppg_saturated"]
           + list(MOTION_FEATURES) + [f"ppi_{f}" for f in RR_FEATURES] + ["ppi_sqi"]
           + [f"rr_{f}" for f in RR_FEATURES] + ["clean", "call"])


def _rules() -> tuple[AfRule, MotionGate]:
    t = load_thresholds(ML_ROOT / "config" / "thresholds.json")
    r = t["afRule"]
    return AfRule(r["thresholds"], r["minBeats"], r["minSqi"]), MotionGate(t["motionGate"]["thresholds"])


def max_rr_around(qrs_s: np.ndarray, t0: float, t1: float) -> float:
    """Longest R-R gap touching ``[t0, t1)``, counting the window edges, so ECG dropouts show up."""
    lo, hi = np.searchsorted(qrs_s, t0), np.searchsorted(qrs_s, t1)
    q = np.concatenate([[t0], qrs_s[lo:hi], [t1]])
    return float(np.diff(q).max())


def patient_rows(root: str, pid: str) -> list[list]:
    rule, gate = _rules()
    ecg = k.read_ecg(Path(root) / f"{pid}_ECG.mat")
    rows = []
    for si, seg in enumerate(k.read_ppg(Path(root) / f"{pid}_PPG.mat", ecg.start_s)):
        n_win = min(len(seg.green) // (k.PPG_HZ * WINDOW_S), len(seg.acc_ms2) // (k.ACC_HZ * WINDOW_S))
        if n_win == 0:
            continue
        x = decimate(seg.green, k.PPG_HZ // WATCH_HZ, zero_phase=True)
        acc = decimate(seg.acc_ms2, k.ACC_HZ // WATCH_HZ, axis=0, zero_phase=True)
        sat = seg.green >= PPG_SATURATED
        w_n = WATCH_HZ * WINDOW_S
        for w in range(n_win):
            t0 = seg.offset_s + w * WINDOW_S
            raw = sat[w * k.PPG_HZ * WINDOW_S:(w + 1) * k.PPG_HZ * WINDOW_S]
            motion = motion_features(acc[w * w_n:(w + 1) * w_n], WATCH_HZ)
            ppi, sqi = ppg.ppi_and_sqi(x[w * w_n:(w + 1) * w_n], WATCH_HZ, INVERT)
            fp = rr_irregularity_features(ppi)
            q = ecg.qrs_s[(ecg.qrs_s >= t0) & (ecg.qrs_s < t0 + WINDOW_S)]
            fr = rr_irregularity_features(np.diff(q) * 1000.0)
            af_frac, n_qrs = k.af_fraction(ecg, t0, t0 + WINDOW_S)
            clean = gate.is_clean(motion)
            call = rule.classify(fp | {"sqi": sqi}) if clean else ""
            rows.append([pid, si, seg.sync, round(t0, 3), af_frac, n_qrs, max_rr_around(ecg.qrs_s, t0, t0 + WINDOW_S),
                         float(raw.mean())] + [motion[f] for f in MOTION_FEATURES] + [fp[f] for f in RR_FEATURES]
                        + [sqi] + [fr[f] for f in RR_FEATURES] + [int(clean), call])
    return rows


def _fmt(v: object) -> object:
    return "" if isinstance(v, float) and math.isnan(v) else (round(v, 6) if isinstance(v, float) else v)


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--root", default=str(ML_ROOT / "data" / "kaunas_af_wrist" / "raw"))
    ap.add_argument("--out", default=str(ML_ROOT / "data" / "kaunas_af_wrist" / "windows.csv"))
    ap.add_argument("--subjects", nargs="*", help="IDs such as 001; default every patient with both files")
    ap.add_argument("--jobs", type=int, default=4)
    a = ap.parse_args()
    ids = a.subjects or k.patients(a.root)
    Path(a.out).parent.mkdir(parents=True, exist_ok=True)
    with open(a.out, "w", newline="") as f, ProcessPoolExecutor(a.jobs) as pool:
        out = csv.writer(f)
        out.writerow(COLUMNS)
        for pid, rows in zip(ids, pool.map(patient_rows, [a.root] * len(ids), ids)):
            out.writerows([_fmt(v) for v in r] for r in rows)
            print(pid, len(rows), "windows", flush=True)
    print("wrote", a.out)


if __name__ == "__main__":
    main()
