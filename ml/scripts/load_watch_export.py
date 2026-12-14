"""Summarise (and optionally plot) a session export from the phone app.

Usage: python scripts/load_watch_export.py <export.zip|dir> [--plot out.png]
"""

from __future__ import annotations

import argparse
from pathlib import Path

from arythma_ml.watch_export import WatchExport, load_export


def summarise(export: WatchExport) -> str:
    m = export.meta
    lines = [
        f"session {export.session_id} (format v{m['formatVersion']}, app {m['appVersion']}, {m['phoneModel']})",
        f"batches: {len(export.batches)}  missing seq: {len(export.missing_seqs())}",
        f"ppg samples: {len(export.ppg)}  acc samples: {len(export.acc)}",
        f"ibi: {len(export.ibi)} ({len(export.valid_ibi_ms())} valid)",
        f"batches with PPG gap: {int(export.flag_set('PPG_GAP').sum())}, "
        f"paused for ECG: {int(export.flag_set('PAUSED_FOR_ECG').sum())}",
    ]
    for ecg_id, df in export.ecg.items():
        lead_off = float((df["lead_off"] != 0).mean()) if len(df) else 0.0
        lines.append(f"ecg {ecg_id}: {len(df)} samples, lead-off {lead_off:.1%}")
    return "\n".join(lines)


def plot(export: WatchExport, out: Path) -> None:
    import matplotlib

    matplotlib.use("Agg")
    import matplotlib.pyplot as plt

    rows = 2 + len(export.ecg)
    fig, axes = plt.subplots(rows, 1, figsize=(12, 2.5 * rows), squeeze=False)
    t, ppg = export.ppg_signal()
    axes[0][0].plot((t - t[0]) / 1000 if len(t) else t, ppg, lw=0.5)
    axes[0][0].set_title("PPG green (raw)")
    t, mag = export.acc_magnitude_ms2()
    axes[1][0].plot((t - t[0]) / 1000 if len(t) else t, mag, lw=0.5)
    axes[1][0].set_title("|ACC| (m/s², unverified scale)")
    for ax, (ecg_id, df) in zip((a[0] for a in axes[2:]), export.ecg.items()):
        ax.plot((df["t_ms"] - df["t_ms"].iloc[0]) / 1000, df["ecg_mv"], lw=0.5)
        ax.set_title(f"ECG {ecg_id} (mV)")
    for ax in axes[:, 0]:
        ax.set_xlabel("s")
    fig.tight_layout()
    fig.savefig(out, dpi=120)


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("export", type=Path)
    parser.add_argument("--plot", type=Path, default=None)
    args = parser.parse_args()
    export = load_export(args.export)
    print(summarise(export))
    if args.plot:
        plot(export, args.plot)
        print(f"plot written to {args.plot}")


if __name__ == "__main__":
    main()
