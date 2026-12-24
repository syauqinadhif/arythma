"""Out-of-sample check of ``ppi_rule_v1`` as fitted on MIMIC (ADR-024) on the Kaunas wrist AF dataset → JSON.

Nothing is fitted here. Window labels come from the Holter's beat-wise AF annotation; ECG requests are
simulated with the app's 4-of-5 trigger over each patient's worn time.
"""

from __future__ import annotations

import argparse
import json
from pathlib import Path

import numpy as np
import pandas as pd

from arythma_ml.config import ML_ROOT
from arythma_ml.episode import EpisodeRule, request_times

WINDOW_S = 30
AF_MIN_FRAC = 0.9
NON_AF_MAX_FRAC = 0.1
MAX_ECG_RR_S = 3.0
AF_EPISODE_MIN_S = 5 * 60
EPISODE_GAP_S = 30 * 60
SQI_SWEEP = (0.90, 0.93, 0.95)


def load(path: str) -> pd.DataFrame:
    d = pd.read_csv(path, keep_default_na=False, na_values=[""], dtype={"subject": str, "call": str})
    d["call"] = d.call.fillna("")
    d["ecg_ok"] = d.af_frac.notna() & (d.ecg_max_rr_s <= MAX_ECG_RR_S)
    d["worn"] = d.ppg_saturated == 0
    d["y"] = np.select([d.af_frac >= AF_MIN_FRAC, d.af_frac <= NON_AF_MAX_FRAC], ["af", "non_af"], "mixed")
    return d


def mimic_rule() -> dict:
    """``ppi_rule_v1`` as fitted on MIMIC (ADR-024), so this check stays fixed when the app's floor changes."""
    return json.loads((ML_ROOT / "reports" / "ppi_rule_mimic.json").read_text())["rule"]


def with_rule(d: pd.DataFrame, rule: dict, min_sqi: float) -> pd.DataFrame:
    """``AfRule.classify`` behind the motion gate, vectorised: ``scored`` is regular or irregular."""
    scored = ((d.clean == 1) & (d.ppi_n >= rule["min_beats"]) & (d.ppi_sqi >= min_sqi)
              & d.ppi_pnn50.notna() & d.ppi_nrmssd.notna())
    return d.assign(scored=scored, p=scored & (d.ppi_pnn50 > rule["pnn50_gt"]) & (d.ppi_nrmssd > rule["nrmssd_gt"]))


def window_summary(d: pd.DataFrame) -> dict:
    out = {}
    for y in ("af", "non_af"):
        g = d[d.y == y]
        out[y] = {"windows": int(len(g)), "hours": len(g) * WINDOW_S / 3600,
                  "clean_fraction": float(g.clean.mean()), "scored_fraction": float(g.scored.mean()),
                  "irregular_fraction_of_scored": float(g[g.scored].p.mean())}
    sc = d[d.scored & (d.y != "mixed")]
    out["sensitivity_scored"] = float(sc[sc.y == "af"].p.mean())
    out["specificity_scored"] = float(1 - sc[sc.y == "non_af"].p.mean())
    return out


def af_episodes(g: pd.DataFrame) -> list[tuple[float, float]]:
    """AF stretches with at least ``AF_EPISODE_MIN_S`` of AF windows; a non-AF window or a long gap ends one."""
    out, start, last, n = [], None, None, 0
    for t, y in zip(g.t_s, g.y):
        if start is not None and (y == "non_af" or t - last > EPISODE_GAP_S):
            out += [(start, last + WINDOW_S)] if n * WINDOW_S >= AF_EPISODE_MIN_S else []
            start, n = None, 0
        if y == "af":
            start = t if start is None else start
            last, n = t, n + 1
    out += [(start, last + WINDOW_S)] if start is not None and n * WINDOW_S >= AF_EPISODE_MIN_S else []
    return out


