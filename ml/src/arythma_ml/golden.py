"""Golden input/output pairs for the Kotlin port (``ml/golden/preprocess.json``)."""

from __future__ import annotations

import json
import math
from pathlib import Path

import numpy as np

from arythma_ml import SEED
from arythma_ml import features as F
from arythma_ml import ppg
from arythma_ml import preprocess as pp
from arythma_ml.config import ML_ROOT

GOLDEN_PATH = ML_ROOT / "golden" / "preprocess.json"
FEATURES_GOLDEN_PATH = ML_ROOT / "golden" / "features.json"
PPG_GOLDEN_PATH = ML_ROOT / "golden" / "ppg.json"
GOLDEN_VERSION = 1
SIGNIFICANT_DIGITS = 12


def _num(v: float) -> float | None:
    v = float(v)
    return None if np.isnan(v) else float(f"{v:.{SIGNIFICANT_DIGITS}g}")


def _arr(a: np.ndarray) -> list:
    a = np.asarray(a, dtype=np.float64)
    if a.ndim == 1:
        return [_num(v) for v in a]
    return [_arr(row) for row in a]


def _synthetic_ecg_like(fs: int, seconds: float, rng: np.random.Generator) -> np.ndarray:
    t = np.arange(int(seconds * fs)) / fs
    beats = sum(np.exp(-(((t - c) / 0.012) ** 2)) for c in np.arange(0.3, seconds, 0.8))
    return beats + 0.3 * np.sin(2 * np.pi * 0.2 * t) + 0.05 * np.sin(2 * np.pi * 60 * t) + 0.02 * rng.normal(size=len(t))


def build() -> dict:
    rng = np.random.default_rng(SEED)
    noise = rng.normal(size=1000)
    ecg500 = _synthetic_ecg_like(500, 6, rng)
    ecg300 = _synthetic_ecg_like(300, 6, rng)
    ecg_long = _synthetic_ecg_like(500, 12, rng)
    flat = np.full(10, 3.5)

    cases = [
        {"fn": "resample_linear", "args": {"fs_in": 25, "fs_out": 32}, "input": noise[:100]},
        {"fn": "resample_linear", "args": {"fs_in": 500, "fs_out": 300}, "input": noise},
        {"fn": "resample_linear", "args": {"fs_in": 32, "fs_out": 25}, "input": noise[:64]},
        {"fn": "bandpass_ecg", "args": {"fs": 500}, "input": ecg500},
        {"fn": "bandpass_ecg", "args": {"fs": 300}, "input": ecg300},
        {"fn": "zscore", "args": {}, "input": noise[:200]},
        {"fn": "zscore", "args": {}, "input": flat},
        {"fn": "minmax01", "args": {}, "input": noise[:200]},
        {"fn": "minmax01", "args": {}, "input": flat},
        {"fn": "window", "args": {"fs": 25, "seconds": 2, "step_seconds": 1}, "input": noise[:130]},
        {"fn": "crop_or_pad", "args": {"n": 50}, "input": noise[:30]},
        {"fn": "crop_or_pad", "args": {"n": 20}, "input": noise[:30]},
        {"fn": "preprocess_ecg", "args": {"fs": 500}, "input": ecg_long},
    ]
    for case in cases:
        case["output"] = _arr(getattr(pp, case["fn"])(case["input"], **case["args"]))
        case["input"] = _arr(case["input"])

    filters = {
        f"ecg_bandpass_{fs}": {
            "fs": fs,
            "low_hz": pp.ECG_BAND_HZ[0],
            "high_hz": pp.ECG_BAND_HZ[1],
            "order": pp.ECG_FILTER_ORDER,
            "padlen_rule": "min(n - 1, round(2 * fs))",
            "sos": [[float(v) for v in row] for row in pp.butter_bandpass_sos(fs, *pp.ECG_BAND_HZ, pp.ECG_FILTER_ORDER)],
        }
        for fs in (300, 500)
    }
    return {
        "version": GOLDEN_VERSION,
        "generator": "ml/scripts/make_golden.py",
        "seed": SEED,
        "tolerance": {"max_abs_relative_to_range": 1e-4},
        "filters": filters,
        "cases": cases,
    }


