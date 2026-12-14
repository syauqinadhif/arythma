import json
import re
from dataclasses import fields
from pathlib import Path

from arythma_ml.config import SIGNAL, SIGNAL_CONFIG_PATH, SignalConfig

REPO_ROOT = Path(__file__).resolve().parents[2]
SIGNAL_CONFIG_KT = next(REPO_ROOT.glob("shared/src/main/kotlin/**/SignalConfig.kt"))


def test_values_match_agents_spec() -> None:
    assert SIGNAL == SignalConfig(
        PPG_HZ=25,
        ACC_HZ=25,
        ECG_HZ=500,
        DEEPBEAT_HZ=32,
        DEEPBEAT_WINDOW_S=25,
        CINC_ECG_HZ=300,
        ECG_WINDOW_S=30,
    )
    assert SIGNAL.deepbeat_window_samples == 800


def test_json_has_exactly_the_dataclass_keys() -> None:
    keys = set(json.loads(SIGNAL_CONFIG_PATH.read_text()))
    assert keys == {f.name for f in fields(SignalConfig)}


def test_matches_kotlin_signal_config() -> None:
    source = SIGNAL_CONFIG_KT.read_text()
    kotlin = {
        name: int(value)
        for name, value in re.findall(r"const val (\w+) = (\d+)\s*$", source, flags=re.MULTILINE)
    }
    python = {f.name: getattr(SIGNAL, f.name) for f in fields(SignalConfig)}
    assert kotlin == python
