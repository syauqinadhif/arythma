"""Leave-one-subject-out choice of the PPI SQI floor on the Kaunas wrist PPG AF dataset → report JSON.

Per fold the floor is the one with the fewest false ECG requests per non-AF hour among those that still give
at least ``MIN_PATIENT_SENS`` of the training patients with an AF episode a request during AF. The rest of
``ppi_rule_v1`` (pNN50, nRMSSD, minimum beats, motion gate, 4 of 5) stays as in ``config/thresholds.json``.
"""

from __future__ import annotations

import argparse
import json
from pathlib import Path

import numpy as np
import pandas as pd
from eval_kaunas import episode_summary, load

from arythma_ml.config import ML_ROOT
from arythma_ml.episode import EpisodeRule
from arythma_ml.rules import load_thresholds

FLOORS = tuple(round(f, 2) for f in np.arange(0.85, 0.981, 0.01))
MIN_PATIENT_SENS = 0.95


def per_subject(d: pd.DataFrame, current: float, rule: EpisodeRule) -> pd.DataFrame:
    rows = []
    for floor in sorted({current, *FLOORS}):
        x = d.assign(scored=d.scored & (d.ppi_sqi >= floor), p=d.p & (d.ppi_sqi >= floor))
        for s, g in x.groupby("subject"):
            e = episode_summary(g, rule)
            sc = g[g.scored]
            rows.append({"floor": floor, "subject": s, "has_af": e["subjects_with_af_episode"] == 1,
                         "hit": e["subjects_with_af_episode_and_request_in_af"] == 1,
                         "episodes": e["af_episodes_min_5_min"], "episodes_hit": e["af_episodes_with_request"],
                         "false": e["subjects"][0]["false_requests"],
                         "non_af_h": float((g.y == "non_af").sum() * 30 / 3600),
                         "af_scored": int((sc.y == "af").sum()), "af_tp": int(((sc.y == "af") & sc.p).sum()),
                         "non_scored": int((sc.y == "non_af").sum()), "non_fp": int(((sc.y == "non_af") & sc.p).sum())})
    return pd.DataFrame(rows)


def totals(t: pd.DataFrame) -> dict:
    af = t[t.has_af]
    return {"patients_with_af_episode": int(len(af)), "patients_hit": int(af.hit.sum()),
            "af_episodes": int(t.episodes.sum()), "af_episodes_hit": int(t.episodes_hit.sum()),
            "false_requests_per_non_af_hour": float(t["false"].sum() / t.non_af_h.sum()),
            "window_sensitivity": float(t.af_tp.sum() / t.af_scored.sum()),
            "window_specificity": float(1 - t.non_fp.sum() / t.non_scored.sum())}


def choose(t: pd.DataFrame) -> float:
    by = t.groupby("floor").apply(lambda g: pd.Series(totals(g)), include_groups=False)
    ok = by[by.patients_hit >= MIN_PATIENT_SENS * by.patients_with_af_episode]
    return float(ok.false_requests_per_non_af_hour.idxmin())


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--windows", default=str(ML_ROOT / "data" / "kaunas_af_wrist" / "windows.csv"))
    ap.add_argument("--out", default=str(ML_ROOT / "reports" / "sqi_loso_kaunas.json"))
    a = ap.parse_args()
    t = load_thresholds(ML_ROOT / "config" / "thresholds.json")
    rule = EpisodeRule(k=t["episode"]["k"], n=t["episode"]["n"], cooldown_s=t["episode"]["cooldownMin"] * 60)
    current = float(t["afRule"]["minSqi"])
    raw = load(a.windows)
    p = per_subject(raw[raw.ecg_ok & raw.worn], current, rule)
    folds = {s: choose(p[p.subject != s]) for s in sorted(p.subject.unique())}
    held = pd.concat([p[(p.subject == s) & (p.floor == f)] for s, f in folds.items()])
    out = {
        "dataset": "Kaunas wrist PPG AF (Zenodo 10.5281/zenodo.23921320, CC BY-NC-SA 4.0)",
        "criterion": f"fewest false requests per non-AF hour with ≥ {MIN_PATIENT_SENS:.0%} of training AF patients "
                     "getting a request during AF",
        "floors_tried": list(FLOORS),
        "loso_floor_by_subject": folds,
        "loso_floor_range": [min(folds.values()), max(folds.values())],
        "loso_held_out": totals(held),
        "current_floor": current,
        "current_floor_result": totals(p[p.floor == current]),
        "floor_fit_on_all": choose(p),
        "by_floor_all_subjects": {str(f): totals(g) for f, g in p.groupby("floor")},
    }
    Path(a.out).parent.mkdir(parents=True, exist_ok=True)
    Path(a.out).write_text(json.dumps(out, indent=2) + "\n")
    print(json.dumps({k: v for k, v in out.items() if k != "by_floor_all_subjects"}, indent=2))


if __name__ == "__main__":
    main()
