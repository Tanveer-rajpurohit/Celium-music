package app.celium.music.data

import app.celium.music.ui.theme.AccentChoice
import app.celium.music.ui.theme.Appearance
import app.celium.music.ui.theme.FontChoice
import app.celium.music.ui.theme.GlassLevel
import app.celium.music.ui.theme.PlayerBackground
import app.celium.music.ui.theme.ThemeMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Appearance settings: read once at start, applied live, saved on every change. */
class AppearanceStore(private val settings: SettingsStore, private val scope: CoroutineScope) {
    private val _state = MutableStateFlow(Appearance())
    val state: StateFlow<Appearance> = _state

    suspend fun load() {
        fun <E : Enum<E>> pick(v: String?, all: Array<E>, default: E) = all.firstOrNull { it.name == v } ?: default
        val d = Appearance()
        _state.value = Appearance(
            theme = pick(settings.get(K_THEME), ThemeMode.entries.toTypedArray(), d.theme),
            accent = pick(settings.get(K_ACCENT), AccentChoice.entries.toTypedArray(), d.accent),
            dynamicAccent = settings.get(K_DYNAMIC)?.toBooleanStrictOrNull() ?: d.dynamicAccent,
            glass = pick(settings.get(K_GLASS), GlassLevel.entries.toTypedArray(), d.glass),
            playerBackground = pick(settings.get(K_PLAYER_BG), PlayerBackground.entries.toTypedArray(), d.playerBackground),
            font = pick(settings.get(K_FONT), FontChoice.entries.toTypedArray(), d.font),
            dotLogo = settings.get(K_DOT)?.toBooleanStrictOrNull() ?: d.dotLogo,
            reduceMotion = settings.get(K_MOTION)?.toBooleanStrictOrNull() ?: d.reduceMotion,
            swipeActions = settings.get(K_SWIPE)?.toBooleanStrictOrNull() ?: d.swipeActions,
            lyricsScale = settings.get(K_LYRICS)?.toFloatOrNull()?.coerceIn(0.8f, 1.6f) ?: d.lyricsScale,
            breathingArt = settings.get(K_BREATHE)?.toBooleanStrictOrNull() ?: d.breathingArt,
        )
    }

    fun update(change: (Appearance) -> Appearance) {
        val a = change(_state.value)
        _state.value = a
        scope.launch {
            settings.put(K_THEME, a.theme.name); settings.put(K_ACCENT, a.accent.name); settings.put(K_DYNAMIC, a.dynamicAccent.toString())
            settings.put(K_GLASS, a.glass.name); settings.put(K_PLAYER_BG, a.playerBackground.name); settings.put(K_FONT, a.font.name)
            settings.put(K_DOT, a.dotLogo.toString()); settings.put(K_MOTION, a.reduceMotion.toString()); settings.put(K_SWIPE, a.swipeActions.toString())
            settings.put(K_LYRICS, a.lyricsScale.toString()); settings.put(K_BREATHE, a.breathingArt.toString())
        }
    }

    private companion object {
        const val K_THEME = "ui_theme"; const val K_ACCENT = "ui_accent"; const val K_DYNAMIC = "ui_dynamic_accent"
        const val K_GLASS = "ui_glass"; const val K_PLAYER_BG = "ui_player_bg"; const val K_FONT = "ui_font"
        const val K_DOT = "ui_dot_logo"; const val K_MOTION = "ui_reduce_motion"; const val K_SWIPE = "ui_swipe"
        const val K_LYRICS = "ui_lyrics_scale"; const val K_BREATHE = "ui_breathing_art"
    }
}
