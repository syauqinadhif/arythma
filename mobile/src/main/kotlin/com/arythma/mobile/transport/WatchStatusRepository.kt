package com.arythma.mobile.transport

import com.arythma.shared.protocol.WatchStatus
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class ReceivedStatus(val status: WatchStatus, val receivedAtEpochMs: Long)

@Singleton
class WatchStatusRepository @Inject constructor() {
    private val _latest = MutableStateFlow<ReceivedStatus?>(null)
    val latest: StateFlow<ReceivedStatus?> = _latest

    fun update(status: WatchStatus, receivedAtEpochMs: Long = System.currentTimeMillis()) {
        _latest.value = ReceivedStatus(status, receivedAtEpochMs)
    }
}
