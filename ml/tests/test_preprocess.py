import numpy as np
import pytest
from scipy import signal as sps

from arythma_ml import preprocess as pp


def test_resample_length_and_linear_values():
    x = np.arange(10, dtype=float)
    y = pp.resample_linear(x, 25, 32)
    assert len(y) == 12
    np.testing.assert_allclose(y, np.minimum(np.arange(12) * 25 / 32, 9))
    assert len(pp.resample_linear(np.zeros(15000), 500, 300)) == 9000
    assert len(pp.resample_linear(np.zeros(625), 25, 32)) == 800


def test_resample_preserves_slow_sine():
    fs_in, fs_out = 500, 300
    t_in = np.arange(5 * fs_in) / fs_in
    y = pp.resample_linear(np.sin(2 * np.pi * 5 * t_in), fs_in, fs_out)
    t_out = np.arange(len(y)) / fs_out
    np.testing.assert_allclose(y, np.sin(2 * np.pi * 5 * t_out), atol=2e-3)


def test_sosfilt_zero_matches_scipy():
    rng = np.random.default_rng(0)
    x = rng.normal(size=500)
    sos = pp.butter_bandpass_sos(300, 0.5, 40, 2)
    assert sos.shape == (2, 6)
    np.testing.assert_allclose(pp.sosfilt_zero(x, sos), sps.sosfilt(sos, x))


def test_filtfilt_close_to_scipy_away_from_edges():
    rng = np.random.default_rng(1)
    fs = 500
    x = rng.normal(size=10 * fs) + np.sin(2 * np.pi * 0.1 * np.arange(10 * fs) / fs) * 3
    ours = pp.bandpass_ecg(x, fs)
    sos = pp.butter_bandpass_sos(fs, 0.5, 40, 2)
    ref = sps.sosfiltfilt(sos, x, padlen=pp.filtfilt_padlen(len(x), fs))
    mid = slice(2 * fs, -2 * fs)
    assert np.max(np.abs(ours[mid] - ref[mid])) < 1e-3 * np.ptp(ref)


def test_bandpass_ecg_passes_band_and_rejects_drift_and_hf():
    fs = 500
    t = np.arange(20 * fs) / fs
    inband = np.sin(2 * np.pi * 10 * t)
    x = inband + 2 * np.sin(2 * np.pi * 0.05 * t) + np.sin(2 * np.pi * 100 * t)
    y = pp.bandpass_ecg(x, fs)
    mid = slice(4 * fs, -4 * fs)
    assert np.max(np.abs(y[mid] - inband[mid])) < 0.05


def test_zscore_and_minmax():
    z = pp.zscore(np.array([1.0, 2.0, 3.0, 4.0]))
    assert z.mean() == pytest.approx(0)
    assert z.std() == pytest.approx(1)
    assert not np.any(pp.zscore(np.ones(5)))
    np.testing.assert_allclose(pp.minmax01(np.array([2.0, 4.0, 3.0])), [0, 1, 0.5])
    assert not np.any(pp.minmax01(np.full(3, 7.0)))


def test_window_drops_tail():
    w = pp.window(np.arange(10), fs=2, seconds=2, step_seconds=1.5)
    assert w.shape == (3, 4)
    assert list(w[:, 0]) == [0, 3, 6]
    assert pp.window(np.arange(3), fs=2, seconds=2, step_seconds=1).shape == (0, 4)


def test_crop_or_pad():
    assert list(pp.crop_or_pad(np.arange(5), 3)) == [0, 1, 2]
    assert list(pp.crop_or_pad(np.arange(2), 4)) == [0, 1, 0, 0]


def test_preprocess_ecg_shapes():
    rng = np.random.default_rng(2)
    watch = pp.preprocess_ecg(rng.normal(size=30 * 500), 500)
    short = pp.preprocess_ecg(rng.normal(size=10 * 300), 300)
    assert watch.shape == short.shape == (9000,)
    assert watch.std() == pytest.approx(1, rel=1e-6)
    assert not np.any(short[3000:])


def test_invalid_band_rejected():
    with pytest.raises(ValueError):
        pp.butter_bandpass_sos(25, 0.5, 13, 2)
