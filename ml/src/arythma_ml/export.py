"""Keras → TFLite export with the metadata file required by AGENTS.md §6.3."""

from __future__ import annotations

import datetime as dt
import hashlib
import json
from collections.abc import Callable, Iterable, Sequence
from pathlib import Path

import numpy as np
import tensorflow as tf
import tf_keras as keras

QUANTIZATIONS = ("float32", "float16", "int8")


def convert(
    model: keras.Model,
    quantization: str,
    representative: Callable[[], Iterable[list[np.ndarray]]] | None = None,
) -> bytes:
    if quantization not in QUANTIZATIONS:
        raise ValueError(f"quantization must be one of {QUANTIZATIONS}")
    converter = tf.lite.TFLiteConverter.from_keras_model(model)
    if quantization == "float16":
        converter.optimizations = [tf.lite.Optimize.DEFAULT]
        converter.target_spec.supported_types = [tf.float16]
    elif quantization == "int8":
        if representative is None:
            raise ValueError("int8 needs a representative dataset")
        # Dynamic-range int8 weights keep float32 input/output, so the phone code is identical for all variants.
        converter.optimizations = [tf.lite.Optimize.DEFAULT]
        converter.representative_dataset = representative
    return converter.convert()


def run_tflite(model_bytes: bytes, x: np.ndarray) -> np.ndarray:
    interpreter = tf.lite.Interpreter(model_content=model_bytes)
    interpreter.allocate_tensors()
    inp = interpreter.get_input_details()[0]
    out = interpreter.get_output_details()[0]
    results = []
    for sample in x:
        interpreter.set_tensor(inp["index"], sample[None, ...].astype(inp["dtype"]))
        interpreter.invoke()
        results.append(interpreter.get_tensor(out["index"])[0])
    return np.stack(results)


def write_model(
    model_bytes: bytes,
    out_dir: Path,
    name: str,
    *,
    sample_hz: int,
    window_samples: int,
    normalization: dict,
    classes: Sequence[str],
    dataset_version: str,
    quantization: str,
    extra: dict | None = None,
) -> tuple[Path, Path]:
    out_dir.mkdir(parents=True, exist_ok=True)
    tflite = out_dir / f"{name}.tflite"
    tflite.write_bytes(model_bytes)
    meta = {
        "name": name,
        "file": tflite.name,
        "sha256": hashlib.sha256(model_bytes).hexdigest(),
        "sample_hz": sample_hz,
        "window_samples": window_samples,
        "input_shape": [1, window_samples, 1],
        "normalization": normalization,
        "classes": list(classes),
        "dataset_version": dataset_version,
        "quantization": quantization,
        "exported_at": dt.datetime.now(dt.timezone.utc).replace(microsecond=0).isoformat(),
        **(extra or {}),
    }
    meta_path = out_dir / f"{name}.json"
    meta_path.write_text(json.dumps(meta, indent=1) + "\n")
    return tflite, meta_path
