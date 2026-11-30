package app.celium.music.ui.home

import androidx.lifecycle.ViewModel
import app.celium.music.feed.HomeFeed
import app.celium.music.feed.HomeFeedState
import kotlinx.coroutines.flow.StateFlow

sealed interface HomeEvent {
    data object Retry : HomeEvent
}

/** Home screen state comes straight from the app-wide [HomeFeed] (built once, shared). */
class HomeViewModel(private val feed: HomeFeed) : ViewModel() {
    val state: StateFlow<HomeFeedState> = feed.state

    // Fresh feed every time Home opens (the saved copy only fills the screen while it builds).
    init { feed.refreshAfterListening() }

    fun onEvent(e: HomeEvent) = when (e) {
        HomeEvent.Retry -> feed.refresh()
    }
}
