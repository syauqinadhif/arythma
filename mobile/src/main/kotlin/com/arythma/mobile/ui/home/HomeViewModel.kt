package com.arythma.mobile.ui.home

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.arythma.mobile.R
import com.arythma.mobile.data.db.ArythmaDatabase
import com.arythma.mobile.data.db.EpisodeEntity
import com.arythma.mobile.data.db.WindowStats
import com.arythma.mobile.settings.AppSettings
import com.arythma.mobile.settings.SettingsRepository
import com.arythma.mobile.transport.CommandResult
import com.arythma.mobile.transport.ReceivedStatus
import com.arythma.mobile.transport.WatchCommander
import com.arythma.mobile.transport.WatchStatusRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.Calendar
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeState(
    val status: ReceivedStatus? = null,
    val today: WindowStats = WindowStats(0, 0, 0),
    val latest: EpisodeEntity? = null,
    val settings: AppSettings = AppSettings(),
    @StringRes val message: Int? = null,
    val busy: Boolean = false
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    db: ArythmaDatabase,
    statusRepository: WatchStatusRepository,
    private val settingsRepository: SettingsRepository,
    private val commander: WatchCommander
) : ViewModel() {
    private val ui = MutableStateFlow(Pair<Int?, Boolean>(null, false))

    val state: StateFlow<HomeState> = combine(
        statusRepository.latest,
        db.windowResults().observeStatsSince(startOfToday()),
        db.episodes().observeLatest(),
        settingsRepository.settings,
        ui
    ) { status, today, latest, settings, (msg, busy) -> HomeState(status, today, latest, settings, msg, busy) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeState())

    fun start() = command {
        val s = settingsRepository.current()
        commander.start(s.scheme, s.intervalOnMin, s.intervalOffMin)
    }

    fun stop() = command { commander.stop() }

    fun requestEcg() = command { commander.requestEcg() }

    private fun command(block: suspend () -> CommandResult) {
        if (ui.value.second) return
        ui.value = ui.value.first to true
        viewModelScope.launch {
            val msg = try {
                when (block()) {
                    CommandResult.SENT -> R.string.command_sent
                    CommandResult.NO_WATCH -> R.string.command_no_watch
                    CommandResult.FAILED -> R.string.command_failed
                }
            } finally {
                ui.value = ui.value.first to false
            }
            ui.value = msg to false
        }
    }

    private companion object {
        fun startOfToday(): Long = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
}
