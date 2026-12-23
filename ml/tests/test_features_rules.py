import math

import numpy as np
import pytest

from arythma_ml import features as F
from arythma_ml.rules import INSUFFICIENT, IRREGULAR, REGULAR, AfRule, MotionGate, fit_threshold


def test_rr_features_regular_vs_irregular():
    rng = np.random.default_rng(42)
    regular = 800 + rng.normal(0, 10, 40)
    irregular = rng.uniform(400, 1200, 40)
    fr, fi = F.rr_irregularity_features(regular), F.rr_irregularity_features(irregular)
    assert set(fr) == set(F.RR_FEATURES)
    assert fr["n"] == 40
    assert fi["nrmssd"] > 5 * fr["nrmssd"]
    assert fi["pnn50"] > fr["pnn50"]


def test_rr_features_known_values():
    f = F.rr_irregularity_features(np.array([800.0, 900.0, 700.0, 800.0]))
    assert f["mean_rr"] == 800
    assert f["sdnn"] == pytest.approx(np.std([800, 900, 700, 800], ddof=1))
    assert f["rmssd"] == pytest.approx(math.sqrt((100**2 + 200**2 + 100**2) / 3))
    assert f["pnn50"] == 1.0


def test_rr_features_too_short():
    f = F.rr_irregularity_features(np.array([800.0]))
    assert f["n"] == 1 and math.isnan(f["rmssd"])


def test_sample_entropy_against_brute_force():
    x = np.array([1, 2, 1, 2, 1, 2, 1, 3, 1, 2], dtype=float)
    r, m = 0.5, 2
    starts = range(len(x) - m)

    def matches(length):
        return sum(
            all(abs(x[i + k] - x[j + k]) <= r for k in range(length)) for i in starts for j in starts if i < j
        )

    assert F.sample_entropy(x, m, r) == pytest.approx(-math.log(matches(m + 1) / matches(m)))
    assert math.isnan(F.sample_entropy(np.arange(3.0)))


def test_band_energy_picks_in_band_sine():
    fs, n = 25, 625
    t = np.arange(n) / fs
    inband = np.sin(2 * np.pi * 2 * t)
    outband = np.sin(2 * np.pi * 8 * t)
    assert F.band_energy(inband, fs, 0.5, 5) == pytest.approx(0.25, rel=1e-6)
    assert F.band_energy(outband, fs, 0.5, 5) < 1e-6
    assert F.band_energy(np.zeros(0), fs, 0.5, 5) == 0


def test_motion_features_still_vs_moving():
    fs = 25
    t = np.arange(625) / fs
    still = np.tile([0.0, 0.0, 9.81], (625, 1))
    moving = still + np.stack([np.sin(2 * np.pi * 1.5 * t) * 3, np.zeros(625), np.zeros(625)], axis=1)
    fs_still, fs_moving = F.motion_features(still, fs), F.motion_features(moving, fs)
    assert fs_still["mag_mean"] == pytest.approx(9.81)
    assert fs_still["mag_std"] == pytest.approx(0, abs=1e-12)
    assert fs_moving["band_energy"] > 100 * max(fs_still["band_energy"], 1e-12)


def test_af_rule():
    rule = AfRule({"nrmssd": 0.1, "sampen": 0.5}, min_beats=10)
    assert rule.classify({"n": 5, "nrmssd": 1, "sampen": 1}) == INSUFFICIENT
    assert rule.classify({"n": 20, "nrmssd": 0.2, "sampen": 0.6}) == IRREGULAR
    assert rule.classify({"n": 20, "nrmssd": 0.2, "sampen": 0.4}) == REGULAR
    assert rule.classify({"n": 20, "nrmssd": 0.2, "sampen": math.nan}) == INSUFFICIENT


def test_af_rule_min_sqi():
    rule = AfRule({"nrmssd": 0.1}, min_beats=10, min_sqi=0.9)
    assert rule.classify({"n": 20, "nrmssd": 0.2, "sqi": 0.95}) == IRREGULAR
    assert rule.classify({"n": 20, "nrmssd": 0.2, "sqi": 0.85}) == INSUFFICIENT
    assert rule.classify({"n": 20, "nrmssd": 0.2, "sqi": math.nan}) == INSUFFICIENT
    assert rule.classify({"n": 20, "nrmssd": 0.2}) == INSUFFICIENT


def test_motion_gate():
    gate = MotionGate({"mag_std": 0.5, "band_energy": 0.1})
    assert gate.is_clean({"mag_std": 0.5, "band_energy": 0.0})
    assert not gate.is_clean({"mag_std": 0.6, "band_energy": 0.0})
    assert not gate.is_clean({"mag_std": math.nan, "band_energy": 0.0})


def test_fit_threshold_separable_and_overlap():
    fit = fit_threshold([1, 2, 3, 10, 11, 12], [False, False, False, True, True, True])
    assert 3 < fit.threshold < 10 and fit.youden_j == 1
    fit = fit_threshold([1, 5, 2, 6, float("nan")], [False, True, True, False, True])
    assert -1 <= fit.youden_j <= 1
    with pytest.raises(ValueError):
        fit_threshold([1, 2], [True, True])
