import h5py
import numpy as np
import pytest

from arythma_ml.datasets import kaunas_af_wrist as k


def _chars(s):
    return np.array([[ord(c)] for c in s], dtype=np.uint16)


def _write_ecg(path, qrs_index, af, day="01", time="10:00:00"):
    with h5py.File(path, "w") as f:
        f["QRSindex"] = np.asarray(qrs_index, dtype=np.float64).reshape(-1, 1)
        f["AF_annotation"] = np.asarray(af, dtype=np.float64).reshape(-1, 1)
        f["recording_startday"] = _chars(day)
        f["recording_starttime"] = _chars(time)


def _write_ppg(path, segments):
    with h5py.File(path, "w") as f:
        refs = f.create_group("#refs#")
        keys = ["PPG_GREEN", "Accelerometer_X", "Accelerometer_Y", "Accelerometer_Z",
                "recording_startday", "recording_starttime", "sync_method"]
        cells = {key: [] for key in keys}
        for i, (day, time, sync, green, acc_g) in enumerate(segments):
            values = [np.asarray(green, dtype=np.float64).reshape(-1, 1)]
            values += [np.asarray(acc_g[:, j], dtype=np.float64).reshape(-1, 1) for j in range(3)]
            values += [_chars(day), _chars(time), _chars(sync)]
            for key, v in zip(keys, values):
                cells[key].append(refs.create_dataset(f"{key}_{i}", data=v).ref)
        for key, r in cells.items():
            f.create_dataset(key, data=np.array(r, dtype=h5py.ref_dtype).reshape(-1, 1))


def test_read_ecg_converts_one_based_index(tmp_path):
    _write_ecg(tmp_path / "001_ECG.mat", [501, 1001, 1501], [0, 1], time="10:00:00")
    e = k.read_ecg(tmp_path / "001_ECG.mat")
    assert e.start_s == 36_000
    np.testing.assert_allclose(e.qrs_s, [1.0, 2.0, 3.0])
    assert e.af.tolist() == [False, True]


def test_read_ecg_rejects_mismatched_labels(tmp_path):
    _write_ecg(tmp_path / "001_ECG.mat", [1, 501, 1001], [0])
    with pytest.raises(ValueError, match="AF labels"):
        k.read_ecg(tmp_path / "001_ECG.mat")


def test_read_ppg_puts_segments_on_ecg_clock(tmp_path):
    acc = np.tile([0.0, 0.0, -1.0], (100, 1))
    _write_ppg(tmp_path / "001_PPG.mat", [("01", "10:00:05.500", "beat", np.arange(200), acc),
                                          ("02", "09:00:00", "coarse", np.zeros(200), acc)])
    segs = list(k.read_ppg(tmp_path / "001_PPG.mat", ecg_start_s=36_000))
    assert [s.offset_s for s in segs] == [5.5, 86_400 - 3_600]
    assert [s.sync for s in segs] == ["beat", "coarse"]
    np.testing.assert_array_equal(segs[0].green, np.arange(200))
    assert segs[0].acc_ms2.shape == (100, 3)
    np.testing.assert_allclose(segs[0].acc_ms2[0], [0.0, 0.0, -k.G])


def test_patients_need_both_files(tmp_path):
    for name in ("001_ECG.mat", "001_PPG.mat", "002_ECG.mat", "003_PPG.mat"):
        (tmp_path / name).touch()
    assert k.patients(tmp_path) == ["001"]


def test_af_fraction_weights_by_time():
    e = k.EcgTrack(0.0, np.array([0.0, 10.0, 20.0, 30.0, 40.0]), np.array([0, 1, 1, 0], dtype=bool))
    frac, beats = k.af_fraction(e, 5.0, 35.0)
    assert frac == pytest.approx(20 / 30)
    assert beats == 3
    assert np.isnan(k.af_fraction(e, 41.0, 50.0)[0])
