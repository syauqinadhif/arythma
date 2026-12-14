from __future__ import annotations

import json
from dataclasses import dataclass
from pathlib import Path

ML_ROOT = Path(__file__).resolve().parents[2]
SIGNAL_CONFIG_PATH = ML_ROOT / "config" / "signal_config.json"


@dataclass(frozen=True)
class SignalConfig:
    PPG_HZ: int
    ACC_HZ: int
    ECG_HZ: int
    DEEPBEAT_HZ: int
    DEEPBEAT_WINDOW_S: int
    CINC_ECG_HZ: int
    ECG_WINDOW_S: int

    @property
    def deepbeat_window_samples(self) -> int:
        return self.DEEPBEAT_HZ * self.DEEPBEAT_WINDOW_S


def load_signal_config(path: Path = SIGNAL_CONFIG_PATH) -> SignalConfig:
    return SignalConfig(**json.loads(path.read_text()))


SIGNAL = load_signal_config()
