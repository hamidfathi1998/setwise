package ir.hfathi.setwise.video

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import ir.hfathi.setwise.resources.UiText

data class VideoPlayerColors(val surface: Color, val foreground: Color, val action: Color, val onAction: Color)

/** Reusable controls; copy, colors and the unmirrored native/media surface are injected. */
@Composable
fun VideoPlayerScreen(
    player: VideoPlayerPort,
    labels: VideoPlayerLabels,
    colors: VideoPlayerColors,
    onBack: () -> Unit,
    releaseOnDispose: Boolean = true,
    media: @Composable () -> Unit,
) {
    val state by player.state.collectAsState()
    // A platform owner retaining a player over configuration changes owns final cleanup.
    DisposableEffect(player, releaseOnDispose) {
        onDispose { if (releaseOnDispose) player.onNavigateAway() }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { player.onBackground() }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(labels.title, color = colors.foreground, style = MaterialTheme.typography.headlineSmall)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Surface(color = colors.surface, contentColor = colors.foreground,
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = labels.mediaDescription }) {
                Column(Modifier.padding(16.dp)) { media() }
            }
        }
        Text(labels.phases.getValue(state.phase), Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            color = colors.foreground)
        state.failure?.let { Text(labels.failures.getValue(it), color = colors.foreground) }
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Text(labels.position(state.positionMs, state.durationMs), color = colors.foreground)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PlayerButton(labels.play, state.phase == VideoPhase.Paused || state.phase == VideoPhase.Ended, colors, player::play)
            PlayerButton(labels.pause, state.phase == VideoPhase.Playing, colors, player::pause)
            PlayerButton(labels.seek, state.phase in setOf(VideoPhase.Playing, VideoPhase.Paused, VideoPhase.Ended), colors) {
                player.seekTo(0)
            }
            PlayerButton(labels.retry, state.phase == VideoPhase.Error && state.failure != VideoFailure.InvalidSource,
                colors, player::retry)
            PlayerButton(labels.dispose, state.phase != VideoPhase.Disposed, colors, player::dispose)
            PlayerButton(labels.back, true, colors) { player.onNavigateAway(); onBack() }
        }
    }
}

@Composable
internal fun PlayerButton(label: String, enabled: Boolean, colors: VideoPlayerColors, onClick: () -> Unit) {
    Button(onClick = onClick, enabled = enabled,
        colors = ButtonDefaults.buttonColors(containerColor = colors.action, contentColor = colors.onAction),
        modifier = Modifier.semantics { contentDescription = label }) { Text(label) }
}

/** Explicit manual events drive the fake, never fake a decoder or network capability. */
@Composable
fun VideoPlayerFeasibilityScreen(player: FakeVideoPlayer, labels: VideoPlayerLabels,
    colors: VideoPlayerColors, onBack: () -> Unit) {
    val state by player.state.collectAsState()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(labels.simulation, color = colors.foreground)
        VideoPlayerScreen(player, labels, colors, onBack) { Text(labels.text(UiText.VideoMarker)) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PlayerButton(labels.prepare, state.phase != VideoPhase.Disposed, colors) {
                player.prepare("https://media.example.test/sample.mp4")
            }
            PlayerButton(labels.ready, state.phase == VideoPhase.Preparing, colors) {
                player.completePreparation(player.preparationId, 10_000)
            }
            PlayerButton(labels.advance, state.phase == VideoPhase.Playing, colors) { player.advanceBy(5_000) }
            PlayerButton(labels.simulateFailure, state.phase !in setOf(VideoPhase.Idle, VideoPhase.Disposed), colors) {
                player.fail(player.preparationId)
            }
        }
    }
}
