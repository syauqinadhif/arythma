"""Regenerate ml/golden/*.json used by the Kotlin parity tests."""

from arythma_ml.golden import write

if __name__ == "__main__":
    print(f"wrote {write()}")
