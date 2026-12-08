@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package ir.hfathi.setwise.video

import kotlinx.browser.window
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.w3c.dom.HTMLVideoElement

/** Browser commands and DOM callbacks run on the browser event loop. No autoplay or URL refresh. */
class WebVideoPlayer internal constructor(
    private val createEngine: () -> WebVideoEngine,
    private val deadline: WebPreparationDeadline,
) : VideoPlayerPort {
    constructor() : this({ HtmlVideoEngine() }, BrowserPreparationDeadline())

    private val mutableState = MutableStateFlow(VideoState())
    override val state = mutableState.asStateFlow()
    private val mutableSurface = MutableStateFlow<HTMLVideoElement?>(null)
    internal val surface = mutableSurface.asStateFlow()
    private var engine: WebVideoEngine? = null
    private var source: VideoSource? = null
    private var generation = 0L
    private var playAttempt = 0L
    private var wantsPlayback = false
    private var pendingSeek: Long? = null

    override fun prepare(url: String) {
        if (state.value.phase == VideoPhase.Disposed) return
        generation++
        releaseMedia()
        source = VideoSource.parse(url)
        val valid = source
        if (valid == null) {
            mutableState.value = VideoState(VideoPhase.Error, failure = VideoFailure.InvalidSource)
            return
        }
        mutableState.value = VideoState(VideoPhase.Preparing)
        val request = generation
        val native = createEngine()
        engine = native
        mutableSurface.value = native.element
        fun current() = generation == request && engine === native
        native.listener = object : WebVideoEngine.Listener {
            override fun onReady(durationMs: Long) {
                if (!current() || state.value.phase != VideoPhase.Preparing) return
                deadline.cancel()
                if (durationMs <= 0) { fail(VideoFailure.UnsupportedMedia); return }
                mutableState.value = VideoState(VideoPhase.Paused, 0, durationMs)
            }

            override fun onPosition(positionMs: Long, seeking: Boolean) {
                if (!current() || state.value.phase !in readyPhases || seeking) return
                val position = positionMs.coerceIn(0, state.value.durationMs)
                val pending = pendingSeek
                if (pending != null && kotlin.math.abs(position - pending) > 500) return
                pendingSeek = null
                if (state.value.phase != VideoPhase.Ended) mutableState.value = state.value.copy(positionMs = position)
            }

            override fun onPlaying() {
                if (!current()) return
                if (!wantsPlayback) { native.pause(); return }
                if (state.value.phase in readyPhases) mutableState.value = state.value.copy(phase = VideoPhase.Playing)
            }

            override fun onPaused() {
                if (current() && state.value.phase == VideoPhase.Playing) {
                    wantsPlayback = false
                    mutableState.value = state.value.copy(phase = VideoPhase.Paused)
                }
            }

            override fun onEnded() {
                if (!current() || pendingSeek != null || !wantsPlayback || state.value.phase != VideoPhase.Playing) return
                wantsPlayback = false
                mutableState.value = state.value.copy(phase = VideoPhase.Ended, positionMs = state.value.durationMs)
            }

            override fun onFailure(failure: VideoFailure) { if (current()) fail(failure) }
        }
        deadline.start { if (current() && state.value.phase == VideoPhase.Preparing) fail(VideoFailure.Unavailable) }
        native.prepare(valid.url)
    }

    override fun play() {
        if (state.value.phase !in setOf(VideoPhase.Paused, VideoPhase.Ended) || wantsPlayback) return
        val native = engine ?: return
        if (state.value.phase == VideoPhase.Ended) {
            pendingSeek = 0
            native.seekTo(0)
            mutableState.value = state.value.copy(positionMs = 0)
        }
        wantsPlayback = true
        val attempt = ++playAttempt
        val request = generation
        // Call synchronously from the pointer/keyboard handler, before any coroutine/await.
        native.play { failure ->
            if (generation == request && engine === native && playAttempt == attempt && wantsPlayback) fail(failure)
        }
        // Playing is published by the real 'playing' event, never by the command alone.
    }

    override fun pause() {
        if (state.value.phase !in readyPhases) return
        playAttempt++
        wantsPlayback = false
        engine?.pause()
        if (state.value.phase == VideoPhase.Playing) mutableState.value = state.value.copy(phase = VideoPhase.Paused)
    }

    override fun seekTo(positionMs: Long) {
        if (state.value.phase !in readyPhases) return
        val native = engine ?: return
        val bounded = positionMs.coerceIn(0, state.value.durationMs)
        val wasEnded = state.value.phase == VideoPhase.Ended
        val atEnd = bounded == state.value.durationMs
        if (atEnd) pause()
        pendingSeek = bounded
        native.seekTo(bounded)
        mutableState.value = state.value.copy(positionMs = bounded, phase = when {
            atEnd -> VideoPhase.Ended
            wasEnded -> VideoPhase.Paused
            else -> state.value.phase
        })
    }

    override fun retry() {
        if (state.value.phase == VideoPhase.Error) source?.let { prepare(it.url) }
    }

    private fun fail(failure: VideoFailure) {
        generation++
        releaseMedia()
        mutableState.value = VideoState(VideoPhase.Error, failure = failure)
    }

    private fun releaseMedia() {
        deadline.cancel()
        playAttempt++
        wantsPlayback = false
        pendingSeek = null
        val native = engine
        engine = null
        mutableSurface.value = null
        native?.let { it.listener = null; it.release() }
    }

    override fun dispose() {
        if (state.value.phase == VideoPhase.Disposed) return
        generation++
        releaseMedia()
        source = null
        mutableState.value = VideoState(VideoPhase.Disposed)
    }

    private companion object {
        val readyPhases = setOf(VideoPhase.Paused, VideoPhase.Playing, VideoPhase.Ended)
    }
}

internal interface WebVideoEngine {
    val element: HTMLVideoElement?
    var listener: Listener?
    fun prepare(url: String)
    fun play(onRejected: (VideoFailure) -> Unit)
    fun pause()
    fun seekTo(positionMs: Long)
    fun release()

    interface Listener {
        fun onReady(durationMs: Long)
        fun onPosition(positionMs: Long, seeking: Boolean)
        fun onPlaying()
        fun onPaused()
        fun onEnded()
        fun onFailure(failure: VideoFailure)
    }
}

internal interface WebPreparationDeadline {
    fun start(action: () -> Unit)
    fun cancel()
}

private class BrowserPreparationDeadline : WebPreparationDeadline {
    private var timer: Int? = null
    override fun start(action: () -> Unit) { cancel(); timer = window.setTimeout({ action(); null }, 20_000) }
    override fun cancel() { timer?.let(window::clearTimeout); timer = null }
}
