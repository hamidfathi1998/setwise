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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.HtmlElementView
import kotlinx.browser.document
import kotlinx.browser.window
import org.w3c.dom.HTMLElement
import org.w3c.dom.events.Event
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.js

private const val SAMPLE_URL = "https://interactive-examples.mdn.mozilla.net/media/cc0-videos/flower.mp4"
private const val CORS_DENIED_URL = "https://media.w3.org/2010/05/sintel/trailer.mp4"
private const val UNSUPPORTED_URL = "https://raw.githubusercontent.com/mdn/interactive-examples/main/LICENSE"
private const val MISSING_URL = "https://interactive-examples.mdn.mozilla.net/media/cc0-videos/setwise-missing.mp4"

@Composable
fun WebVideoPlayerLab(labels: VideoPlayerLabels, colors: VideoPlayerColors, onBack: () -> Unit) {
    val player = remember { WebVideoPlayer() }
    val state by player.state.collectAsState()
    val media by player.surface.collectAsState()
    val fa = labels == VideoPlayerLabels.Persian
    val nativeLabels = labels.copy(
        title = if (fa) "آزمایش پخش واقعی مرورگر" else "Browser playback lab",
        mediaDescription = if (fa) "ویدیوی نمونهٔ گل؛ تصویر بدون آینه‌سازی" else "Flower sample video; unmirrored picture",
    )
    DisposableEffect(player) {
        val visibility: (Event) -> Unit = { if (isPageHidden()) player.pause() }
        val pageHide: (Event) -> Unit = { player.pause() }
        document.addEventListener("visibilitychange", visibility)
        window.addEventListener("pagehide", pageHide)
        onDispose {
            document.removeEventListener("visibilitychange", visibility)
            window.removeEventListener("pagehide", pageHide)
            player.dispose()
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(if (fa) "پخش واقعی نمونهٔ عمومی؛ محتوای تمرینی نیست." else "Real public sample playback; not workout content.", color = colors.foreground)
        Text("Flower | MDN interactive examples | CC0 1.0", color = colors.foreground)
        VideoPlayerScreen(player, nativeLabels, colors, onBack) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                HtmlElementView(
                    factory = { document.createElement("div") as HTMLElement },
                    modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth().aspectRatio(16f / 9f),
                    update = { host ->
                        host.setAttribute("dir", "ltr")
                        val current = media
                        if (host.firstChild !== current) {
                            while (host.firstChild != null) host.removeChild(host.firstChild!!)
                            current?.let { host.appendChild(it) }
                        }
                        current?.setAttribute("aria-label", nativeLabels.mediaDescription)
                    },
                    onRelease = { player.dispose() },
                )
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val alive = state.phase != VideoPhase.Disposed
            val ready = state.phase in setOf(VideoPhase.Paused, VideoPhase.Playing, VideoPhase.Ended)
            LabButton(if (fa) "بارگذاری نمونهٔ HTTPS" else "Load HTTPS sample", alive, colors) { player.prepare(SAMPLE_URL) }
            LabButton(if (fa) "رفتن به نیمه" else "Seek to midpoint", ready, colors) { player.seekTo(state.durationMs / 2) }
            LabButton(if (fa) "رفتن به پایان" else "Seek to end", ready, colors) { player.seekTo(state.durationMs) }
            LabButton(if (fa) "آزمایش نشانی نامعتبر" else "Test invalid URL", alive, colors) { player.prepare("invalid") }
            LabButton(if (fa) "آزمایش رد شدن CORS" else "Test CORS denial", alive, colors) { player.prepare(CORS_DENIED_URL) }
            LabButton(if (fa) "آزمایش پاسخ پشتیبانی‌نشده" else "Test unsupported response", alive, colors) { player.prepare(UNSUPPORTED_URL) }
            LabButton(if (fa) "آزمایش خطای شبکه" else "Test network error", alive, colors) { player.prepare(MISSING_URL) }
        }
    }
}

// kotlinx-browser 0.5.0 does not declare Document.hidden on either target.
@OptIn(ExperimentalWasmJsInterop::class)
private fun isPageHidden(): Boolean = js("document.visibilityState === 'hidden'")

@Composable
private fun LabButton(text: String, enabled: Boolean, colors: VideoPlayerColors, action: () -> Unit) {
    Button(onClick = action, enabled = enabled,
        colors = ButtonDefaults.buttonColors(containerColor = colors.action, contentColor = colors.onAction),
        modifier = Modifier.semantics { contentDescription = text }) { Text(text) }
}
