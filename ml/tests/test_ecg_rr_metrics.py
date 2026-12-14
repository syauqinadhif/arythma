import math

import neurokit2 as nk
import numpy as np
import pytest

from arythma_ml.ecg_rr import ecg_rr_features, rr_ms
from arythma_ml.metrics import binary_metrics


def test_rr_from_simulated_ecg_matches_heart_rate():
    fs = 300
    ecg = nk.ecg_simulate(duration=30, sampling_rate=fs, heart_rate=75, heart_rate_std=1, random_state=42)
    rr = rr_ms(ecg, fs)
    assert 30 <= len(rr) <= 40
    assert np.median(rr) == pytest.approx(800, rel=0.05)
    feats = ecg_rr_features(ecg, fs)
    assert feats["nrmssd"] < 0.1


def test_binary_metrics():
    m = binary_metrics([True, True, False, False, False], [True, False, True, False, False])
    assert (m.tp, m.fn, m.fp, m.tn) == (1, 1, 1, 2)
    assert m.sensitivity == 0.5 and m.specificity == pytest.approx(2 / 3) and m.f1 == 0.5
    assert math.isnan(binary_metrics([False], [False]).sensitivity)
    with pytest.raises(ValueError):
        binary_metrics([True], [True, False])