def episode_summary(d: pd.DataFrame, rule: EpisodeRule) -> dict:
    per, eps, delays = [], 0, []
    hit = 0
    for s, g in d.sort_values("t_s").groupby("subject"):
        req = np.array(request_times(zip(g.t_s, g.scored, g.p), rule))
        at = g.set_index("t_s").y
        lab = at.reindex(req).to_numpy() if len(req) else np.array([])
        non_af_h = float((g.y == "non_af").sum() * WINDOW_S / 3600)
        false = int((lab == "non_af").sum())
        ep = af_episodes(g)
        eps += len(ep)
        for a, b in ep:
            inside = req[(req >= a) & (req < b)]
            if len(inside):
                hit += 1
                delays.append((inside[0] - a) / 60)
        per.append({"subject": s, "worn_hours": len(g) * WINDOW_S / 3600,
                    "af_hours": float((g.y == "af").sum() * WINDOW_S / 3600),
                    "requests": int(len(req)), "requests_in_af": int((lab == "af").sum()), "false_requests": false,
                    "false_requests_per_non_af_hour": false / non_af_h if non_af_h else None, "af_episodes": len(ep)})
    p = pd.DataFrame(per)
    non_af_h = float((d.y == "non_af").sum() * WINDOW_S / 3600)
    af_subjects = p[p.af_episodes > 0]
    return {"af_episodes_min_5_min": eps, "af_episodes_with_request": hit,
            "subjects_with_af_episode": int(len(af_subjects)),
            "subjects_with_af_episode_and_request_in_af": int((af_subjects.requests_in_af > 0).sum()),
            "first_request_min_median": float(np.median(delays)) if delays else None,
            "false_requests_per_non_af_hour": float(p.false_requests.sum() / non_af_h),
            "false_requests_per_non_af_hour_by_subject_median":
                float(p.false_requests_per_non_af_hour.dropna().median()),
            "subjects": per}


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--windows", default=str(ML_ROOT / "data" / "kaunas_af_wrist" / "windows.csv"))
    ap.add_argument("--out", default=str(ML_ROOT / "reports" / "ppi_rule_kaunas.json"))
    a = ap.parse_args()
    r = mimic_rule()
    rule = EpisodeRule(k=r["k"], n=r["n"], cooldown_s=r["cooldown_min"] * 60)
    raw = load(a.windows)
    base = raw[raw.ecg_ok & raw.worn]
    d = with_rule(base, r, r["min_sqi"])
    sweep = {}
    for floor in SQI_SWEEP:
        x = with_rule(base, r, floor)
        e = episode_summary(x, rule)
        sweep[str(floor)] = {"window": window_summary(x)} | {k: v for k, v in e.items() if k != "subjects"}
    out = {
        "dataset": "Kaunas wrist PPG AF (Zenodo 10.5281/zenodo.23921320, CC BY-NC-SA 4.0), "
                   "PPG 100→25 Hz, ACC 50→25 Hz",
        "method": "ppi_rule_v1 as fitted on MIMIC (reports/ppi_rule_mimic.json) behind the mag_std gate, unchanged",
        "labels": {"af_min_frac": AF_MIN_FRAC, "non_af_max_frac": NON_AF_MAX_FRAC, "max_ecg_rr_s": MAX_ECG_RR_S},
        "windows_total": int(len(raw)), "windows_with_ecg": int(raw.ecg_ok.sum()),
        "windows_with_ecg_and_worn": int(len(d)), "subjects": int(d.subject.nunique()),
        "window": window_summary(d),
        "ecg_rr_reference": window_summary(d.assign(
            scored=(d.rr_n >= r["min_beats"]) & (d.y != "mixed"),
            p=(d.rr_pnn50 > r["pnn50_gt"]) & (d.rr_nrmssd > r["nrmssd_gt"]))),
        "episode": episode_summary(d, rule),
        "exploratory_sqi_floor_not_adopted": sweep,
    }
    Path(a.out).parent.mkdir(parents=True, exist_ok=True)
    Path(a.out).write_text(json.dumps(out, indent=2) + "\n")
    brief = out | {"episode": {k: v for k, v in out["episode"].items() if k != "subjects"}}
    print(json.dumps(brief, indent=2))


if __name__ == "__main__":
    main()