def build_features() -> dict:
    rng = np.random.default_rng(SEED)
    fs = 25
    t = np.arange(625) / fs
    still = np.tile([0.1, -0.2, 9.81], (625, 1)) + 0.02 * rng.normal(size=(625, 3))
    walking = still + np.stack([2 * np.sin(2 * np.pi * 1.8 * t), np.sin(2 * np.pi * 0.9 * t), 3 * np.sin(2 * np.pi * 1.8 * t + 1)], 1)
    ibi_sets = {
        "regular": 800 + rng.normal(0, 15, 30),
        "irregular": rng.uniform(450, 1150, 30),
        "integers_with_ties": np.array([800, 800, 810, 790, 800, 800, 820, 780, 800, 800], dtype=float),
        "irregular_120": rng.uniform(450, 1150, 120),
        "short": np.array([812.0, 790.0]),
        "single": np.array([900.0]),
    }
    cases: list[dict] = []
    for name, ibi in ibi_sets.items():
        out = F.rr_irregularity_features(ibi)
        cases.append({"fn": "rr_irregularity_features", "name": name, "args": {}, "input": _arr(ibi), "keys": list(F.RR_FEATURES), "output": [_num(out[k]) for k in F.RR_FEATURES]})
    sampen_in = rng.normal(size=60)
    cases.append({"fn": "sample_entropy", "name": "explicit_r", "args": {"m": 2, "r": 0.3}, "input": _arr(sampen_in), "output": [_num(F.sample_entropy(sampen_in, 2, 0.3))]})
    mag = np.sqrt((walking**2).sum(1))
    cases.append({"fn": "band_energy", "name": "walking_mag", "args": {"fs": fs, "low_hz": 0.5, "high_hz": 5.0}, "input": _arr(mag), "output": [_num(F.band_energy(mag, fs, 0.5, 5.0))]})
    for name, acc in (("still", still), ("walking", walking)):
        out = F.motion_features(acc, fs)
        cases.append({"fn": "motion_features", "name": name, "args": {"fs": fs}, "input": _arr(acc.reshape(-1)), "keys": list(F.MOTION_FEATURES), "output": [_num(out[k]) for k in F.MOTION_FEATURES]})
    return {
        "version": GOLDEN_VERSION,
        "generator": "ml/scripts/make_golden.py",
        "seed": SEED,
        "sampen": {"m": F.SAMPEN_M, "r_factor": F.SAMPEN_R_FACTOR},
        "motion_band_hz": list(F.MOTION_BAND_HZ),
        "tolerance": {"max_abs_relative": 1e-6},
        "cases": cases,
    }


def synthetic_ppg(beat_times: np.ndarray, fs: float, seconds: float, rng: np.random.Generator) -> np.ndarray:
    """Upright pulse train: systolic wave plus a smaller dicrotic wave per beat, drift and noise."""
    t = np.arange(int(seconds * fs)) / fs
    y = np.zeros_like(t)
    for b in beat_times:
        y += np.exp(-(((t - b - 0.15) / 0.08) ** 2)) + 0.35 * np.exp(-(((t - b - 0.42) / 0.1) ** 2))
    return y + 0.2 * np.sin(2 * np.pi * 0.15 * t) + 0.03 * rng.normal(size=len(t))


