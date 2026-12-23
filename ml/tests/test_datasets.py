import pickle

import numpy as np
import pytest
import wfdb

from arythma_ml.datasets import cinc2017, ppg_dalia


def _write_cinc(root, records):
    root.mkdir(parents=True, exist_ok=True)
    for record_id, _ in records:
        sig = np.sin(np.arange(900) / 10.0).reshape(-1, 1)
        wfdb.wrsamp(record_id, fs=300, units=["mV"], sig_name=["ECG"], p_signal=sig, fmt=["16"], write_dir=str(root))


def test_cinc_loader_prefers_v3_reference(tmp_path):
    records = [("A00001", "N"), ("A00002", "A")]
    _write_cinc(tmp_path, records)
    (tmp_path / "REFERENCE.csv").write_text("A00001,N\nA00002,N\n")
    (tmp_path / "REFERENCE-v3.csv").write_text("\n".join(f"{r},{lab}" for r, lab in records) + "\n")
    loaded = list(cinc2017.load(tmp_path))
    assert [(r.record_id, r.label, r.subject_id) for r in loaded] == [
        ("A00001", "N", "A00001"),
        ("A00002", "A", "A00002"),
    ]
    assert loaded[0].fs == 300 and loaded[0].signal.shape == (900,)
    np.testing.assert_allclose(loaded[0].signal, np.sin(np.arange(900) / 10.0), atol=1e-3)


def test_cinc_rejects_unknown_label(tmp_path):
    (tmp_path / "REFERENCE.csv").write_text("A00001,X\n")
    with pytest.raises(ValueError, match="unknown labels"):
        list(cinc2017.load(tmp_path))


def test_ppg_dalia_loader(tmp_path):
    for n in (2, 10):
        subject_dir = tmp_path / f"S{n}"
        subject_dir.mkdir()
        data = {
            "subject": f"S{n}",
            "signal": {"wrist": {"BVP": np.arange(128).reshape(-1, 1), "ACC": np.full((64, 3), 1.0)}},
            "activity": np.ones((8, 1)),
            "label": np.array([70.0, 72.0]),
            "rpeaks": np.array([700, 1400]),
        }
        with (subject_dir / f"S{n}.pkl").open("wb") as f:
            pickle.dump(data, f)
    loaded = list(ppg_dalia.load(tmp_path))
    assert [r.subject_id for r in loaded] == ["S2", "S10"]
    r = loaded[0]
    assert r.fs == 64 and r.signal.shape == (128,)
    assert r.extra["acc"].shape == (64, 3) and np.all(r.extra["acc"] == 1.0)
    assert r.extra["activity"].tolist() == [1] * 8
    assert r.extra["hr_ref_bpm"].tolist() == [70.0, 72.0]
    assert r.extra["r_peaks_s"].tolist() == [1.0, 2.0]


class _Evil:
    def __reduce__(self):
        import os

        return (os.system, ("echo pwned",))


def test_ppg_dalia_refuses_code_in_pickle(tmp_path):
    d = tmp_path / "S1"
    d.mkdir()
    with (d / "S1.pkl").open("wb") as f:
        pickle.dump({"signal": _Evil()}, f)
    with pytest.raises(pickle.UnpicklingError, match="refusing"):
        list(ppg_dalia.load(tmp_path))
