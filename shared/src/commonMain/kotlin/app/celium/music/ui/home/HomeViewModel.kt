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

    init { if (feed.state.value.loading && feed.state.value.shelves.isEmpty()) feed.refresh() }

    fun onEvent(e: HomeEvent) = when (e) {
        HomeEvent.Retry -> feed.refresh()
    }
}