def build_ppg() -> dict:
    rng = np.random.default_rng(SEED)
    fs = 25
    regular = np.arange(0.2, 29.5, 0.8)
    regular = regular + rng.normal(0, 0.01, len(regular))
    af = np.cumsum(rng.uniform(0.4, 1.1, 45))
    af = af[af < 29.5]
    signals = {
        "regular_inverted_watch_scale": (2.0e6 - 4.0e3 * synthetic_ppg(regular, fs, 30, rng), True),
        "irregular": (synthetic_ppg(af, fs, 30, rng), False),
        "artifact_and_missed_beat": (None, False),
        "too_short": (synthetic_ppg(np.array([0.1]), fs, 0.4, rng), False),
    }
    x = synthetic_ppg(np.delete(regular, 20), fs, 30, rng)
    x[300:304] += 8.0
    signals["artifact_and_missed_beat"] = (x, False)
    signals["noisy_morphology"] = (synthetic_ppg(regular, fs, 30, rng) + rng.normal(0, 0.35, 30 * fs), False)
    cases = []
    for name, (sig, invert) in signals.items():
        y = ppg.bandpass_ppg(sig, fs)
        y = -y if invert else y
        b = ppg.beats(sig, fs, invert)
        cases.append(
            {
                "name": name,
                "args": {"fs": fs, "invert": invert},
                "input": _arr(sig),
                "peak_indices": [int(i) for i in ppg.peak_indices(y, fs)],
                "beat_times_s": _arr(b.times_s),
                "artifact": [bool(v) for v in b.artifact],
                "ppi_ms": _arr(ppg.ppi_ms(b)),
                "sqi": None if math.isnan(b.sqi) else b.sqi,
            }
        )
    whole = synthetic_ppg(regular, fs, 31, rng)
    spliced = np.delete(whole, np.arange(400, 425))
    gap_cases = []
    for name, (sig, gaps) in {
        "one_second_missing": (spliced, [400]),
        "short_tail_dropped": (spliced, [700]),
        "gap_at_edges_ignored": (spliced, [0, len(spliced)]),
    }.items():
        ppi, sqi = ppg.ppi_and_sqi(sig, fs, False, gaps)
        gap_cases.append(
            {
                "name": name,
                "args": {"fs": fs, "invert": False, "gaps": gaps},
                "input": _arr(sig),
                "segments": [list(s) for s in ppg.segments(len(sig), gaps, fs)],
                "ppi_ms": _arr(ppi),
                "sqi": None if math.isnan(sqi) else sqi,
            }
        )
    return {
        "version": GOLDEN_VERSION,
        "generator": "ml/scripts/make_golden.py",
        "seed": SEED,
        "params": {
            "band_hz": list(ppg.PPG_BAND_HZ),
            "order": ppg.PPG_FILTER_ORDER,
            "min_peak_distance_s": ppg.MIN_PEAK_DISTANCE_S,
            "min_peak_height_frac": ppg.MIN_PEAK_HEIGHT_FRAC,
            "artifact_height_factor": ppg.ARTIFACT_HEIGHT_FACTOR,
            "upstroke_search_s": ppg.UPSTROKE_SEARCH_S,
            "ppi_range_ms": list(ppg.PPI_RANGE_MS),
            "missed_beat_factor": ppg.MISSED_BEAT_FACTOR,
            "missed_beat_min_intervals": ppg.MISSED_BEAT_MIN_INTERVALS,
            "sqi_pre_s": ppg.SQI_PRE_S,
            "sqi_post_s": ppg.SQI_POST_S,
            "sqi_min_beats": ppg.SQI_MIN_BEATS,
            "min_segment_s": ppg.MIN_SEGMENT_S,
        },
        "filters": {
            "ppg_bandpass_25": {
                "fs": fs,
                "sos": [[float(v) for v in row] for row in pp.butter_bandpass_sos(fs, *ppg.PPG_BAND_HZ, ppg.PPG_FILTER_ORDER)],
            }
        },
        "tolerance": {"beat_time_abs_s": 1e-6, "ppi_abs_ms": 1e-3, "sqi_abs": 1e-9},
        "cases": cases,
        "gap_cases": gap_cases,
    }


def write() -> list[Path]:
    written = []
    bodies = ((GOLDEN_PATH, build()), (FEATURES_GOLDEN_PATH, build_features()), (PPG_GOLDEN_PATH, build_ppg()))
    for path, body in bodies:
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(json.dumps(body, separators=(",", ":")) + "\n")
        written.append(path)
    return written
