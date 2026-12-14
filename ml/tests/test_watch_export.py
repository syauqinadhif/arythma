import shutil
import sys
from pathlib import Path

import numpy as np
import pytest

from arythma_ml.watch_export import ACC_RAW_TO_MS2, load_export

FIXTURE = Path(__file__).parent / "fixtures" / "watch_export_v1"
sys.path.insert(0, str(Path(__file__).parents[1] / "scripts"))


@pytest.fixture(params=["dir", "zip"])
def export(request, tmp_path):
    if request.param == "dir":
        return load_export(FIXTURE)
    archive = shutil.make_archive(str(tmp_path / "export"), "zip", FIXTURE)
    return load_export(archive)


def test_reads_kotlin_fixture(export):
    assert export.session_id == "sess-1"
    assert list(export.batches["seq"]) == [0, 2]
    assert export.missing_seqs() == [1]
    assert list(export.ppg["ppg_green"]) == [101, 102, 103, 201, 202]
    assert export.ppg["t_ms"].iloc[1] - export.ppg["t_ms"].iloc[0] == 40
    assert set(export.ecg) == {"ecg-1"}
    assert list(export.ecg["ecg-1"]["ecg_mv"]) == [0.0, 0.25, -0.5]


def test_flags_and_valid_ibi(export):
    assert list(export.flag_set("PPG_GAP")) == [False, True]
    assert list(export.flag_set("PAUSED_FOR_ECG")) == [False, True]
    assert list(export.valid_ibi_ms()) == [812]


def test_acc_magnitude_uses_sdk_scale(export):
    _, mag = export.acc_magnitude_ms2()
    expected = np.sqrt(1 + 1 + 4096**2) * ACC_RAW_TO_MS2
    assert mag[0] == pytest.approx(expected)


def test_rejects_unknown_format(tmp_path):
    target = tmp_path / "export"
    shutil.copytree(FIXTURE, target)
    meta = target / "meta.json"
    meta.write_text(meta.read_text().replace('"formatVersion": 1', '"formatVersion": 99'))
    with pytest.raises(ValueError, match="unsupported"):
        load_export(target)


def test_script_summary_and_plot(export, tmp_path):
    import load_watch_export

    text = load_watch_export.summarise(export)
    assert "missing seq: 1" in text
    assert "ecg ecg-1: 3 samples" in text
    out = tmp_path / "plot.png"
    load_watch_export.plot(export, out)
    assert out.stat().st_size > 0
