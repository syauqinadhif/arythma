"""DeepBeat (Torres-Soto & Ashley 2020) as published: input 800×1 (25 s @ 32 Hz), two heads.

Output meaning from the repo's ``utils.py``/``table_2.ipynb``: rhythm column 1 = AF (argmax decides),
QA argmax 2 = "excellent" (the only quality the paper's metrics use).
"""

from __future__ import annotations

import json
from pathlib import Path

import h5py
import numpy as np
import tf_keras as keras

from arythma_ml.config import ML_ROOT

DEFAULT_PATH = ML_ROOT / "models" / "deepbeat.h5"
INPUT_SAMPLES = 800
RHYTHM_AF_INDEX = 1
QA_EXCELLENT_INDEX = 2
ALLOWED_LAYERS = {
    "BatchNormalization", "Conv1D", "Dense", "Dropout", "Flatten", "InputLayer", "LeakyReLU", "MaxPooling1D",
}


def layer_classes(path: Path) -> set[str]:
    with h5py.File(path, "r") as f:
        cfg = f.attrs["model_config"]
    cfg = cfg.decode() if isinstance(cfg, bytes) else cfg
    return {layer["class_name"] for layer in json.loads(cfg)["config"]["layers"]}


def load_deepbeat(path: Path = DEFAULT_PATH) -> keras.Model:
    unexpected = layer_classes(path) - ALLOWED_LAYERS
    if unexpected:
        raise ValueError(f"refusing to load {path.name}: unexpected layers {sorted(unexpected)}")
    return keras.models.load_model(path, compile=False)


def predict(model: keras.Model, x: np.ndarray) -> tuple[np.ndarray, np.ndarray]:
    """Returns ``(af_window, excellent_quality)`` booleans per window for input ``(n, 800, 1)``."""
    qa, rhythm = model.predict(np.asarray(x, dtype=np.float32), verbose=0)
    return rhythm.argmax(axis=1) == RHYTHM_AF_INDEX, qa.argmax(axis=1) == QA_EXCELLENT_INDEX
