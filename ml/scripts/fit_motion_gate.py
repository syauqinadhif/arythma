"""Choose the accelerometer motion gate on PPG-DaLiA (healthy, free-living) → report.

Every DaLiA subject is in sinus rhythm, so any window the AF rule flags is a false alarm. For each mag_std cut we
report the share of windows kept, the false-flag rate, simulated false ECG requests per hour and the same rule
applied to chest-ECG RR intervals, which separates PPG timing error from true sinus irregularity.
"""

from __future__ import annotations

import argparse
import json
import shutil
import tempfile
import zipfile
from pathlib import Path

import numpy as np
import pandas as pd
from scipy.signal import butter, resample_poly, sosfiltfilt
from scipy.stats import skew

from arythma_ml import ppg
from arythma_ml.config import ML_ROOT
from arythma_ml.datasets import ppg_dalia as dl
from arythma_ml.episode import EpisodeRule, request_times
from arythma_ml.features import RR_FEATURES, motion_features, rr_irregularity_features

FS = 25
WINDOW_S = 30
G = 9.81
REST = ("sitting", "working", "driving", "lunch")


def upstroke_skew(x: np.ndarray) -> float:
    y = sosfiltfilt(butter(2, [0.5, 8.0], btype="band", fs=FS, output="sos"), x - x.mean())
    return float(skew(np.diff(y)))


def windows(rec) -> list[dict]:
    bvp = resample_poly(rec.signal, FS, dl.BVP_HZ)
    acc = np.stack([resample_poly(rec.extra["acc"][:, i], FS, dl.ACC_HZ) for i in range(3)], 1) * G
    act = rec.extra["activity"]
    hr = rec.extra["hr_ref_bpm"]
    r_all = rec.extra["r_peaks_s"]
    n = min(len(bvp), len(acc)) // (FS * WINDOW_S)
    invert = upstroke_skew(bvp[: FS * 600]) < 0
    out = []
    for w in range(n):
        s, e = w * FS * WINDOW_S, (w + 1) * FS * WINDOW_S
        t0, t1 = w * WINDOW_S, (w + 1) * WINDOW_S
        b = ppg.beats(bvp[s:e], FS, invert)
        f = rr_irregularity_features(ppg.ppi_ms(b))
        fe = rr_irregularity_features(np.diff(r_all[(r_all >= t0) & (r_all < t1)]) * 1000.0)
        li = [i for i in range(len(hr)) if i * dl.LABEL_SHIFT_S >= t0 and i * dl.LABEL_SHIFT_S + dl.LABEL_WINDOW_S <= t1]
        a = act[t0 * dl.ACTIVITY_HZ : t1 * dl.ACTIVITY_HZ]
        out.append({
            "subject": rec.subject_id, "w": w, "invert": invert,
            "activity": dl.ACTIVITIES.get(int(np.bincount(a).argmax()) if len(a) else 0, "transient"),
            **motion_features(acc[s:e], FS), **{k: f[k] for k in RR_FEATURES}, "sqi": b.sqi,
            **{f"ecg_{k}": fe[k] for k in ("n", "pnn50", "nrmssd")},
            "hr_ppi": 60000 / f["mean_rr"] if f["n"] >= 2 else np.nan,
            "hr_ref": float(hr[li].mean()) if li else np.nan,
        })
    return out


def extract(zip_path: Path) -> pd.DataFrame:
    rows = []
    with zipfile.ZipFile(zip_path) as z:
        names = sorted((n for n in z.namelist() if n.endswith(".pkl")), key=lambda n: int(Path(n).stem[1:]))
        for name in names:
            tmp = Path(tempfile.mkdtemp(dir=zip_path.parent))
            try:
                rec = dl.load_subject(Path(z.extract(name, tmp)))
                rows += windows(rec)
                print(rec.subject_id, "done", flush=True)
            finally:
                shutil.rmtree(tmp)
    return pd.DataFrame(rows)


