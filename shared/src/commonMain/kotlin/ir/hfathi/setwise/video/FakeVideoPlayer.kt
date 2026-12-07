package ir.hfathi.setwise.video

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** A deterministic feasibility fake. It opens no URL, decoder, timer or native library. */
class FakeVideoPlayer : VideoPlayerPort {
    private val mutableState = MutableStateFlow(VideoState())
    override val state = mutableState.asStateFlow()
    private var source: VideoSource? = null
    var preparationId: Long = 0
        private set
    var releaseCount: Int = 0
        private set

    override fun prepare(url: String) {
        if (state.value.phase == VideoPhase.Disposed) return
        preparationId += 1
        source = VideoSource.parse(url)
        mutableState.value = if (source == null) {
            VideoState(VideoPhase.Error, failure = VideoFailure.InvalidSource)
        } else {
            VideoState(VideoPhase.Preparing)
        }
    }

    /** Simulates an adapter callback; a previous preparation cannot revive a player. */
    fun completePreparation(id: Long, durationMs: Long) {
        if (id != preparationId || state.value.phase != VideoPhase.Preparing) return
        mutableState.value = if (durationMs <= 0) {
            VideoState(VideoPhase.Error, failure = VideoFailure.UnsupportedMedia)
        } else {
            VideoState(VideoPhase.Paused, durationMs = durationMs)
        }
    }

    override fun play() {
        val previous = state.value
        mutableState.value = when (previous.phase) {
            VideoPhase.Paused -> previous.copy(phase = VideoPhase.Playing)
            VideoPhase.Ended -> previous.copy(phase = VideoPhase.Playing, positionMs = 0)
            else -> previous
        }
    }

    override fun pause() {
        val previous = state.value
        if (previous.phase == VideoPhase.Playing) {
            mutableState.value = previous.copy(phase = VideoPhase.Paused)
        }
    }

    override fun seekTo(positionMs: Long) {
        val previous = state.value
        if (previous.phase !in setOf(VideoPhase.Playing, VideoPhase.Paused, VideoPhase.Ended)) return
        val bounded = positionMs.coerceIn(0, previous.durationMs)
        val phase = when {
            bounded == previous.durationMs -> VideoPhase.Ended
            previous.phase == VideoPhase.Ended -> VideoPhase.Paused
            else -> previous.phase
        }
        mutableState.value = previous.copy(phase = phase, positionMs = bounded)
    }

    /** Manual clock, with saturation so even Long.MAX_VALUE cannot overflow the end. */
    fun advanceBy(elapsedMs: Long) {
        val previous = state.value
        if (previous.phase != VideoPhase.Playing || elapsedMs <= 0) return
        val remaining = previous.durationMs - previous.positionMs
        seekTo(previous.positionMs + elapsedMs.coerceAtMost(remaining))
    }

    fun fail(id: Long, failure: VideoFailure = VideoFailure.Unavailable) {
        if (id != preparationId || source == null || state.value.phase == VideoPhase.Disposed) return
        mutableState.value = VideoState(VideoPhase.Error, failure = failure)
    }

    override fun retry() {
        if (state.value.phase != VideoPhase.Error) return
        val previousSource = source ?: return
        prepare(previousSource.url)
    }

    override fun dispose() {
        if (state.value.phase == VideoPhase.Disposed) return
        preparationId += 1
        source = null
        releaseCount += 1
        mutableState.value = VideoState(VideoPhase.Disposed)
    }
}
