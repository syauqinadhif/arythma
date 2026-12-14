package com.arythma.mobile.ui.history

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.arythma.mobile.data.db.ArythmaDatabase
import com.arythma.mobile.data.db.EpisodeEntity
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

@HiltViewModel
class HistoryViewModel @Inject constructor(db: ArythmaDatabase) : ViewModel() {
    val episodes: StateFlow<List<EpisodeEntity>?> = db.episodes().observeAll()
        .map<List<EpisodeEntity>, List<EpisodeEntity>?> { it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

sealed interface EpisodeDetailState {
    data object Loading : EpisodeDetailState

    data object NotFound : EpisodeDetailState

    data class Ready(val episode: EpisodeEntity) : EpisodeDetailState
}

@HiltViewModel
class EpisodeDetailViewModel @Inject constructor(db: ArythmaDatabase, handle: SavedStateHandle) : ViewModel() {
    private val id: Long? = handle.get<Long>(ARG_ID)

    val state: StateFlow<EpisodeDetailState> = (id?.let { db.episodes().observe(it) } ?: flowOf(null))
        .map { if (it == null) EpisodeDetailState.NotFound else EpisodeDetailState.Ready(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EpisodeDetailState.Loading)

    companion object {
        const val ARG_ID = "id"
    }
}
