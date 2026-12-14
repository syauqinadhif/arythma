"""Write a subject-level split file for a downloaded dataset.

Usage: python scripts/make_splits.py cinc2017 ml/data/cinc2017/training2017 [--out ml/splits/cinc2017.json]
"""

from __future__ import annotations

import argparse
from pathlib import Path

from arythma_ml.config import ML_ROOT
from arythma_ml.datasets import cinc2017, ppg_dalia
from arythma_ml.split import assert_disjoint, save_split, split_subjects, subject_labels

LOADERS = {"cinc2017": cinc2017, "ppg_dalia": ppg_dalia}


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("dataset", choices=sorted(LOADERS))
    parser.add_argument("root", type=Path)
    parser.add_argument("--out", type=Path, default=None)
    args = parser.parse_args()

    pairs = [(r.subject_id, r.label or "unlabelled") for r in LOADERS[args.dataset].load(args.root)]
    split = split_subjects(subject_labels(pairs))
    assert_disjoint(split)
    out = args.out or ML_ROOT / "splits" / f"{args.dataset}.json"
    save_split(split, out, meta={"dataset": args.dataset, "unit": "subject"})
    print(f"{out}: " + ", ".join(f"{k}={len(v)}" for k, v in split.items()))


if __name__ == "__main__":
    main()
