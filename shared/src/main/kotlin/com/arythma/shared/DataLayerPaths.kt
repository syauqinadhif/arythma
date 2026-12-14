package com.arythma.shared

object DataLayerPaths {
    private const val ROOT = "/arythma/v1"

    const val BATCH = "$ROOT/batch"
    const val ECG = "$ROOT/ecg"
    const val CMD_START = "$ROOT/cmd/start"
    const val CMD_STOP = "$ROOT/cmd/stop"
    const val CMD_REQUEST_ECG = "$ROOT/cmd/request_ecg"
    const val STATUS = "$ROOT/status"
    const val CMD_PREFIX = "$ROOT/cmd"
}
