"""PPG-DaLiA (Reiss et al. 2019): wrist BVP 64 Hz + ACC 32 Hz per subject, activity labels 4 Hz.

Layout assumed from the dataset readme: ``PPG_FieldStudy/S<n>/S<n>.pkl`` holding
``signal.wrist.BVP``, ``signal.wrist.ACC`` and ``activity``. Verify on the real files.
"""

from __future__ import annotations

import pickle
from collections.abc import Iterator
from pathlib import Path

import numpy as np

from arythma_ml.datasets.record import Record

BVP_HZ = 64
ACC_HZ = 32
ACTIVITY_HZ = 4
ACC_UNIT_G = 1 / 64
ACTIVITIES = {
    0: "transient",
    1: "sitting",
    2: "stairs",
    3: "table_soccer",
    4: "cycling",
    5: "driving",
    6: "lunch",
    7: "walking",
    8: "working",
}


def load_subject(pkl: Path) -> Record:
    with pkl.open("rb") as f:
        data = pickle.load(f, encoding="latin1")
    wrist = data["signal"]["wrist"]
    subject = str(data.get("subject", pkl.stem))
    return Record(
        signal=np.asarray(wrist["BVP"], dtype=np.float64).reshape(-1),
        fs=BVP_HZ,
        label=None,
        subject_id=subject,
        record_id=subject,
        extra={
            "acc": np.asarray(wrist["ACC"], dtype=np.float64) * ACC_UNIT_G,
            "acc_fs": ACC_HZ,
            "activity": np.asarray(data["activity"]).reshape(-1).astype(int),
            "activity_fs": ACTIVITY_HZ,
        },
    )


def load(root: str | Path) -> Iterator[Record]:
    for pkl in sorted(Path(root).glob("S*/S*.pkl"), key=lambda p: int(p.stem[1:])):
        yield load_subject(pkl)
