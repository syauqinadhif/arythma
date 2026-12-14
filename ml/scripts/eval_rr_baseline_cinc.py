"""7.2: R-peaks → RR features → AF rule on CinC 2017, threshold fitted on train, reported on test.

Usage: python scripts/eval_rr_baseline_cinc.py ml/data/cinc2017/training2017 [--split ml/splits/cinc2017.json]
Writes ml/reports/rr_baseline_cinc.json. Positive class = A; N/O/~ = negative (noise kept, reported separately).
"""

from __future__ import annotations

import argparse
import json
from pathlib import Path

import numpy as np

from arythma_ml.config import ML_ROOT
from arythma_ml.datasets import cinc2017
from arythma_ml.ecg_rr import ecg_rr_features
from arythma_ml.metrics import binary_metrics
from arythma_ml.rules import INSUFFICIENT, IRREGULAR, AfRule, fit_threshold
from arythma_ml.split import load_split

FEATURE = "nrmssd"
MIN_BEATS = 8


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("root", type=Path)
    parser.add_argument("--split", type=Path, default=ML_ROOT / "splits" / "cinc2017.json")
    parser.add_argument("--out", type=Path, default=ML_ROOT / "reports" / "rr_baseline_cinc.json")
    args = parser.parse_args()

    split = load_split(args.split)
    part = {rid: name for name, ids in split.items() for rid in ids}
    rows = []
    for rec in cinc2017.load(args.root):
        try:
            feats = ecg_rr_features(rec.signal, rec.fs)
        except Exception as e:  # noqa: BLE001 - NeuroKit fails on some noisy records; count them
            feats = {"error": str(e)}
        rows.append({"record": rec.record_id, "label": rec.label, "split": part.get(rec.record_id), **feats})

    train = [r for r in rows if r["split"] == "train" and "error" not in r]
    fit = fit_threshold([r[FEATURE] for r in train], [r["label"] == "A" for r in train])
    rule = AfRule({FEATURE: fit.threshold}, min_beats=MIN_BEATS)

    report = {"feature": FEATURE, "min_beats": MIN_BEATS, "fit_on_train": fit.__dict__, "splits": {}}
    for name in ("train", "val", "test"):
        part_rows = [r for r in rows if r["split"] == name]
        ok = [r for r in part_rows if "error" not in r]
        calls = [rule.classify(r) for r in ok]
        report["splits"][name] = {
            "records": len(part_rows),
            "peak_detection_errors": len(part_rows) - len(ok),
            "insufficient": sum(c == INSUFFICIENT for c in calls),
            "all_labels": binary_metrics([r["label"] == "A" for r in ok], [c == IRREGULAR for c in calls]).as_dict(),
            "excluding_noise": binary_metrics(
                [r["label"] == "A" for r, c in zip(ok, calls) if r["label"] != "~"],
                [c == IRREGULAR for r, c in zip(ok, calls) if r["label"] != "~"],
            ).as_dict(),
        }
    args.out.parent.mkdir(parents=True, exist_ok=True)
    args.out.write_text(json.dumps(report, indent=1, default=lambda v: None if isinstance(v, float) and np.isnan(v) else v) + "\n")
    print(json.dumps(report["splits"]["test"], indent=1))


if __name__ == "__main__":
    main()
