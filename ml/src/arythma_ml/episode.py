"""ECG-request trigger as in ``mobile/.../inference/EpisodeEngine.kt``, for simulating it on labelled windows."""

from __future__ import annotations

from collections.abc import Iterable
from dataclasses import dataclass


@dataclass(frozen=True)
class EpisodeRule:
    k: int
    n: int
    cooldown_s: float = 30 * 60
    max_span_s: float = 15 * 60


def request_times(windows: Iterable[tuple[float, bool, bool]], rule: EpisodeRule) -> list[float]:
    """Start times (s) of ECG requests from ``(start_s, scored, irregular)`` windows; unscored ones are skipped."""
    recent: list[tuple[float, bool]] = []
    last: float | None = None
    out: list[float] = []
    for t, scored, irregular in windows:
        if not scored:
            continue
        recent = [(s, p) for s, p in recent + [(t, irregular)] if t - s <= rule.max_span_s][-rule.n :]
        if sum(p for _, p in recent) >= rule.k and (last is None or t - last >= rule.cooldown_s):
            out.append(t)
            last = t
            recent = []
    return out
