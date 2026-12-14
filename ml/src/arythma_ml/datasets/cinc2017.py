"""PhysioNet/CinC Challenge 2017 (single-lead ECG, 300 Hz, labels N/A/O/~).

The dataset has no patient identifiers, so each record is treated as its own subject.
"""

from __future__ import annotations

import csv
from collections.abc import Iterator
from pathlib import Path

import numpy as np
import wfdb

from arythma_ml.datasets.record import Record

FS = 300
LABELS = ("N", "A", "O", "~")
REFERENCE_CANDIDATES = ("REFERENCE-v3.csv", "REFERENCE.csv")


def find_reference(root: Path) -> Path:
    for name in REFERENCE_CANDIDATES:
        if (root / name).exists():
            return root / name
    raise FileNotFoundError(f"none of {REFERENCE_CANDIDATES} in {root}")


def read_reference(path: Path) -> dict[str, str]:
    with path.open(newline="") as f:
        rows = {row[0].strip(): row[1].strip() for row in csv.reader(f) if row}
    bad = {r: lab for r, lab in rows.items() if lab not in LABELS}
    if bad:
        raise ValueError(f"unknown labels in {path.name}: {sorted(set(bad.values()))}")
    return rows


def load(root: str | Path, reference: str | Path | None = None) -> Iterator[Record]:
    """Yield records listed in the reference file (``REFERENCE-v3.csv`` preferred) from ``training2017/``."""
    root = Path(root)
    labels = read_reference(Path(reference) if reference else find_reference(root))
    for record_id, label in sorted(labels.items()):
        rec = wfdb.rdrecord(str(root / record_id))
        if int(rec.fs) != FS:
            raise ValueError(f"{record_id}: expected {FS} Hz, got {rec.fs}")
        yield Record(
            signal=np.asarray(rec.p_signal[:, 0], dtype=np.float64),
            fs=FS,
            label=label,
            subject_id=record_id,
            record_id=record_id,
        )
