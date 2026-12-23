"""MIMIC PERform AF (Charlton et al. 2022, ODbL): 20 min of fingertip PPG + ECG at 125 Hz, 19 AF / 16 non-AF ICU subjects.

Zenodo 10.5281/zenodo.15906524, files ``mimic_perform_af_wfdb.zip`` and ``mimic_perform_non_af_wfdb.zip``.
"""

from __future__ import annotations

from collections.abc import Iterator
from pathlib import Path

import numpy as np
import wfdb

from arythma_ml.datasets.record import Record

FS = 125
GROUPS = {"mimic_perform_af_wfdb": "AF", "mimic_perform_non_af_wfdb": "non-AF"}


def _channel(rec: wfdb.Record, prefix: str) -> np.ndarray:
    idx = [i for i, name in enumerate(rec.sig_name) if name.startswith(prefix)]
    if len(idx) != 1:
        raise ValueError(f"{rec.record_name}: expected one {prefix} channel, got {rec.sig_name}")
    return rec.p_signal[:, idx[0]].astype(np.float64)


def load(root: str | Path) -> Iterator[Record]:
    """One record per subject; ``signal`` is the PPG, ``extra['ecg']`` the simultaneous ECG."""
    root = Path(root)
    for folder, label in GROUPS.items():
        for hea in sorted((root / folder).glob("*.hea")):
            rec = wfdb.rdrecord(str(hea.with_suffix("")))
            if int(rec.fs) != FS:
                raise ValueError(f"{hea.name}: fs {rec.fs} != {FS}")
            yield Record(
                signal=_channel(rec, "PPG"),
                fs=FS,
                label=label,
                subject_id=hea.stem,
                record_id=hea.stem,
                extra={"ecg": _channel(rec, "ECG")},
            )
