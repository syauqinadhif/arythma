"""Write ml/config/thresholds.json and its byte-identical app copy from the fitting reports."""

from __future__ import annotations

import argparse
import json
from pathlib import Path

from arythma_ml.config import ML_ROOT

APP_COPY = ML_ROOT.parent / "mobile" / "src" / "main" / "assets" / "models" / "thresholds.json"
CONFIG = ML_ROOT / "config" / "thresholds.json"


def build(rule_report: dict, gate_report: dict, sqi_report: dict, mag_std: float, date: str) -> dict:
    r = rule_report["rule"]
    return {
        "source": "ppi_rule_v1: MIMIC PERform AF (rule) + PPG-DaLiA (gate) + Kaunas wrist AF (SQI, LOSO), "
                  "see ml/reports/, ADR-024 and ADR-029",
        "created": date,
        "afRule": {"thresholds": {"pnn50": r["pnn50_gt"], "nrmssd": r["nrmssd_gt"]}, "minBeats": r["min_beats"],
                   "minSqi": sqi_report["floor_fit_on_all"]},
        "motionGate": {"thresholds": {"mag_std": mag_std}},
        "episode": {"k": r["k"], "n": r["n"], "cooldownMin": r["cooldown_min"]},
        "datasets": [rule_report["dataset"], gate_report["dataset"], sqi_report["dataset"]],
    }


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--mag-std", type=float, required=True)
    ap.add_argument("--date", required=True)
    a = ap.parse_args()
    rule = json.loads((ML_ROOT / "reports" / "ppi_rule_mimic.json").read_text())
    gate = json.loads((ML_ROOT / "reports" / "motion_gate_dalia.json").read_text())
    sqi = json.loads((ML_ROOT / "reports" / "sqi_loso_kaunas.json").read_text())
    text = json.dumps(build(rule, gate, sqi, a.mag_std, a.date), indent=2) + "\n"
    for p in (CONFIG, APP_COPY):
        p.parent.mkdir(parents=True, exist_ok=True)
        p.write_text(text)
        print("wrote", p)


if __name__ == "__main__":
    main()
