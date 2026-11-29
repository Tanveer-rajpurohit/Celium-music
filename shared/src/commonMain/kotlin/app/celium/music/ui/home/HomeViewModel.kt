package app.celium.music.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.celium.music.sources.ytmusic.DefaultFeed
import app.celium.music.sources.ytmusic.FeedShelf
import app.celium.music.sources.ytmusic.FeedSourceState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HomeState(
    val shelves: List<FeedShelf> = emptyList(),
    val sources: List<FeedSourceState> = emptyList(),
    val loading: Boolean = true,
) {
    /** Required sources that failed, for the per-shelf retry message. */
    val failed get() = sources.filter { it.error != null }
}

sealed interface HomeEvent {
    data object Retry : HomeEvent
}

class HomeViewModel(private val feed: DefaultFeed) : ViewModel() {
    private val _state = MutableStateFlow(HomeState())
    val state: StateFlow<HomeState> = _state
    private var job: Job? = null

    init { load() }

    fun onEvent(e: HomeEvent) = when (e) {
        HomeEvent.Retry -> load()
    }

    private fun load() {
        job?.cancel()
        job = viewModelScope.launch {
            feed.load().collect { snap ->
                _state.update { old ->
                    // Keep showing old shelves while a retry is loading.
                    HomeState(shelves = snap.shelves.ifEmpty { old.shelves }, sources = snap.sources, loading = snap.loading)
                }
            }
        }
    }
}
