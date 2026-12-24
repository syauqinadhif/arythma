"""Replay files for the phone's debug replay: dataset PPG and ECG fed through the app as if they came from the watch.

For demos and app checks only. The MIMIC subjects are the ones the PPI rule was fitted on (ADR-024), so replaying
them says nothing about accuracy.
"""

from __future__ import annotations

import argparse
import json
from pathlib import Path

import numpy as np
from scipy.signal import decimate

from arythma_ml import ppg
from arythma_ml.config import ML_ROOT
from arythma_ml.datasets import cinc2017
from arythma_ml.datasets import mimic_perform_af as mp
from arythma_ml.export import run_tflite
from arythma_ml.features import rr_irregularity_features
from arythma_ml.preprocess import preprocess_ecg
from arythma_ml.rules import IRREGULAR, AfRule
from arythma_ml.split import load_split

WATCH_HZ = 25
WINDOW = 30 * WATCH_HZ
# Watch green PPG sits near 2e6 counts and dips at each pulse (ADR-022); MIMIC fingertip PPG rises.
WATCH_OFFSET = 2_000_000
WATCH_SCALE = 4_000
ECG_SAMPLES = 30 * cinc2017.FS
REPLAY_VERSION = 1


def rule_from(path: Path) -> AfRule:
    r = json.loads(path.read_text())["afRule"]
    return AfRule(r["thresholds"], r["minBeats"], r["minSqi"])


def watch_ppg(x: np.ndarray) -> np.ndarray:
    x = np.nan_to_num(x, nan=float(np.nanmean(x)))
    y = decimate(x, mp.FS // WATCH_HZ, zero_phase=True)
    z = (y - y.mean()) / (y.std() or 1.0)
    return np.round(WATCH_OFFSET - WATCH_SCALE * z).astype(np.int64)


def calls(y: np.ndarray, rule: AfRule) -> list[str]:
    out = []
    for s in range(0, len(y) - WINDOW + 1, WINDOW):
        ppi, sqi = ppg.ppi_and_sqi(y[s : s + WINDOW].astype(np.float64), WATCH_HZ, invert=True)
        out.append(rule.classify({**rr_irregularity_features(ppi), "sqi": sqi}))
    return out


def best_block(c: list[str], n: int, want_irregular: bool) -> tuple[int, int]:
    """Start window and count of matching calls for the n-window block with the most (or fewest) irregular calls."""
    scores = [sum(v == IRREGULAR for v in c[i : i + n]) for i in range(len(c) - n + 1)]
    i = int(np.argmax(scores) if want_irregular else np.argmin(scores))
    return i, scores[i]


def ppg_file(root: Path, label: str, minutes: int, rule: AfRule) -> dict:
    n = minutes * 2
    best = None
    for rec in mp.load(root):
        if rec.label != label:
            continue
        y = watch_ppg(rec.signal)
        c = calls(y, rule)
        if len(c) < n:
            continue
        start, irregular = best_block(c, n, label == "AF")
        key = irregular if label == "AF" else -irregular
        if best is None or key > best[0]:
            best = (key, rec.subject_id, y[start * WINDOW : (start + n) * WINDOW], c[start : start + n])
    if best is None:
        raise SystemExit(f"no {label} record with {n} windows in {root}")
    _, subject, y, c = best
    return {
        "version": REPLAY_VERSION,
        "kind": "ppg",
        "label": label,
        "source": f"MIMIC PERform AF v2.0, {subject}, {minutes} min, 125 to 25 Hz, inverted to watch polarity",
        "license": "ODbL-1.0 (Charlton et al. 2022, doi 10.5281/zenodo.15906524)",
        "expected": {"irregular": c.count(IRREGULAR), "windows": len(c)},
        "ppgHz": WATCH_HZ,
        "ppg": [int(v) for v in y],
    }


def ecg_file(root: Path, split: Path, label: str, model: Path) -> dict:
    """First test-split record of ``label`` that the shipped model also reads as ``label``, so the demo shows that path."""
    test = set(load_split(split)["test"])
    blob = model.read_bytes()
    classes = json.loads(model.with_suffix(".json").read_text())["classes"]
    skipped = []
    for rec in cinc2017.load(root):
        if rec.record_id not in test or rec.label != label or len(rec.signal) < ECG_SAMPLES:
            continue
        x = np.nan_to_num(rec.signal[:ECG_SAMPLES])
        probs = run_tflite(blob, preprocess_ecg(x, cinc2017.FS)[None, :, None])[0]
        if classes[int(np.argmax(probs))] != label:
            skipped.append(rec.record_id)
            continue
        return {
            "version": REPLAY_VERSION,
            "kind": "ecg",
            "label": label,
            "source": f"PhysioNet/CinC 2017 {rec.record_id} (test split, label {label}), first 30 s, mV",
            "license": "ODC-By-1.0, cite Clifford et al. 2017",
            "selection": f"first test record the model reads as {label}; skipped {skipped}",
            "expected": {c: round(float(v), 3) for c, v in zip(classes, probs)},
            "sampleHz": cinc2017.FS,
            "samples": [round(float(v), 4) for v in x],
        }
    raise SystemExit(f"no test record with label {label} that the model reads as {label}")


def main() -> None:
    ap = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    ap.add_argument("--mimic", type=Path, default=ML_ROOT / "data" / "mimic_perform_af")
    ap.add_argument("--cinc", type=Path, default=ML_ROOT / "data" / "cinc2017" / "training2017")
    ap.add_argument("--split", type=Path, default=ML_ROOT / "splits" / "cinc2017.json")
    ap.add_argument("--model", type=Path, default=ML_ROOT.parent / "mobile/src/main/assets/models/ecg_cnn.tflite")
    ap.add_argument("--thresholds", type=Path, default=ML_ROOT / "config" / "thresholds.json")
    ap.add_argument("--minutes", type=int, default=10)
    ap.add_argument("--out", type=Path, default=ML_ROOT / "data" / "replay")
    a = ap.parse_args()
    a.out.mkdir(parents=True, exist_ok=True)
    rule = rule_from(a.thresholds)
    files = {
        "ppg_af.json": ppg_file(a.mimic, "AF", a.minutes, rule),
        "ppg_sinus.json": ppg_file(a.mimic, "non-AF", a.minutes, rule),
        "ecg_af.json": ecg_file(a.cinc, a.split, "A", a.model),
        "ecg_normal.json": ecg_file(a.cinc, a.split, "N", a.model),
    }
    for name, body in files.items():
        (a.out / name).write_text(json.dumps(body, separators=(",", ":")))
        print(f"{name}: {body['source']}" + f", expected {body['expected']}" + (f", {body['selection']}" if "selection" in body else ""))
    print("\nPush to the phone (debug build):")
    print("  adb shell mkdir -p /data/local/tmp/arythma-replay")
    print(f"  adb push {a.out}/. /data/local/tmp/arythma-replay/")
    print("  adb shell run-as com.arythma mkdir -p files/replay")
    for name in files:
        print(f"  adb shell run-as com.arythma cp /data/local/tmp/arythma-replay/{name} files/replay/")


if __name__ == "__main__":
    main()
