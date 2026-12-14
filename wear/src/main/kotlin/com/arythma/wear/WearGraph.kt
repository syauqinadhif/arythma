package com.arythma.wear

import android.content.Context
import com.arythma.wear.recording.RecordingEngine
import com.arythma.wear.sensor.HealthServiceConnector
import com.arythma.wear.sensor.SensorError
import com.arythma.wear.storage.PendingStore
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow

/** Process-wide singletons shared by activities and services. */
class WearGraph(context: Context) {
    val connector = HealthServiceConnector(context)
    val store = PendingStore(File(context.filesDir, "pending"))
    val activeEngine = MutableStateFlow<RecordingEngine?>(null)
    val lastRecordingError = MutableStateFlow<SensorError?>(null)
    val pendingCount = MutableStateFlow(store.pendingCount())

    fun refreshPendingCount() {
        pendingCount.value = store.pendingCount()
    }
}

val Context.graph: WearGraph
    get() = (applicationContext as ArythmaWearApp).graph
