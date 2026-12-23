"""PPG-DaLiA (Reiss et al. 2019, CC BY 4.0): wrist BVP 64 Hz + ACC 32 Hz, ECG-derived HR, activity labels.

Layout: ``PPG_FieldStudy/S<n>/S<n>.pkl``. The pickles are read with a whitelist unpickler (numpy arrays and
plain containers only), so a tampered file cannot run code.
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
CHEST_HZ = 700
LABEL_WINDOW_S = 8
LABEL_SHIFT_S = 2
# The pickles already hold g (|a| ≈ 1 at rest, checked on S6); only the raw E4 CSVs are in 1/64 g.
ACC_UNIT_G = 1.0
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

_ALLOWED = {
    ("numpy", "ndarray"),
    ("numpy", "dtype"),
    ("numpy.core.multiarray", "_reconstruct"),
    ("numpy.core.multiarray", "scalar"),
    ("numpy._core.multiarray", "_reconstruct"),
    ("numpy._core.multiarray", "scalar"),
    ("numpy._core.numeric", "_frombuffer"),
    ("builtins", "dict"),
    ("builtins", "list"),
    ("collections", "OrderedDict"),
}


class _SafeUnpickler(pickle.Unpickler):
    def find_class(self, module: str, name: str):
        if (module, name) not in _ALLOWED:
            raise pickle.UnpicklingError(f"refusing {module}.{name}")
        if module == "numpy.core.multiarray":
            module = "numpy._core.multiarray" if hasattr(np, "_core") else module
        return super().find_class(module, name)


def safe_load(path: Path) -> dict:
    with path.open("rb") as f:
        return _SafeUnpickler(f, encoding="latin1").load()


def load_subject(pkl: Path) -> Record:
    data = safe_load(pkl)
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
            "hr_ref_bpm": np.asarray(data["label"], dtype=np.float64).reshape(-1),
            "r_peaks_s": np.asarray(data.get("rpeaks", []), dtype=np.float64).reshape(-1) / CHEST_HZ,
        },
    )


def load(root: str | Path) -> Iterator[Record]:
    for pkl in sorted(Path(root).glob("S*/S*.pkl"), key=lambda p: int(p.stem[1:])):
        yield load_subject(pkl)
