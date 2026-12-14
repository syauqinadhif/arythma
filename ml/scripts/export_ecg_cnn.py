"""Export the trained ECG CNN to TFLite (float16 + int8) with metadata (DEVELOPMENT-GUIDES 9.6).

Usage: python scripts/export_ecg_cnn.py ml/data/cinc2017/training2017 [--dataset-version cinc2017-v3]
Compares TFLite against Keras on the whole test split and copies the chosen variant to mobile assets.
"""

from __future__ import annotations

import argparse
import json
import shutil
from pathlib import Path

import numpy as np
import tf_keras as keras
from sklearn.metrics import f1_score

from arythma_ml.config import ML_ROOT, SIGNAL
from arythma_ml.export import convert, run_tflite, write_model
from arythma_ml.models.ecg_cnn import CLASSES, INPUT_LEN
from arythma_ml.split import load_split

ASSETS = ML_ROOT.parent / "mobile" / "src" / "main" / "assets" / "models"


def main() -> None:
    from train_ecg_cnn import load_arrays

    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("root", type=Path)
    parser.add_argument("--split", type=Path, default=ML_ROOT / "splits" / "cinc2017.json")
    parser.add_argument("--dataset-version", default="cinc2017-REFERENCE-v3")
    parser.add_argument("--ship", choices=("float16", "int8"), default="float16")
    args = parser.parse_args()

    model = keras.models.load_model(ML_ROOT / "models" / "ecg_cnn.keras")
    split = load_split(args.split)
    x_train, _, _ = load_arrays(args.root, set(split["train"][:300]))
    x_test, y_test, _ = load_arrays(args.root, set(split["test"]))
    keras_out = model.predict(x_test, verbose=0)

    def representative():
        for sample in x_train[:200]:
            yield [sample[None, ...]]

    summary = {}
    for q in ("float16", "int8"):
        blob = convert(model, q, representative)
        out = run_tflite(blob, x_test)
        summary[q] = {
            "bytes": len(blob),
            "max_abs_prob_diff": float(np.abs(out - keras_out).max()),
            "argmax_agreement": float((out.argmax(1) == keras_out.argmax(1)).mean()),
            "test_f1_per_class": dict(
                zip(CLASSES, f1_score(y_test, out.argmax(1), labels=range(len(CLASSES)), average=None).tolist())
            ),
        }
        write_model(
            blob,
            ML_ROOT / "models",
            f"ecg_cnn_{q}",
            sample_hz=SIGNAL.CINC_ECG_HZ,
            window_samples=INPUT_LEN,
            normalization={"type": "zscore", "scope": "per_window", "ddof": 0, "pipeline": "preprocess.preprocess_ecg"},
            classes=CLASSES,
            dataset_version=args.dataset_version,
            quantization=q,
            extra={"keras_parity": summary[q]},
        )
    summary["keras"] = {
        "test_f1_per_class": dict(
            zip(CLASSES, f1_score(y_test, keras_out.argmax(1), labels=range(len(CLASSES)), average=None).tolist())
        )
    }
    (ML_ROOT / "reports" / "ecg_export_parity.json").write_text(json.dumps(summary, indent=1) + "\n")
    print(json.dumps(summary, indent=1))
    ASSETS.mkdir(parents=True, exist_ok=True)
    for ext in ("tflite", "json"):
        shutil.copy(ML_ROOT / "models" / f"ecg_cnn_{args.ship}.{ext}", ASSETS / f"ecg_cnn.{ext}")


if __name__ == "__main__":
    main()
