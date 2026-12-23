import json

import numpy as np

from arythma_ml.golden import FEATURES_GOLDEN_PATH, GOLDEN_PATH, build, build_features


def test_committed_golden_matches_current_code():
    committed = json.loads(GOLDEN_PATH.read_text())
    fresh = json.loads(json.dumps(build()))
    assert committed["version"] == fresh["version"]
    assert committed["filters"] == fresh["filters"]
    assert len(committed["cases"]) == len(fresh["cases"])
    for old, new in zip(committed["cases"], fresh["cases"]):
        assert (old["fn"], old["args"]) == (new["fn"], new["args"])
        np.testing.assert_allclose(old["input"], new["input"], rtol=1e-10, atol=1e-12)
        np.testing.assert_allclose(old["output"], new["output"], rtol=1e-9, atol=1e-10)


def test_committed_feature_golden_matches_current_code():
    committed = json.loads(FEATURES_GOLDEN_PATH.read_text())
    fresh = json.loads(json.dumps(build_features()))
    assert {k: v for k, v in committed.items() if k != "cases"} == {k: v for k, v in fresh.items() if k != "cases"}
    for old, new in zip(committed["cases"], fresh["cases"], strict=True):
        assert (old["fn"], old["name"], old.get("keys")) == (new["fn"], new["name"], new.get("keys"))
        np.testing.assert_allclose(old["input"], new["input"], rtol=1e-10)
        as_float = lambda xs: np.array([np.nan if v is None else v for v in xs], dtype=float)  # noqa: E731
        np.testing.assert_allclose(as_float(old["output"]), as_float(new["output"]), rtol=1e-9, equal_nan=True)


def test_committed_ppg_golden_matches_current_code():
    from arythma_ml.golden import PPG_GOLDEN_PATH, build_ppg

    committed = json.loads(PPG_GOLDEN_PATH.read_text())
    fresh = json.loads(json.dumps(build_ppg()))
    assert {k: v for k, v in committed.items() if k != "cases"} == {k: v for k, v in fresh.items() if k != "cases"}
    for old, new in zip(committed["cases"], fresh["cases"], strict=True):
        assert (old["name"], old["args"], old["peak_indices"], old["artifact"]) == (
            new["name"], new["args"], new["peak_indices"], new["artifact"])
        np.testing.assert_allclose(old["beat_times_s"], new["beat_times_s"], rtol=1e-9)
        np.testing.assert_allclose(old["ppi_ms"], new["ppi_ms"], rtol=1e-9)
