import numpy as np
import pytest

from arythma_ml.models import deepbeat

needs_weights = pytest.mark.skipif(not deepbeat.DEFAULT_PATH.exists(), reason="run scripts/fetch_deepbeat.py")


@needs_weights
def test_published_model_shape_and_layers():
    assert deepbeat.layer_classes(deepbeat.DEFAULT_PATH) <= deepbeat.ALLOWED_LAYERS
    model = deepbeat.load_deepbeat()
    assert model.input_shape == (None, 800, 1)
    assert model.output_shape == [(None, 3), (None, 2)]
    af, excellent = deepbeat.predict(model, np.random.default_rng(42).random((4, 800, 1)))
    assert af.shape == excellent.shape == (4,)


@needs_weights
def test_tflite_output_order_is_by_shape(tmp_path):
    import tensorflow as tf

    from arythma_ml.export import convert

    model = deepbeat.load_deepbeat()
    interpreter = tf.lite.Interpreter(model_content=convert(model, "float16"))
    shapes = sorted(tuple(o["shape"][1:]) for o in interpreter.get_output_details())
    assert shapes == [(2,), (3,)]
