"""Small 1D ResNet for 30 s single-lead ECG at 300 Hz → N / A / O / ~ (DEVELOPMENT-GUIDES 9.2).

Built with ``tf_keras`` (Keras 2) because its models convert to TFLite reliably.
"""

from __future__ import annotations

from collections.abc import Sequence

import numpy as np
import tf_keras as keras

from arythma_ml.config import SIGNAL

CLASSES = ("N", "A", "O", "~")
INPUT_LEN = SIGNAL.CINC_ECG_HZ * SIGNAL.ECG_WINDOW_S


def _res_block(x, filters: int, kernel: int, stride: int, dropout: float, name: str):
    shortcut = x
    y = keras.layers.Conv1D(filters, kernel, strides=stride, padding="same", use_bias=False, name=f"{name}_c1")(x)
    y = keras.layers.BatchNormalization(name=f"{name}_bn1")(y)
    y = keras.layers.ReLU(name=f"{name}_r1")(y)
    y = keras.layers.Dropout(dropout, name=f"{name}_do")(y)
    y = keras.layers.Conv1D(filters, kernel, padding="same", use_bias=False, name=f"{name}_c2")(y)
    y = keras.layers.BatchNormalization(name=f"{name}_bn2")(y)
    if stride != 1 or shortcut.shape[-1] != filters:
        shortcut = keras.layers.Conv1D(filters, 1, strides=stride, use_bias=False, name=f"{name}_proj")(shortcut)
        shortcut = keras.layers.BatchNormalization(name=f"{name}_bnp")(shortcut)
    y = keras.layers.Add(name=f"{name}_add")([y, shortcut])
    return keras.layers.ReLU(name=f"{name}_out")(y)


def build_ecg_cnn(
    input_len: int = INPUT_LEN,
    n_classes: int = len(CLASSES),
    stem_filters: int = 32,
    stages: Sequence[int] = (32, 64, 96, 128),
    kernel: int = 9,
    dropout: float = 0.2,
    seed: int = 42,
) -> keras.Model:
    keras.utils.set_random_seed(seed)
    inp = keras.Input(shape=(input_len, 1), name="ecg")
    x = keras.layers.Conv1D(stem_filters, 15, strides=2, padding="same", use_bias=False, name="stem")(inp)
    x = keras.layers.BatchNormalization(name="stem_bn")(x)
    x = keras.layers.ReLU(name="stem_relu")(x)
    x = keras.layers.MaxPool1D(2, name="stem_pool")(x)
    for i, filters in enumerate(stages):
        x = _res_block(x, filters, kernel, stride=1 if i == 0 else 2, dropout=dropout, name=f"s{i}a")
        x = _res_block(x, filters, kernel, stride=1, dropout=dropout, name=f"s{i}b")
    x = keras.layers.GlobalAveragePooling1D(name="gap")(x)
    x = keras.layers.Dropout(dropout, name="head_do")(x)
    out = keras.layers.Dense(n_classes, activation="softmax", name="probs")(x)
    return keras.Model(inp, out, name="ecg_cnn")


def class_weights(labels: Sequence[int], n_classes: int = len(CLASSES)) -> dict[int, float]:
    """Balanced weights ``n / (k · count_c)``; absent classes get weight 0."""
    counts = np.bincount(np.asarray(labels, dtype=int), minlength=n_classes)
    total = counts.sum()
    return {c: (float(total / (n_classes * counts[c])) if counts[c] else 0.0) for c in range(n_classes)}
