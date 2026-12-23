"""Training-free baselines: RR-irregularity AF rule and accelerometer motion gate.

Thresholds are never hard-coded: they are fitted on data (``fit_threshold``) and stored with the
dataset version in ``ml/config/thresholds.json`` once agreed (DEVELOPMENT-GUIDES 7.6).
"""

from __future__ import annotations

import json
import math
from collections.abc import Mapping, Sequence
from dataclasses import dataclass, field
from pathlib import Path

import numpy as np

IRREGULAR = "irregular"
REGULAR = "regular"
INSUFFICIENT = "insufficient"


@dataclass(frozen=True)
class AfRule:
    """Irregular when every listed feature is strictly above its threshold; ``sqi`` under ``min_sqi`` is unscored."""

    thresholds: Mapping[str, float]
    min_beats: int
    min_sqi: float = 0.0

    def classify(self, features: Mapping[str, float]) -> str:
        if features.get("n", 0) < self.min_beats:
            return INSUFFICIENT
        if self.min_sqi > 0 and not features.get("sqi", math.nan) >= self.min_sqi:
            return INSUFFICIENT
        values = [features.get(k, math.nan) for k in self.thresholds]
        if any(math.isnan(v) for v in values):
            return INSUFFICIENT
        above = all(v > t for v, t in zip(values, self.thresholds.values()))
        return IRREGULAR if above else REGULAR


@dataclass(frozen=True)
class MotionGate:
    """Clean when every listed feature is at or below its threshold."""

    thresholds: Mapping[str, float] = field(default_factory=dict)

    def is_clean(self, features: Mapping[str, float]) -> bool:
        values = [features.get(k, math.nan) for k in self.thresholds]
        if any(math.isnan(v) for v in values):
            return False
        return all(v <= t for v, t in zip(values, self.thresholds.values()))


@dataclass(frozen=True)
class ThresholdFit:
    threshold: float
    sensitivity: float
    specificity: float
    youden_j: float


def fit_threshold(values: Sequence[float], positive: Sequence[bool]) -> ThresholdFit:
    """Cut maximising Youden's J for the rule ``value > threshold`` ⇒ positive (NaNs ignored)."""
    v = np.asarray(values, dtype=np.float64)
    y = np.asarray(positive, dtype=bool)
    keep = ~np.isnan(v)
    v, y = v[keep], y[keep]
    if y.all() or (~y).all():
        raise ValueError("need both classes to fit a threshold")
    uniq = np.unique(v)
    cuts = np.concatenate([[uniq[0] - 1.0], (uniq[:-1] + uniq[1:]) / 2])
    best: ThresholdFit | None = None
    for c in cuts:
        pred = v > c
        sens = float((pred & y).sum() / y.sum())
        spec = float((~pred & ~y).sum() / (~y).sum())
        fit = ThresholdFit(float(c), sens, spec, sens + spec - 1)
        if best is None or fit.youden_j > best.youden_j:
            best = fit
    assert best is not None
    return best


def load_thresholds(path: str | Path) -> dict:
    return json.loads(Path(path).read_text())
