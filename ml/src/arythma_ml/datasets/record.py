from __future__ import annotations

from dataclasses import dataclass, field

import numpy as np


@dataclass
class Record:
    signal: np.ndarray
    fs: int
    label: str | None
    subject_id: str
    record_id: str
    extra: dict = field(default_factory=dict)
