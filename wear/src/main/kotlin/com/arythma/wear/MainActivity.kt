package com.arythma.wear

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.material.MaterialTheme
import com.arythma.shared.log.ArLog
import com.arythma.wear.debug.SensorDebugScreen
import com.arythma.wear.debug.SensorDebugViewModel
import com.arythma.wear.ecg.EcgActivity
import com.arythma.wear.sensor.SensorPermissions
import com.arythma.wear.transport.FullScreenAccess

class MainActivity : ComponentActivity() {
    private val viewModel: SensorDebugViewModel by viewModels()
    private var fullScreenSettings by mutableStateOf<Intent?>(null)

    override fun onResume() {
        super.onResume()
        fullScreenSettings = if (FullScreenAccess.isAllowed(this)) null else FullScreenAccess.settingsIntent(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        viewModel.connect()
        setContent {
            val connection by viewModel.connection.collectAsStateWithLifecycle()
            val ui by viewModel.ui.collectAsStateWithLifecycle()
            val recording by viewModel.recordingState.collectAsStateWithLifecycle()
            val pending by viewModel.pendingCount.collectAsStateWithLifecycle()
            val recordingError by viewModel.recordingError.collectAsStateWithLifecycle()
            var granted by remember { mutableStateOf(SensorPermissions.missing(this).isEmpty()) }
            val launcher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestMultiplePermissions()
            ) { result ->
                granted = SensorPermissions.missing(this).isEmpty()
                ArLog.i("wear", "permission result $result")
            }

            LaunchedEffect(Unit) {
                if (!granted) launcher.launch(SensorPermissions.required)
            }
            LaunchedEffect(ui.running) {
                if (ui.running) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }

            MaterialTheme {
                SensorDebugScreen(
                    connection = connection,
                    ui = ui,
                    recording = recording,
                    pendingCount = pending,
                    recordingError = recordingError,
                    permissionsGranted = granted,
                    onRequestPermissions = { launcher.launch(SensorPermissions.required) },
                    onResolve = { viewModel.resolve(this) },
                    onToggle = viewModel::toggle,
                    onToggleRecording = viewModel::toggleBackgroundRecording,
                    onRecordEcg = { startActivity(Intent(this, EcgActivity::class.java)) },
                    onAllowEcgPopup = fullScreenSettings?.let { intent -> { startActivity(intent) } }
                )
            }
        }
    }
}
