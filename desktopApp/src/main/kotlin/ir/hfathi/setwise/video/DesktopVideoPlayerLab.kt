package ir.hfathi.setwise.video

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.SwingPanel
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ir.hfathi.setwise.resources.UiText

internal object DesktopVideoSample {
    const val URL = "https://media.w3.org/2010/05/sintel/trailer.mp4"
    const val UNSUPPORTED_URL = "https://media.w3.org/2010/05/sintel/trailer.ogv"
    const val MISSING_URL = "https://media.w3.org/2010/05/sintel/setwise-missing-sample.mp4"
}

@Composable
fun DesktopVideoPlayerLab(owner: DesktopVideoPlayerOwner, labels: VideoPlayerLabels,
    colors: VideoPlayerColors, onBack: () -> Unit) {
    val player = remember(owner) { owner.obtain() }
    val state by player.state.collectAsState()
    val component by player.surface.collectAsState()
    val nativeLabels = labels.forPlatform(VideoLabPlatform.Desktop)
    DisposableEffect(player) { onDispose { player.dispose() } }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(labels.text(UiText.PublicSampleNotice), color = colors.foreground)
        Text(labels.text(UiText.SintelCredit), color = colors.foreground)
        VideoPlayerScreen(player, nativeLabels, colors, onBack) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                val current = component
                if (current != null) key(current) {
                    SwingPanel(
                        modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth().aspectRatio(16f / 9f),
                        factory = { current },
                        // JFXPanel may expose no Swing accessibility context; the shared
                        // media Surface already supplies the localized Compose semantics.
                        update = { it.accessibleContext?.accessibleName = nativeLabels.mediaDescription },
                    )
                } else Box(Modifier.widthIn(max = 640.dp).fillMaxWidth().aspectRatio(16f / 9f))
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val alive = state.phase != VideoPhase.Disposed
            val ready = state.phase in setOf(VideoPhase.Paused, VideoPhase.Playing, VideoPhase.Ended)
            LabButton(labels.text(UiText.VideoLoadHttps), alive, colors) { player.prepare(DesktopVideoSample.URL) }
            LabButton(labels.text(UiText.VideoMidpoint), ready, colors) { player.seekTo(state.durationMs / 2) }
            LabButton(labels.text(UiText.VideoEnd), ready, colors) { player.seekTo(state.durationMs) }
            LabButton(labels.text(UiText.VideoTestInvalidUrl), alive, colors) { player.prepare("invalid") }
            LabButton(labels.text(UiText.VideoTestUnsupportedFormat), alive, colors) { player.prepare(DesktopVideoSample.UNSUPPORTED_URL) }
            LabButton(labels.text(UiText.VideoTestNetwork), alive, colors) { player.prepare(DesktopVideoSample.MISSING_URL) }
        }
    }
}

@Composable
private fun LabButton(text: String, enabled: Boolean, colors: VideoPlayerColors, action: () -> Unit) {
    Button(onClick = action, enabled = enabled,
        colors = ButtonDefaults.buttonColors(containerColor = colors.action, contentColor = colors.onAction),
        modifier = Modifier.semantics { contentDescription = text }) { Text(text) }
}
