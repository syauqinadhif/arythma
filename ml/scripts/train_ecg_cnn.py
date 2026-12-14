"""Train the ECG CNN on CinC 2017 with the subject split (DEVELOPMENT-GUIDES 9.2–9.4).

Usage: python scripts/train_ecg_cnn.py ml/data/cinc2017/training2017 [--epochs 40] [--batch 64]
Outputs ml/models/ecg_cnn.keras, ml/models/ecg_cnn_train.json and ml/reports/ecg_eval.md.
"""

from __future__ import annotations

import argparse
import json
from pathlib import Path

import numpy as np
import tf_keras as keras
from sklearn.metrics import classification_report, confusion_matrix, f1_score

from arythma_ml import SEED
from arythma_ml.augment import AugmentConfig, augment
from arythma_ml.config import ML_ROOT, SIGNAL
from arythma_ml.datasets import cinc2017
from arythma_ml.models.ecg_cnn import CLASSES, INPUT_LEN, build_ecg_cnn, class_weights
from arythma_ml.preprocess import preprocess_ecg
from arythma_ml.split import load_split


def load_arrays(root: Path, ids: set[str]) -> tuple[np.ndarray, np.ndarray, list[str]]:
    xs, ys, rids = [], [], []
    for rec in cinc2017.load(root):
        if rec.record_id in ids:
            xs.append(preprocess_ecg(rec.signal, rec.fs))
            ys.append(CLASSES.index(rec.label))
            rids.append(rec.record_id)
    return np.stack(xs)[..., None].astype(np.float32), np.asarray(ys), rids


class AugmentedSequence(keras.utils.Sequence):
    def __init__(self, x: np.ndarray, y: np.ndarray, batch: int, seed: int = SEED):
        super().__init__()
        self.x, self.y, self.batch = x, y, batch
        self.rng = np.random.default_rng(seed)
        self.order = self.rng.permutation(len(x))

    def __len__(self) -> int:
        return int(np.ceil(len(self.x) / self.batch))

    def __getitem__(self, i: int):
        idx = self.order[i * self.batch : (i + 1) * self.batch]
        xb = np.stack([augment(self.x[j, :, 0], SIGNAL.CINC_ECG_HZ, self.rng, AugmentConfig()) for j in idx])
        return xb[..., None].astype(np.float32), self.y[idx]

    def on_epoch_end(self) -> None:
        self.order = self.rng.permutation(len(self.x))


def train(
    x_train: np.ndarray,
    y_train: np.ndarray,
    x_val: np.ndarray,
    y_val: np.ndarray,
    epochs: int,
    batch: int,
    model_kwargs: dict | None = None,
) -> tuple[keras.Model, dict]:
    model = build_ecg_cnn(input_len=x_train.shape[1], **(model_kwargs or {}))
    model.compile(optimizer=keras.optimizers.Adam(1e-3), loss="sparse_categorical_crossentropy", metrics=["accuracy"])
    weights = class_weights(y_train)
    history = model.fit(
        AugmentedSequence(x_train, y_train, batch),
        validation_data=(x_val, y_val),
        epochs=epochs,
        class_weight=weights,
        callbacks=[
            keras.callbacks.EarlyStopping(monitor="val_loss", patience=8, restore_best_weights=True),
            keras.callbacks.ReduceLROnPlateau(monitor="val_loss", factor=0.5, patience=4),
        ],
        verbose=2,
    )
    return model, {"class_weights": weights, "history": {k: [float(v) for v in vs] for k, vs in history.history.items()}}


def evaluate(model: keras.Model, x: np.ndarray, y: np.ndarray) -> dict:
    pred = model.predict(x, verbose=0).argmax(axis=1)
    labels = list(range(len(CLASSES)))
    return {
        "f1_per_class": dict(zip(CLASSES, f1_score(y, pred, labels=labels, average=None, zero_division=0).tolist())),
        "f1_macro_NAO": float(f1_score(y, pred, labels=[0, 1, 2], average="macro", zero_division=0)),
        "confusion_matrix": confusion_matrix(y, pred, labels=labels).tolist(),
        "report": classification_report(y, pred, labels=labels, target_names=CLASSES, zero_division=0, digits=4),
    }


def write_report(path: Path, ev: dict, meta: dict) -> None:
    cm = "\n".join("| " + c + " | " + " | ".join(str(v) for v in row) + " |" for c, row in zip(CLASSES, ev["confusion_matrix"]))
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(
        "# ECG CNN — evaluasi test split CinC 2017\n\n"
        f"Split: `{Path(meta['split']).relative_to(ML_ROOT.parent) if Path(meta['split']).is_absolute() else meta['split']}`, seed {SEED}, epoch terlatih {meta['epochs_run']}.\n\n"
        "F1 per kelas (apa adanya):\n\n"
        + "\n".join(f"- {c}: {v:.4f}" for c, v in ev["f1_per_class"].items())
        + f"\n\nF1 makro N/A/O (metrik CinC 2017): {ev['f1_macro_NAO']:.4f}\n\n"
        "Confusion matrix (baris = label, kolom = prediksi):\n\n"
        "| | " + " | ".join(CLASSES) + " |\n|" + "---|" * (len(CLASSES) + 1) + "\n" + cm + "\n\n"
        "```\n" + ev["report"] + "```\n"
    )


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("root", type=Path)
    parser.add_argument("--split", type=Path, default=ML_ROOT / "splits" / "cinc2017.json")
    parser.add_argument("--epochs", type=int, default=40)
    parser.add_argument("--batch", type=int, default=64)
    args = parser.parse_args()

    split = load_split(args.split)
    data = {name: load_arrays(args.root, set(ids)) for name, ids in split.items()}
    assert data["train"][0].shape[1] == INPUT_LEN
    model, info = train(*data["train"][:2], *data["val"][:2], epochs=args.epochs, batch=args.batch)
    ev = evaluate(model, *data["test"][:2])

    models = ML_ROOT / "models"
    models.mkdir(exist_ok=True)
    model.save(models / "ecg_cnn.keras")
    meta = {"split": str(args.split), "epochs_run": len(info["history"]["loss"]), "seed": SEED, **info, "test": ev}
    (models / "ecg_cnn_train.json").write_text(json.dumps(meta, indent=1) + "\n")
    write_report(ML_ROOT / "reports" / "ecg_eval.md", ev, meta)
    print(ev["report"])


if __name__ == "__main__":
    main()
