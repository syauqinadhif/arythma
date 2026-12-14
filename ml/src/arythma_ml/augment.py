"""Light ECG augmentation for training only (DEVELOPMENT-GUIDES 9.3); applied after z-scoring."""

from __future__ import annotations

from dataclasses import dataclass

import numpy as np


@dataclass(frozen=True)
class AugmentConfig:
    noise_std: float = 0.05
    scale_range: tuple[float, float] = (0.8, 1.2)
    wander_amplitude: float = 0.3
    wander_hz_range: tuple[float, float] = (0.05, 0.5)
    p: float = 0.5


def augment(x: np.ndarray, fs: float, rng: np.random.Generator, cfg: AugmentConfig = AugmentConfig()) -> np.ndarray:
    """Each of noise / amplitude scaling / baseline wander is applied independently with probability ``p``.

    Zero padding at the end (short records) is left untouched.
    """
    y = np.asarray(x, dtype=np.float64).copy()
    nz = np.flatnonzero(y)
    length = int(nz[-1]) + 1 if len(nz) else 0
    if length == 0:
        return y
    seg = y[:length]
    if rng.random() < cfg.p:
        seg *= rng.uniform(*cfg.scale_range)
    if rng.random() < cfg.p:
        t = np.arange(length) / fs
        seg += cfg.wander_amplitude * np.sin(2 * np.pi * rng.uniform(*cfg.wander_hz_range) * t + rng.uniform(0, 2 * np.pi))
    if rng.random() < cfg.p:
        seg += rng.normal(0, cfg.noise_std, size=length)
    y[:length] = seg
    return y
