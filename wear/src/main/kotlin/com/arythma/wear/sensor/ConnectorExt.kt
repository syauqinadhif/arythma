package com.arythma.wear.sensor

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** Connects if needed and waits; returns false on failure or timeout. */
suspend fun HealthServiceConnector.awaitConnected(timeoutMs: Long = 15_000): Boolean {
    connect()
    val settled = withTimeoutOrNull(timeoutMs) {
        state.first { it is ConnectionState.Connected || it is ConnectionState.Failed }
    }
    return settled is ConnectionState.Connected
}
