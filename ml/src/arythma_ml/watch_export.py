"""Reader for the session export produced by the phone app (format v1, see SessionExportWriter.kt)."""

from __future__ import annotations

import io
import json
import zipfile
from dataclasses import dataclass, field
from pathlib import Path

import numpy as np
import pandas as pd

SUPPORTED_FORMAT_VERSION = 1
ACC_RAW_TO_MS2 = 9.81 / (16383.75 / 4.0)


@dataclass
class WatchExport:
    meta: dict
    batches: pd.DataFrame
    ppg: pd.DataFrame
    acc: pd.DataFrame
    ibi: pd.DataFrame
    ecg: dict[str, pd.DataFrame] = field(default_factory=dict)

    @property
    def session_id(self) -> str:
        return str(self.meta["sessionId"])

    def flag_set(self, name: str) -> pd.Series:
        """Boolean per batch for a flag name from ``meta['flagBits']``, e.g. ``PPG_GAP``."""
        bit = int(self.meta["flagBits"][name])
        return (self.batches["flags"] & bit) != 0

    def missing_seqs(self) -> list[int]:
        return [s for lo, hi in self.meta["missingSeqRanges"] for s in range(int(lo), int(hi) + 1)]

    def ppg_signal(self) -> tuple[np.ndarray, np.ndarray]:
        """(t_ms, ppg_green) concatenated over batches in seq order; gaps between batches are not filled."""
        return self.ppg["t_ms"].to_numpy(), self.ppg["ppg_green"].to_numpy(dtype=np.float64)

    def acc_magnitude_ms2(self) -> tuple[np.ndarray, np.ndarray]:
        """(t_ms, |acc|) using the SDK raw→m/s² factor; unverified on device (DEVELOPMENT-GUIDES 2.8)."""
        xyz = self.acc[["acc_x", "acc_y", "acc_z"]].to_numpy(dtype=np.float64) * ACC_RAW_TO_MS2
        return self.acc["t_ms"].to_numpy(), np.sqrt((xyz**2).sum(axis=1))

    def valid_ibi_ms(self) -> np.ndarray:
        return self.ibi.loc[self.ibi["ibi_status"] == 0, "ibi_ms"].to_numpy()


def _reader(path: Path):
    if path.is_dir():
        return lambda name: (path / name).read_bytes(), sorted(p.name for p in path.iterdir())
    archive = zipfile.ZipFile(path)
    return archive.read, archive.namelist()


def load_export(path: str | Path) -> WatchExport:
    """Load a ``.zip`` from the share sheet or a directory with the extracted files."""
    read, names = _reader(Path(path))
    meta = json.loads(read("meta.json"))
    version = int(meta.get("formatVersion", 0))
    if version != SUPPORTED_FORMAT_VERSION:
        raise ValueError(f"unsupported export format {version}, expected {SUPPORTED_FORMAT_VERSION}")

    def csv(name: str) -> pd.DataFrame:
        return pd.read_csv(io.BytesIO(read(name)))

    ecg = {
        name[len("ecg_") : -len(".csv")]: csv(name)
        for name in names
        if name.startswith("ecg_") and name.endswith(".csv")
    }
    return WatchExport(
        meta=meta,
        batches=csv("batches.csv"),
        ppg=csv("ppg.csv"),
        acc=csv("acc.csv"),
        ibi=csv("ibi.csv"),
        ecg=ecg,
    )
