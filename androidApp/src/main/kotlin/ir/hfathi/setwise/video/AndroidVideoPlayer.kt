package ir.hfathi.setwise.video

import android.os.Handler
import android.os.Looper
import android.view.Surface
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.IOException

/** Android-only adapter. Commands, callbacks, timeout and polling share the main thread. */
class AndroidVideoPlayer internal constructor(private val createEngine: () -> AndroidVideoEngine) : VideoPlayerPort {
    constructor() : this({ FrameworkVideoEngine() })

    private val mutableState = MutableStateFlow(VideoState())
    override val state = mutableState.asStateFlow()
    private val frameState = MutableStateFlow(false)
    internal val frameRendered = frameState.asStateFlow()
    internal var nativeEngine: AndroidVideoEngine? = null
        private set
    private val handler = Handler(Looper.getMainLooper())
    private var source: VideoSource? = null
    private var generation = 0L
    private var prepared = false
    private var playing = false
    private var atEnd = false
    private var pendingSeek: Long? = null
    private var surfaceOwner: Any? = null
    private var surface: Surface? = null
    internal var releaseCount = 0
        private set
    private val progress = Runnable { publish() }
    private val preparationTimeout = Runnable { fail(VideoFailure.Unavailable) }

    private fun requireOwner() = check(Looper.myLooper() == Looper.getMainLooper())

    override fun prepare(url: String) {
        requireOwner()
        if (state.value.phase == VideoPhase.Disposed) return
        generation++
        releaseNative()
        source = VideoSource.parse(url)
        prepared = false
        playing = false
        atEnd = false
        pendingSeek = null
        frameState.value = false
        val valid = source
        if (valid == null) {
            mutableState.value = VideoState(VideoPhase.Error, failure = VideoFailure.InvalidSource)
            return
        }
        mutableState.value = VideoState(VideoPhase.Preparing)
        val native = createEngine()
        nativeEngine = native
        val request = generation
        fun current() = request == generation && nativeEngine === native
        native.listener = object : AndroidVideoEngine.Listener {
            override fun onPrepared() {
                if (!current() || prepared) return
                handler.removeCallbacks(preparationTimeout)
                if (native.durationMs <= 0) { fail(VideoFailure.UnsupportedMedia); return }
                prepared = true
                publish()
            }

            override fun onCompleted() {
                if (!current() || !prepared || pendingSeek != null) return
                playing = false
                atEnd = true
                publish()
            }

            override fun onSeekComplete() {
                if (!current() || !prepared) return
                pendingSeek = null
                publish()
            }

            override fun onError(unsupported: Boolean) {
                if (current()) fail(if (unsupported) VideoFailure.UnsupportedMedia else VideoFailure.Unavailable)
            }

            override fun onFrameRendered() { if (current()) frameState.value = true }
        }
        try {
            native.setSurface(surface)
            handler.postDelayed(preparationTimeout, 20_000)
            native.prepare(valid.url)
        } catch (_: IOException) { fail(VideoFailure.Unavailable) }
        catch (_: IllegalArgumentException) { fail(VideoFailure.UnsupportedMedia) }
    }

    private fun publish() {
        handler.removeCallbacks(progress)
        val native = nativeEngine ?: return
        if (!prepared) return
        val duration = native.durationMs
        val position = (pendingSeek ?: native.positionMs).coerceIn(0, duration)
        val phase = when { atEnd -> VideoPhase.Ended; playing -> VideoPhase.Playing; else -> VideoPhase.Paused }
        mutableState.value = VideoState(phase, if (atEnd) duration else position, duration)
        if (playing) handler.postDelayed(progress, 250)
    }

    override fun play() {
        requireOwner()
        if (state.value.phase !in setOf(VideoPhase.Paused, VideoPhase.Ended)) return
        val native = nativeEngine ?: return
        if (atEnd) {
            atEnd = false
            pendingSeek = 0
            native.seekTo(0)
        }
        playing = true
        native.start()
        publish()
    }

    override fun pause() {
        requireOwner()
        val native = nativeEngine ?: return
        if (prepared && playing) native.pause()
        playing = false
        publish()
    }

    override fun seekTo(positionMs: Long) {
        requireOwner()
        if (state.value.phase !in setOf(VideoPhase.Playing, VideoPhase.Paused, VideoPhase.Ended)) return
        val native = nativeEngine ?: return
        val bounded = positionMs.coerceIn(0, state.value.durationMs)
        if ((bounded == state.value.durationMs || atEnd) && playing) native.pause()
        if (bounded == state.value.durationMs || atEnd) playing = false
        atEnd = bounded == state.value.durationMs
        pendingSeek = bounded
        native.seekTo(bounded)
        publish()
    }

    override fun retry() {
        requireOwner()
        if (state.value.phase == VideoPhase.Error) source?.let { prepare(it.url) }
    }

    /** Ignore an old view's detach after a rotated view has already attached. */
    internal fun attachSurface(owner: Any, value: Surface?) {
        requireOwner()
        if (value == null && surfaceOwner !== owner) return
        if (state.value.phase == VideoPhase.Disposed) return
        surfaceOwner = if (value == null) null else owner
        surface = value
        val native = nativeEngine ?: return
        native.setSurface(value)
        // A retained paused decoder must render its current frame into the new target.
        // Flush its output after rotation without replacing the source or autoplaying.
        if (value != null && prepared) {
            pendingSeek = state.value.positionMs
            native.seekTo(state.value.positionMs)
            publish()
        }
    }

    private fun fail(failure: VideoFailure) {
        generation++
        releaseNative()
        playing = false
        prepared = false
        frameState.value = false
        mutableState.value = VideoState(VideoPhase.Error, failure = failure)
    }

    private fun releaseNative() {
        handler.removeCallbacks(progress)
        handler.removeCallbacks(preparationTimeout)
        val native = nativeEngine
        nativeEngine = null
        if (native != null) {
            native.listener = null
            native.release()
            releaseCount++
        }
    }

    override fun dispose() {
        requireOwner()
        if (state.value.phase == VideoPhase.Disposed) return
        generation++
        releaseNative()
        source = null
        frameState.value = false
        surfaceOwner = null
        surface = null
        mutableState.value = VideoState(VideoPhase.Disposed)
    }
}
