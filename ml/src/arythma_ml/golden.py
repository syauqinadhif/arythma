"""Golden input/output pairs for the Kotlin port (``ml/golden/preprocess.json``)."""

from __future__ import annotations

import json
from pathlib import Path

import numpy as np

from arythma_ml import SEED
from arythma_ml import preprocess as pp
from arythma_ml.config import ML_ROOT

GOLDEN_PATH = ML_ROOT / "golden" / "preprocess.json"
GOLDEN_VERSION = 1
SIGNIFICANT_DIGITS = 12


def _num(v: float) -> float:
    return float(f"{float(v):.{SIGNIFICANT_DIGITS}g}")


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


def write(path: Path = GOLDEN_PATH) -> Path:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(build(), separators=(",", ":")) + "\n")
    return path
