package ir.hfathi.setwise.video

import android.content.Context
import android.content.res.Configuration
import android.graphics.SurfaceTexture
import android.view.Surface
import android.view.TextureView
import android.view.View
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel

/** Owns no Activity/View context. Configuration changes retain one paused player and its position. */
class AndroidVideoPlayerViewModel : ViewModel() {
    private var active: AndroidVideoPlayer? = null

    fun obtain(): AndroidVideoPlayer {
        val existing = active
        if (existing != null && existing.state.value.phase != VideoPhase.Disposed) return existing
        return AndroidVideoPlayer().also { active = it }
    }

    override fun onCleared() { active?.dispose() }
}

@Composable
fun AndroidVideoPlayerLab(labels: VideoPlayerLabels, colors: VideoPlayerColors, onBack: () -> Unit) {
    val activity = checkNotNull(LocalActivity.current)
    val owner: AndroidVideoPlayerViewModel = viewModel()
    val player = remember(owner) { owner.obtain() }
    val state by player.state.collectAsState()
    val frameRendered by player.frameRendered.collectAsState()
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val fa = labels == VideoPlayerLabels.Persian
    DisposableEffect(player, activity) {
        onDispose { if (!activity.isChangingConfigurations) player.dispose() }
    }
    val nativeLabels = labels.copy(
        title = if (fa) "آزمایش پخش واقعی Android" else "Android playback lab",
        mediaDescription = if (fa) "ویدیوی نمونهٔ Sintel؛ تصویر بدون آینه‌سازی" else "Sintel sample video; unmirrored picture",
    )
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(if (fa) "پخش واقعی نمونهٔ عمومی؛ محتوای تمرینی نیست." else "Real public sample playback; not workout content.", color = colors.foreground)
        Text("Sintel (trailer) © Blender Foundation | durian.blender.org | CC BY 3.0", color = colors.foreground)
        VideoPlayerScreen(player, nativeLabels, colors, onBack, releaseOnDispose = false) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                AndroidView(
                    factory = { context -> VideoTextureView(context, player) },
                    modifier = if (landscape) Modifier.widthIn(max = 360.dp).aspectRatio(16f / 9f)
                    else Modifier.fillMaxWidth().aspectRatio(16f / 9f),
                    update = { view -> view.keepScreenOn = state.phase == VideoPhase.Playing },
                    onRelease = { it.detach() },
                )
            }
        }
        if (frameRendered) Text(if (fa) "تصویر ویدیو دریافت شد" else "Video frame received", color = colors.foreground)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LabButton(if (fa) "بارگذاری نمونهٔ HTTPS" else "Load HTTPS sample", state.phase != VideoPhase.Disposed, colors) {
                player.prepare(AndroidVideoSample.URL)
            }
            val ready = state.phase in setOf(VideoPhase.Paused, VideoPhase.Playing, VideoPhase.Ended)
            LabButton(if (fa) "رفتن به نیمه" else "Seek to midpoint", ready, colors) { player.seekTo(state.durationMs / 2) }
            LabButton(if (fa) "رفتن به پایان" else "Seek to end", ready, colors) { player.seekTo(state.durationMs) }
            LabButton(if (fa) "آزمایش خطای شبکه" else "Test network error", state.phase != VideoPhase.Disposed, colors) {
                player.prepare(AndroidVideoSample.MISSING_URL)
            }
        }
    }
}

/** Surface lifetime belongs to its View; the player does not retain an Activity or View. */
private class VideoTextureView(context: Context, private val player: AndroidVideoPlayer) : TextureView(context), TextureView.SurfaceTextureListener {
    // The retained player stores this identity, never the View or its Activity context.
    private val surfaceToken = Any()
    private var ownedSurface: Surface? = null

    init {
        layoutDirection = View.LAYOUT_DIRECTION_LTR
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        surfaceTextureListener = this
    }
    override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
        val surface = Surface(texture)
        ownedSurface = surface
        player.attachSurface(surfaceToken, surface)
    }
    override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) = Unit
    override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit
    override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
        detach()
        return true
    }
    fun detach() {
        player.attachSurface(surfaceToken, null)
        ownedSurface?.release()
        ownedSurface = null
    }
}

@Composable
private fun LabButton(text: String, enabled: Boolean, colors: VideoPlayerColors, action: () -> Unit) {
    Button(onClick = action, enabled = enabled,
        colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = colors.action, contentColor = colors.onAction),
        modifier = Modifier.semantics { contentDescription = text }) { Text(text) }
}
