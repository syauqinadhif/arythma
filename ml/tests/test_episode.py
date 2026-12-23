from arythma_ml.episode import EpisodeRule, request_times


def _w(flags, step=30.0, scored=None):
    return [(i * step, True if scored is None else scored[i], f) for i, f in enumerate(flags)]


def test_k_of_n_triggers_once_per_cooldown():
    rule = EpisodeRule(k=3, n=5)
    assert request_times(_w([True] * 10), rule) == [60.0]
    assert request_times(_w([True] * 70), rule) == [60.0, 1860.0]


def test_unscored_windows_do_not_count_or_break_the_run():
    rule = EpisodeRule(k=3, n=3)
    flags = [True, True, False, True]
    assert request_times(_w(flags, scored=[True, True, False, True]), rule) == [90.0]
    assert request_times(_w([True, False, True, True]), rule) == []


def test_old_windows_fall_out_of_the_span():
    rule = EpisodeRule(k=2, n=5, max_span_s=60)
    assert request_times([(0.0, True, True), (120.0, True, True)], rule) == []
    assert request_times([(0.0, True, True), (60.0, True, True)], rule) == [60.0]
