import json

import pytest

from arythma_ml.config import ML_ROOT

CONFIG = ML_ROOT / "config" / "thresholds.json"
APP = ML_ROOT.parent / "mobile" / "src" / "main" / "assets" / "models" / "thresholds.json"


@pytest.mark.skipif(not CONFIG.exists(), reason="thresholds not chosen yet")
def test_thresholds_follow_the_reports_and_the_app_copy():
    t = json.loads(CONFIG.read_text())
    rule = json.loads((ML_ROOT / "reports" / "ppi_rule_mimic.json").read_text())["rule"]
    assert t["afRule"]["thresholds"] == {"pnn50": rule["pnn50_gt"], "nrmssd": rule["nrmssd_gt"]}
    assert t["afRule"]["minBeats"] == rule["min_beats"]
    sqi = json.loads((ML_ROOT / "reports" / "sqi_loso_kaunas.json").read_text())
    assert t["afRule"]["minSqi"] == sqi["floor_fit_on_all"]
    assert t["episode"] == {"k": rule["k"], "n": rule["n"], "cooldownMin": rule["cooldown_min"]}
    assert t["motionGate"]["thresholds"]["mag_std"] > 0
    assert APP.read_text() == CONFIG.read_text()
