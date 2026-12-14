import json

import numpy as np

from arythma_ml.golden import GOLDEN_PATH, build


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
