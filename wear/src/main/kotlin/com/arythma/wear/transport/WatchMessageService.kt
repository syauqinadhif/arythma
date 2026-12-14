package com.arythma.wear.transport

import android.app.ForegroundServiceStartNotAllowedException
import android.os.Build
import com.arythma.shared.DataLayerPaths
import com.arythma.shared.log.ArLog
import com.arythma.shared.protocol.Command
import com.arythma.shared.protocol.ProtocolCodec
import com.arythma.wear.graph
import com.arythma.wear.recording.RecordingService
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService

/** Receives commands from the phone (`/arythma/v1/cmd/...`). */
class WatchMessageService : WearableListenerService() {
    override fun onMessageReceived(event: MessageEvent) {
        val command = runCatching { ProtocolCodec.decode<Command>(event.data) }.getOrNull()
        ArLog.i(SCOPE, "command ${event.path} $command")
        when (event.path) {
            DataLayerPaths.CMD_START -> startRecording(command ?: Command(issuedAtEpochMs = System.currentTimeMillis()))
            DataLayerPaths.CMD_STOP -> stopRecording()
            DataLayerPaths.CMD_REQUEST_ECG -> WatchNotifications.showEcgRequest(this)
            else -> ArLog.w(SCOPE, "unknown path ${event.path}")
        }
        graph.requestStatusUpdate()
    }

    private fun startRecording(command: Command) {
        try {
            RecordingService.start(this, command.scheme, command.intervalOnMin, command.intervalOffMin)
        } catch (e: IllegalStateException) {
            // Android 12+ blocks starting a foreground service from the background; ask the user instead.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && e is ForegroundServiceStartNotAllowedException) {
                ArLog.w(SCOPE, "cannot start recording from background, asking user")
                WatchNotifications.showStartRequest(this, command)
            } else {
                throw e
            }
        }
    }

    private fun stopRecording() {
        try {
            RecordingService.stop(this)
        } catch (e: IllegalStateException) {
            ArLog.w(SCOPE, "stop ignored, recording not running: ${e.message}")
        }
    }

    private companion object {
        const val SCOPE = "cmd"
    }
}
