import numpy as np

from arythma_ml import ppg
from arythma_ml.golden import synthetic_ppg

FS = 25


def _beats(period_s: float, seconds: float = 30) -> np.ndarray:
    return np.arange(0.2, seconds - 0.5, period_s)


def test_regular_train_gives_its_period():
    x = synthetic_ppg(_beats(0.8), FS, 30, np.random.default_rng(0))
    d = ppg.ppi_from_ppg(x, FS)
    assert len(d) >= 33
    assert abs(np.median(d) - 800) < 5
    assert np.std(d) < 15


def test_sub_sample_timing_beats_the_40_ms_grid():
    x = synthetic_ppg(_beats(0.73), FS, 30, np.random.default_rng(1))
    d = ppg.ppi_from_ppg(x, FS)
    assert abs(np.median(d) - 730) < 4


def test_inverted_watch_signal_matches_upright():
    rng = np.random.default_rng(2)
    up = synthetic_ppg(_beats(0.7), FS, 30, rng)
    a = ppg.ppi_from_ppg(up, FS)
    b = ppg.ppi_from_ppg(2e6 - 5e3 * up, FS, invert=True)
    np.testing.assert_allclose(a, b, rtol=1e-6)


def test_artifact_spike_intervals_are_dropped():
    x = synthetic_ppg(_beats(0.8), FS, 30, np.random.default_rng(3))
    x[300:304] += 8.0
    b = ppg.beats(x, FS)
    assert b.artifact.sum() >= 1
    d = ppg.ppi_ms(b)
    assert np.all(np.abs(d - 800) < 60)


def test_missed_beat_interval_is_dropped():
    beats = np.delete(_beats(0.8), 15)
    x = synthetic_ppg(beats, FS, 30, np.random.default_rng(4))
    d = ppg.ppi_from_ppg(x, FS)
    assert d.max() < 1000


def test_irregular_train_keeps_its_variability():
    rng = np.random.default_rng(5)
    beats = np.cumsum(rng.uniform(0.45, 1.05, 50))
    beats = beats[beats < 29.5]
    d = ppg.ppi_from_ppg(synthetic_ppg(beats, FS, 30, rng), FS)
    assert len(d) >= 0.75 * (len(beats) - 1)
    assert np.std(d) > 100


def test_flat_or_short_input_has_no_intervals():
    assert len(ppg.ppi_from_ppg(np.zeros(500), FS)) == 0
    assert len(ppg.ppi_from_ppg(np.ones(5), FS)) == 0


def test_sqi_drops_when_beat_shape_is_corrupted():
    rng = np.random.default_rng(6)
    x = synthetic_ppg(_beats(0.8), FS, 30, rng)
    clean = ppg.beats(x, FS).sqi
    noisy = ppg.beats(x + rng.normal(0, 0.5, len(x)), FS).sqi
    assert clean > 0.95
    assert noisy < clean - 0.05
    assert np.isnan(ppg.beats(np.zeros(500), FS).sqi)


def test_intervals_never_span_a_sample_gap():
    x = np.delete(synthetic_ppg(_beats(0.8, 31), FS, 31, np.random.default_rng(6)), np.arange(400, 425))
    spliced = ppg.ppi_from_ppg(x, FS)
    ppi, sqi = ppg.ppi_and_sqi(x, FS, gaps=[400])
    assert np.abs(spliced - 800).max() > 100
    assert np.abs(ppi - 800).max() < 15
    assert len(ppi) >= len(spliced) - 3
    assert sqi > 0.9


def test_no_gaps_matches_whole_window():
    x = synthetic_ppg(_beats(0.8), FS, 30, np.random.default_rng(7))
    b = ppg.beats(x, FS)
    ppi, sqi = ppg.ppi_and_sqi(x, FS)
    np.testing.assert_array_equal(ppi, ppg.ppi_ms(b))
    assert sqi == b.sqi


def test_segments_drop_short_runs_and_edge_gaps():
    assert ppg.segments(725, [0, 400, 725], FS) == [(0, 400), (400, 725)]
    assert ppg.segments(725, [700], FS) == [(0, 700)]
    assert ppg.segments(100, [], FS) == []