def label(d: pd.DataFrame, rule: dict) -> pd.DataFrame:
    def irregular(p: str) -> pd.Series:
        return (d[f"{p}pnn50"] > rule["pnn50_gt"]) & (d[f"{p}nrmssd"] > rule["nrmssd_gt"])

    scorable = (d.n >= rule["min_beats"]) & (d.sqi >= rule["min_sqi"])
    return d.assign(scorable=scorable, flagged=scorable & irregular(""),
                    flagged_no_sqi=(d.n >= rule["min_beats"]) & irregular(""),
                    ecg_scorable=d.ecg_n >= rule["min_beats"],
                    ecg_flagged=(d.ecg_n >= rule["min_beats"]) & irregular("ecg_"),
                    hr_err=(d.hr_ppi - d.hr_ref).abs())


def requests_per_hour(d: pd.DataFrame, cut: float, rule: dict) -> float:
    ep = EpisodeRule(k=rule["k"], n=rule["n"], cooldown_s=rule["cooldown_min"] * 60)
    total = 0
    for _, x in d.sort_values("w").groupby("subject"):
        total += len(request_times(zip(x.w * WINDOW_S, x.scorable & (x.mag_std <= cut), x.flagged), ep))
    return total / (len(d) * WINDOW_S / 3600)


def rate(s: pd.Series) -> float:
    return float(s.mean()) if len(s) else float("nan")


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--zip", default=str(ML_ROOT / "data" / "ppg_dalia" / "raw" / "data.zip"))
    ap.add_argument("--rule", default=str(ML_ROOT / "reports" / "ppi_rule_mimic.json"))
    ap.add_argument("--out", default=str(ML_ROOT / "reports" / "motion_gate_dalia.json"))
    ap.add_argument("--csv", default=str(ML_ROOT / "data" / "ppg_dalia" / "windows.csv"))
    ap.add_argument("--reuse-csv", action="store_true", help="skip the pickles and reread --csv")
    a = ap.parse_args()
    rule = json.loads(Path(a.rule).read_text())["rule"]
    if a.reuse_csv:
        d = pd.read_csv(a.csv)
    else:
        d = extract(Path(a.zip))
        d.to_csv(a.csv, index=False)
    d = label(d, rule)
    cuts = sorted({0.1, 0.2, 0.3, 0.4, 0.5, 0.75, 1.0, 1.5, 2.0, float(d.mag_std.max())})
    curve = []
    for c in cuts:
        k = d[d.mag_std <= c]
        sc = k[k.scorable]
        curve.append({"mag_std_le": c, "kept": len(k) / len(d), "scored": len(sc) / len(d),
                      "false_flag_rate": rate(sc.flagged), "false_flag_rate_without_sqi": rate(k[k.n >= rule["min_beats"]].flagged_no_sqi),
                      "ecg_rr_flag_rate": rate(k[k.ecg_scorable].ecg_flagged),
                      "false_ecg_requests_per_hour": requests_per_hour(d, c, rule),
                      "hr_err_median_bpm": float(sc.hr_err.median()) if len(sc) else float("nan")})
    by_act = d.groupby("activity").apply(lambda x: pd.Series({
        "windows": len(x), "mag_std_median": x.mag_std.median(), "mag_std_p90": x.mag_std.quantile(0.9),
        "scored": x.scorable.mean(), "false_flag_rate": rate(x[x.scorable].flagged),
        "false_flag_rate_without_sqi": rate(x[x.n >= rule["min_beats"]].flagged_no_sqi),
        "ecg_rr_flag_rate": rate(x[x.ecg_scorable].ecg_flagged), "hr_err_median": x.hr_err.median()}), include_groups=False)
    out = {"dataset": "PPG-DaLiA (UCI 495), wrist BVP 64→25 Hz, ACC 32→25 Hz in m/s², chest-ECG R-peaks",
           "subjects": int(d.subject.nunique()), "windows": int(len(d)),
           "bvp_inverted_subjects": int(d.groupby("subject").invert.first().sum()),
           "rule": rule, "curve": curve, "by_activity": json.loads(by_act.round(4).to_json(orient="index"))}
    Path(a.out).write_text(json.dumps(out, indent=2) + "\n")
    print(pd.DataFrame(curve).round(3).to_string(index=False))
    print(by_act.round(3).to_string())


if __name__ == "__main__":
    main()
