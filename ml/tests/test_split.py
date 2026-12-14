import json

import pytest

from arythma_ml.split import assert_disjoint, load_split, save_split, split_subjects, subject_labels


def _labels(n_af=20, n_other=80):
    labels = {f"af{i}": "A" for i in range(n_af)}
    labels.update({f"n{i}": "N" for i in range(n_other)})
    return labels


def test_disjoint_and_complete():
    labels = _labels()
    split = split_subjects(labels)
    assert_disjoint(split)
    assert sorted(sum(split.values(), [])) == sorted(labels)


def test_stratified_proportions():
    split = split_subjects(_labels())
    af = {name: sum(s.startswith("af") for s in ids) for name, ids in split.items()}
    assert af == {"train": 14, "val": 3, "test": 3}


def test_deterministic_with_seed_and_changes_with_other_seed():
    labels = _labels()
    assert split_subjects(labels) == split_subjects(dict(reversed(list(labels.items()))))
    assert split_subjects(labels) != split_subjects(labels, seed=7)


def test_windows_follow_their_subject():
    pairs = [("s1", "A"), ("s1", "N"), ("s1", "A"), ("s2", "N")]
    assert subject_labels(pairs) == {"s1": "A", "s2": "N"}


def test_assert_disjoint_detects_overlap():
    with pytest.raises(AssertionError, match="s1"):
        assert_disjoint({"train": ["s1"], "val": ["s1"], "test": []})


def test_save_and_load(tmp_path):
    split = split_subjects(_labels(4, 6))
    path = tmp_path / "splits" / "x.json"
    save_split(split, path, meta={"dataset": "x"})
    assert load_split(path) == split
    body = json.loads(path.read_text())
    assert body["seed"] == 42 and body["dataset"] == "x"


def test_bad_fractions():
    with pytest.raises(ValueError):
        split_subjects({"a": "N"}, fractions=(0.5, 0.5, 0.5))
