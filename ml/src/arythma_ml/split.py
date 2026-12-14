"""Subject-level train/val/test split; windows of one subject never cross splits."""

from __future__ import annotations

import json
from collections import Counter, defaultdict
from collections.abc import Iterable, Mapping
from pathlib import Path

import numpy as np

from arythma_ml import SEED

SPLITS = ("train", "val", "test")


def subject_labels(pairs: Iterable[tuple[str, str]]) -> dict[str, str]:
    """Most common label per subject (ties broken by label name) from ``(subject_id, label)`` pairs."""
    counts: dict[str, Counter] = defaultdict(Counter)
    for subject, label in pairs:
        counts[subject][label] += 1
    return {s: sorted(c.items(), key=lambda kv: (-kv[1], kv[0]))[0][0] for s, c in counts.items()}


def split_subjects(
    labels: Mapping[str, str],
    fractions: tuple[float, float, float] = (0.7, 0.15, 0.15),
    seed: int = SEED,
) -> dict[str, list[str]]:
    """Stratified by subject label; each label group is shuffled and cut by ``fractions``."""
    if len(fractions) != 3 or any(f < 0 for f in fractions) or not np.isclose(sum(fractions), 1.0):
        raise ValueError("fractions must be three non-negative numbers summing to 1")
    rng = np.random.default_rng(seed)
    out: dict[str, list[str]] = {name: [] for name in SPLITS}
    by_label: dict[str, list[str]] = defaultdict(list)
    for subject, label in labels.items():
        by_label[label].append(subject)
    for label in sorted(by_label):
        subjects = sorted(by_label[label])
        rng.shuffle(subjects)
        n = len(subjects)
        n_train = int(round(fractions[0] * n))
        n_val = int(round(fractions[1] * n))
        out["train"] += subjects[:n_train]
        out["val"] += subjects[n_train : n_train + n_val]
        out["test"] += subjects[n_train + n_val :]
    return {name: sorted(ids) for name, ids in out.items()}


def save_split(split: Mapping[str, list[str]], path: str | Path, meta: Mapping | None = None) -> None:
    path = Path(path)
    path.parent.mkdir(parents=True, exist_ok=True)
    body = {"seed": SEED, **(meta or {}), **{name: list(split[name]) for name in SPLITS}}
    path.write_text(json.dumps(body, indent=1) + "\n")


def load_split(path: str | Path) -> dict[str, list[str]]:
    body = json.loads(Path(path).read_text())
    return {name: list(body[name]) for name in SPLITS}


def assert_disjoint(split: Mapping[str, list[str]]) -> None:
    seen: dict[str, str] = {}
    for name in SPLITS:
        for subject in split[name]:
            if subject in seen:
                raise AssertionError(f"subject {subject} in both {seen[subject]} and {name}")
            seen[subject] = name
