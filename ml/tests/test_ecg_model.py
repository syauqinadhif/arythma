import json
import sys
from pathlib import Path

import numpy as np
import pytest

from arythma_ml.augment import AugmentConfig, augment
from arythma_ml.models.ecg_cnn import CLASSES, INPUT_LEN, build_ecg_cnn, class_weights

sys.path.insert(0, str(Path(__file__).parents[1] / "scripts"))


def test_full_size_model_shape_and_budget():
    model = build_ecg_cnn()
    assert model.input_shape == (None, INPUT_LEN, 1)
    assert model.output_shape == (None, len(CLASSES))
    # int8 weights ≈ 1 byte/param; stay well under the 2 MB target
    assert model.count_params() < 1_500_000


def test_class_weights_balanced():
    w = class_weights([0, 0, 0, 1, 2, 2])
    assert w[1] == pytest.approx(6 / (4 * 1))
    assert w[0] == pytest.approx(6 / (4 * 3))
    assert w[3] == 0.0


def test_augment_keeps_padding_and_is_deterministic():
    x = np.concatenate([np.random.default_rng(0).normal(size=600), np.zeros(400)])
    a = augment(x, 300, np.random.default_rng(1), AugmentConfig(p=1.0))
    b = augment(x, 300, np.random.default_rng(1), AugmentConfig(p=1.0))
    np.testing.assert_array_equal(a, b)
    assert not np.any(a[600:])
    assert not np.allclose(a[:600], x[:600])
    np.testing.assert_array_equal(augment(x, 300, np.random.default_rng(1), AugmentConfig(p=0.0)), x)


@pytest.fixture(scope="module")
def tiny_trained():
    import train_ecg_cnn

    rng = np.random.default_rng(42)
    n, length = 16, 600
    y = np.arange(n) % 4
    t = np.arange(length) / 300
    x = np.stack([np.sin(2 * np.pi * (1 + c) * t) + 0.1 * rng.normal(size=length) for c in y])[..., None].astype(np.float32)
    model, info = train_ecg_cnn.train(x, y, x, y, epochs=1, batch=8, model_kwargs={"stages": (8, 8), "stem_filters": 8})
    return model, x, y, info


def test_train_and_evaluate_tiny(tiny_trained):
    import train_ecg_cnn

    model, x, y, info = tiny_trained
    assert len(info["history"]["loss"]) == 1
    ev = train_ecg_cnn.evaluate(model, x, y)
    assert set(ev["f1_per_class"]) == set(CLASSES)
    assert np.asarray(ev["confusion_matrix"]).sum() == len(y)


def test_tflite_export_matches_keras(tiny_trained, tmp_path):
    from arythma_ml.export import convert, run_tflite, write_model

    model, x, _, _ = tiny_trained
    ref = model.predict(x, verbose=0)
    for q in ("float32", "float16", "int8"):
        blob = convert(model, q, lambda: ([s[None, ...]] for s in x[:8]))
        out = run_tflite(blob, x)
        assert out.shape == ref.shape
        assert np.abs(out - ref).max() < (1e-5 if q == "float32" else 0.05)
    tfl, meta = write_model(
        blob, tmp_path, "tiny", sample_hz=300, window_samples=600, normalization={"type": "zscore"},
        classes=CLASSES, dataset_version="synthetic", quantization="int8",
    )
    body = json.loads(meta.read_text())
    assert body["file"] == tfl.name and len(body["sha256"]) == 64 and body["classes"] == list(CLASSES)
