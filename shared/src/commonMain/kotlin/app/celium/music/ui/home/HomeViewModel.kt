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

class HomeViewModel(
    private val feed: DefaultFeed,
    /** Personal shelves from local history (empty until there's enough listening). */
    private val personal: suspend (List<FeedShelf>) -> List<FeedShelf> = { emptyList() },
) : ViewModel() {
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
                val mine = if (!snap.loading) runCatching { personal(snap.shelves) }.getOrDefault(emptyList()) else emptyList()
                _state.update { old ->
                    // Keep showing old shelves while a retry is loading.
                    HomeState(shelves = merge(snap.shelves.ifEmpty { old.shelves }, mine), sources = snap.sources, loading = snap.loading)
                }
            }
        }
    }
}

/**
 * Personal Quick picks replace the generic ones; On repeat / Rediscover go after the mixes.
 * Songs already shown in a personal shelf are not repeated elsewhere.
 */
internal fun merge(feed: List<FeedShelf>, personal: List<FeedShelf>): List<FeedShelf> {
    if (personal.isEmpty()) return feed
    val quick = personal.firstOrNull { it.kind == app.celium.music.sources.ytmusic.FeedKind.QuickPicks }
    val rest = personal.filter { it.kind != app.celium.music.sources.ytmusic.FeedKind.QuickPicks }
    val base = feed.map { if (it.kind == app.celium.music.sources.ytmusic.FeedKind.QuickPicks && quick != null) quick else it }
        .let { if (quick != null && it.none { s -> s.kind == app.celium.music.sources.ytmusic.FeedKind.QuickPicks }) listOf(quick) + it else it }
    val insertAt = base.indexOfLast { it.kind == app.celium.music.sources.ytmusic.FeedKind.LanguageMix || it.kind == app.celium.music.sources.ytmusic.FeedKind.ForYou }.let { if (it < 0) minOf(2, base.size) else it + 1 }
    return base.take(insertAt) + rest + base.drop(insertAt)
}
