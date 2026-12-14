"""Download the published DeepBeat weights (GPL-3.0, github.com/AshleyLab/deepbeat) into ml/models/.

The file is checked against a pinned SHA-256; ``load_deepbeat`` refuses configs with code-carrying layers.
"""

from __future__ import annotations

import hashlib
import urllib.request

from arythma_ml.config import ML_ROOT

URL = "https://raw.githubusercontent.com/AshleyLab/deepbeat/master/deepbeat.h5"
SHA256 = "6df126f88855388f8706ea6e158b80902752a019b1f3c26d3ceab22991e4eee3"


def main() -> None:
    target = ML_ROOT / "models" / "deepbeat.h5"
    target.parent.mkdir(exist_ok=True)
    if not target.exists():
        with urllib.request.urlopen(URL, timeout=60) as r:
            target.write_bytes(r.read())
    digest = hashlib.sha256(target.read_bytes()).hexdigest()
    if digest != SHA256:
        target.unlink()
        raise SystemExit(f"sha256 mismatch ({digest}); file removed")
    print(f"{target} ok")


if __name__ == "__main__":
    main()
