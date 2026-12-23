"""Choose the PPI irregularity rule on MIMIC PERform AF with leave-one-subject-out checks → report + thresholds.

Criteria, all on AF windows so the cuts never trade away AF for specificity on ICU data:
SQI floor at the 5th percentile (drop malformed pulses), pNN50 cut at the 5th percentile, then an nRMSSD floor
at the 1st percentile to reject jitter-only windows. Stage 1 only asks for an ECG, which then decides.
"""

from __future__ import annotations

import argparse
import json
from pathlib import Path

import numpy as np
import pandas as pd
from sklearn.metrics import roc_auc_score

from arythma_ml.config import ML_ROOT
from arythma_ml.episode import EpisodeRule, request_times

SQI_AF_PERCENTILE = 5.0
PNN50_AF_PERCENTILE = 5.0
NRMSSD_AF_PERCENTILE = 1.0
MIN_BEATS = 15
WINDOW_S = 30
K, N = 4, 5
COOLDOWN_MIN = 30
FEATURES = ("ppi_pnn50", "ppi_nrmssd", "ppi_cov", "ppi_rmssd", "ppi_sampen", "ppi_sqi")


def fit(d: pd.DataFrame) -> tuple[float, float, float]:
    af = d[d.y]
    sqi = float(np.percentile(af.ppi_sqi.dropna(), SQI_AF_PERCENTILE))
    ok = af[af.ppi_sqi >= sqi]
    return (sqi, float(np.percentile(ok.ppi_pnn50, PNN50_AF_PERCENTILE)),
            float(np.percentile(ok.ppi_nrmssd, NRMSSD_AF_PERCENTILE)))


def apply(d: pd.DataFrame, t: tuple[float, float, float]) -> pd.DataFrame:
    return d.assign(scored=d.ppi_sqi >= t[0], p=(d.ppi_sqi >= t[0]) & (d.ppi_pnn50 > t[1]) & (d.ppi_nrmssd > t[2]))


def episodes(d: pd.DataFrame, k: int, n: int) -> pd.DataFrame:
    rule = EpisodeRule(k=k, n=n, cooldown_s=COOLDOWN_MIN * 60)
    rows = []
    for s, x in d.sort_values("w").groupby("subject"):
        req = request_times(zip(x.w * WINDOW_S, x.scored, x.p), rule)
        rows.append({"subject": s, "af": bool(x.y.iloc[0]), "requests": len(req),
                     "first_request_min": req[0] / 60 if req else None,
                     "hours": len(x) * WINDOW_S / 3600, "flagged": float(x.p.mean())})
    return pd.DataFrame(rows)


def episode_summary(subj: pd.DataFrame) -> dict:
    af, non = subj[subj.af], subj[~subj.af]
    return {"af_subjects_with_ecg_request": int((af.requests > 0).sum()), "af_subjects": int(len(af)),
            "af_first_request_min_median": float(af.first_request_min.dropna().median()),
            "non_af_false_requests_per_hour": float(non.requests.sum() / non.hours.sum()),
            "non_af_subjects_with_request": sorted(non[non.requests > 0].subject.tolist())}


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--windows", default=str(ML_ROOT / "data" / "mimic_perform_af" / "windows.csv"))
    ap.add_argument("--out", default=str(ML_ROOT / "reports" / "ppi_rule_mimic.json"))
    a = ap.parse_args()
    raw = pd.read_csv(a.windows)
    d = raw[(raw.nan_frac == 0) & (raw.ppi_n >= MIN_BEATS)].copy()
    d["y"] = d.label == "AF"
    beat = raw[raw.nan_frac == 0].assign(sens=lambda x: x.matched / x.ecg_beats, ppv=lambda x: x.matched / x.ppg_peaks)
    beat_q = {g: {"sensitivity_median": float(x.sens.median()), "ppv_median": float(x.ppv.median()),
                  "hr_abs_err_bpm_median": float((60000 / x.ppi_mean_rr - 60000 / x.rr_mean_rr).abs().median())}
              for g, x in beat.groupby("label")}
    auc = {f: float(roc_auc_score(d.dropna(subset=[f]).y, d.dropna(subset=[f])[f])) for f in FEATURES}
    folds = []
    for s in d.subject.unique():
        t = fit(d[d.subject != s])
        folds.append((apply(d[d.subject == s], t), t))
    loso = pd.concat(f[0] for f in folds)
    sc = loso[loso.scored]
    final = fit(d)
    grid = {f"{k}/{N}": episode_summary(episodes(loso, k, N)) for k in range(2, N + 1)}
    out = {
        "dataset": "MIMIC PERform AF v2.0 (Zenodo 10.5281/zenodo.15906524), PPG decimated 125→25 Hz",
        "windows": int(len(d)), "af_windows": int(d.y.sum()), "subjects": int(d.subject.nunique()),
        "beat_detection_vs_ecg": beat_q,
        "auc_window": auc,
        "rule": {"min_sqi": final[0], "pnn50_gt": final[1], "nrmssd_gt": final[2], "min_beats": MIN_BEATS,
                 "k": K, "n": N, "cooldown_min": COOLDOWN_MIN},
        "loso_threshold_range": {name: [min(f[1][i] for f in folds), max(f[1][i] for f in folds)]
                                 for i, name in enumerate(("min_sqi", "pnn50", "nrmssd"))},
        "loso_window": {"scored_fraction_af": float(loso[loso.y].scored.mean()),
                        "scored_fraction_non_af": float(loso[~loso.y].scored.mean()),
                        "sensitivity_scored": float((sc.p & sc.y).sum() / sc.y.sum()),
                        "specificity_scored": float((~sc.p & ~sc.y).sum() / (~sc.y).sum())},
        "loso_episode_by_k_of_n": grid,
        "loso_subject": grid[f"{K}/{N}"],
    }
    Path(a.out).parent.mkdir(parents=True, exist_ok=True)
    Path(a.out).write_text(json.dumps(out, indent=2) + "\n")
    print(json.dumps(out, indent=2))


if __name__ == "__main__":
    main()
