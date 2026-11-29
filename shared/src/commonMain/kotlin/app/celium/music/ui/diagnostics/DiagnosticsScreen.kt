package app.celium.music.ui.diagnostics

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.celium.music.player.PlaybackStatus
import app.celium.music.sources.ytmusic.ResolveAttempt
import app.celium.music.ui.theme.CeliumColors
import app.celium.music.ui.theme.CeliumType
import app.celium.music.ui.theme.Radius
import app.celium.music.ui.theme.Space

/** Debug-only screen to check the guest lane and playback on a real device (see PROGRESS.md). */
@Composable
fun DiagnosticsScreen(vm: DiagnosticsViewModel, onBack: () -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    LazyColumn(
        Modifier.fillMaxSize().background(CeliumColors.Background).safeDrawingPadding().padding(horizontal = Space.m),
        verticalArrangement = Arrangement.spacedBy(Space.m),
    ) {
        item {
            Row(Modifier.fillMaxWidth().padding(top = Space.m), verticalAlignment = Alignment.CenterVertically) {
                ActionButton("‹ Back", onClick = onBack)
                BasicText("Diagnostics", Modifier.padding(start = Space.m).semantics { heading() }, style = CeliumType.Title)
            }
        }
        item { SessionCard(state, vm::onEvent) }
        item { PlaybackCard(state, vm::onEvent) }
        item { NetworkCard(state) }
        item { BasicText("Screenshot this screen and send it in the Claude session.", Modifier.padding(bottom = Space.xl), style = CeliumType.Caption) }
    }
}

@Composable
private fun SessionCard(state: DiagnosticsState, onEvent: (DiagnosticsEvent) -> Unit) = Card("Guest session") {
    val s = state.session
    when {
        state.sessionError != null -> BasicText(state.sessionError, style = CeliumType.Body.copy(color = CeliumColors.Error))
        s == null -> BasicText("Getting a guest session…", style = CeliumType.Body)
        else -> {
            Line("Session", "#${s.id}")
            Line("visitorData", "${s.visitorData.take(8)}… (${s.visitorData.length} chars)")
            Line("Status", if (s.blockedAt == null) "active" else "blocked")
            Line("Account used", "no (guest only)")
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
        ActionButton("Refresh") { onEvent(DiagnosticsEvent.Refresh) }
        ActionButton("New guest session") { onEvent(DiagnosticsEvent.NewGuestSession) }
    }
}

@Composable
private fun PlaybackCard(state: DiagnosticsState, onEvent: (DiagnosticsEvent) -> Unit) = Card("Test playback") {
    BasicText("Tap a song. The app looks up the audio as a guest and plays it.", style = CeliumType.Caption)
    if (!state.playerAvailable) state.playerUnavailableReason?.let { BasicText(it, style = CeliumType.Caption.copy(color = CeliumColors.Warning)) }
    state.songs.forEach { song ->
        ActionButton(
            text = song.label,
            modifier = Modifier.fillMaxWidth(),
            enabled = state.test?.running != true,
        ) { onEvent(DiagnosticsEvent.TestPlayback(song)) }
    }
    val test = state.test ?: return@Card
    BasicText(test.song.label, style = CeliumType.Headline)
    if (test.running) BasicText("Looking up stream…", style = CeliumType.Body)
    test.attempts.forEach { AttemptRow(it) }
    test.outcome?.let {
        BasicText(it, style = CeliumType.Body.copy(color = if (test.success) CeliumColors.Success else CeliumColors.Error))
    }
    test.streamInfo?.let { BasicText(it, style = CeliumType.Mono) }
    if (test.success && state.playerAvailable) {
        val p = state.player
        val playerText = when (p.status) {
            PlaybackStatus.Error -> "Player error: ${p.error}"
            else -> "Player: ${p.status.name.lowercase()} · ${p.positionMs / 1000}s / ${p.durationMs / 1000}s"
        }
        BasicText(playerText, style = CeliumType.Body.copy(color = if (p.status == PlaybackStatus.Error) CeliumColors.Error else CeliumColors.TextPrimary))
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            ActionButton(if (p.status == PlaybackStatus.Playing) "Pause" else "Play") { onEvent(DiagnosticsEvent.TogglePause) }
            ActionButton("Stop") { onEvent(DiagnosticsEvent.Stop) }
        }
    }
}

@Composable
private fun AttemptRow(a: ResolveAttempt) {
    val color = if (a.ok && a.error == null) CeliumColors.Success else CeliumColors.TextSecondary
    val detail = buildList {
        add(a.playability ?: "no response")
        a.reason?.let { add("\"$it\"") }
        a.itag?.let { add("itag $it") }
        a.probeStatus?.let { add("probe HTTP $it") }
        a.lateProbeStatus?.let { add("late $it") }
        a.error?.let { add(it) }
    }.joinToString(" · ")
    BasicText("${a.client}: $detail", style = CeliumType.Mono.copy(color = color))
}

@Composable
private fun NetworkCard(state: DiagnosticsState) = Card("Network (newest first, header names only)") {
    if (state.network.isEmpty()) BasicText("No requests yet.", style = CeliumType.Caption)
    state.network.forEach { e ->
        val leak = e.headerNames.any { it.equals("Cookie", true) || it.equals("Authorization", true) }
        BasicText(
            "${e.lane} ${e.method} ${e.url.take(80)}\n  headers: ${e.headerNames.joinToString()}${if (leak) "  ⚠ CREDENTIAL" else ""}",
            style = CeliumType.Mono.copy(color = if (leak) CeliumColors.Error else CeliumColors.TextSecondary),
        )
    }
}

@Composable
private fun Card(title: String, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.m)).background(CeliumColors.Surface).padding(Space.m),
        verticalArrangement = Arrangement.spacedBy(Space.s),
    ) {
        BasicText(title, Modifier.semantics { heading() }, style = CeliumType.Headline)
        content()
    }
}

@Composable
private fun Line(label: String, value: String) = Row {
    BasicText("$label: ", style = CeliumType.Caption)
    BasicText(value, style = CeliumType.Body)
}

@Composable
fun ActionButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    BasicText(
        text,
        modifier
            .clip(RoundedCornerShape(Radius.s))
            .background(if (enabled) CeliumColors.SurfaceRaised else Color.Transparent)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = Space.m, vertical = 14.dp),
        style = CeliumType.Body.copy(color = if (enabled) CeliumColors.TextPrimary else CeliumColors.TextSecondary),
    )
}
