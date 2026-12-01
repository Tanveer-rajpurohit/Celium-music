package app.celium.music.ui.home

import androidx.lifecycle.ViewModel
import app.celium.music.feed.HomeFeed
import app.celium.music.feed.HomeFeedState
import kotlinx.coroutines.flow.StateFlow

sealed interface HomeEvent {
    data object Retry : HomeEvent
    /** Home came into view: show a new set of Quick picks. */
    data object Shown : HomeEvent
}

/** Home screen state comes straight from the app-wide [HomeFeed] (built once, shared). */
class HomeViewModel(private val feed: HomeFeed) : ViewModel() {
    val state: StateFlow<HomeFeedState> = feed.state

    // Build once when Home first appears; after that it refreshes itself every 10 minutes.
    init { if (feed.state.value.shelves.isEmpty()) feed.refreshAfterListening() }

    fun onEvent(e: HomeEvent) = when (e) {
        HomeEvent.Retry -> feed.refresh()
        HomeEvent.Shown -> feed.rotateQuickPicks()
    }
}
