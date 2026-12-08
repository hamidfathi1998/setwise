package ir.hfathi.setwise.video

import java.awt.EventQueue
import javax.swing.JComponent
import javax.swing.Timer
import kotlin.math.abs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Commands, callbacks, deadline and observable state belong to the Swing event thread. */
class DesktopVideoPlayer internal constructor(
    private val createEngine: () -> DesktopVideoEngine,
    private val deadline: PreparationDeadline,
) : VideoPlayerPort {
    constructor() : this({ JavaFxVideoEngine() }, SwingPreparationDeadline())

    private val mutableState = MutableStateFlow(VideoState())
    override val state = mutableState.asStateFlow()
    private val mutableSurface = MutableStateFlow<JComponent?>(null)
    internal val surface = mutableSurface.asStateFlow()
    private var engine: DesktopVideoEngine? = null
    private var source: VideoSource? = null
    private var generation = 0L
    private var pendingSeek: Long? = null
    internal var releaseCount = 0
        private set

    init { requireOwner() }

    private fun requireOwner() = check(EventQueue.isDispatchThread())

    override fun prepare(url: String) {
        requireOwner()
        if (state.value.phase == VideoPhase.Disposed) return
        generation++
        releaseNative()
        pendingSeek = null
        source = VideoSource.parse(url)
        val valid = source
        if (valid == null) {
            mutableState.value = VideoState(VideoPhase.Error, failure = VideoFailure.InvalidSource)
            return
        }
        mutableState.value = VideoState(VideoPhase.Preparing)
        val request = generation
        try {
            val native = createEngine()
            engine = native
            mutableSurface.value = native.component
            fun current() = request == generation && engine === native
            native.listener = object : DesktopVideoEngine.Listener {
                override fun onReady(durationMs: Long) {
                    requireOwner()
                    if (!current() || state.value.phase != VideoPhase.Preparing) return
                    deadline.cancel()
                    if (durationMs <= 0) { fail(VideoFailure.UnsupportedMedia); return }
                    mutableState.value = VideoState(VideoPhase.Paused, 0, durationMs)
                }

                override fun onPosition(positionMs: Long) {
                    requireOwner()
                    if (!current() || state.value.phase !in readyPhases) return
                    val position = positionMs.coerceIn(0, state.value.durationMs)
                    val pending = pendingSeek
                    if (pending != null) {
                        if (abs(position - pending) > 1_000) return
                        pendingSeek = null
                    }
                    if (state.value.phase != VideoPhase.Ended) {
                        mutableState.value = state.value.copy(positionMs = position)
                    }
                }

                override fun onEnded() {
                    requireOwner()
                    if (!current() || pendingSeek != null || state.value.phase != VideoPhase.Playing) return
                    mutableState.value = state.value.copy(phase = VideoPhase.Ended, positionMs = state.value.durationMs)
                }

                override fun onFailure(failure: VideoFailure) {
                    requireOwner()
                    if (current()) fail(failure)
                }
            }
            deadline.start {
                if (current() && state.value.phase == VideoPhase.Preparing) fail(VideoFailure.Unavailable)
            }
            native.prepare(valid.url)
        } catch (_: LinkageError) { fail(VideoFailure.Unavailable) }
        catch (_: UnsupportedOperationException) { fail(VideoFailure.Unavailable) }
        catch (_: IllegalArgumentException) { fail(VideoFailure.UnsupportedMedia) }
    }

    override fun play() {
        requireOwner()
        if (state.value.phase !in setOf(VideoPhase.Paused, VideoPhase.Ended)) return
        val native = engine ?: return
        if (state.value.phase == VideoPhase.Ended) {
            pendingSeek = 0
            native.seekTo(0)
            mutableState.value = state.value.copy(positionMs = 0)
        }
        native.play()
        mutableState.value = state.value.copy(phase = VideoPhase.Playing)
    }

    override fun pause() {
        requireOwner()
        if (state.value.phase != VideoPhase.Playing) return
        engine?.pause()
        mutableState.value = state.value.copy(phase = VideoPhase.Paused)
    }

    override fun seekTo(positionMs: Long) {
        requireOwner()
        if (state.value.phase !in readyPhases) return
        val native = engine ?: return
        val bounded = positionMs.coerceIn(0, state.value.durationMs)
        val wasEnded = state.value.phase == VideoPhase.Ended
        val end = bounded == state.value.durationMs
        if (end && state.value.phase == VideoPhase.Playing) native.pause()
        pendingSeek = bounded
        native.seekTo(bounded)
        mutableState.value = state.value.copy(positionMs = bounded, phase = when {
            end -> VideoPhase.Ended
            wasEnded -> VideoPhase.Paused
            else -> state.value.phase
        })
    }

    override fun retry() {
        requireOwner()
        if (state.value.phase == VideoPhase.Error) source?.let { prepare(it.url) }
    }

    private fun fail(failure: VideoFailure) {
        generation++
        releaseNative()
        pendingSeek = null
        mutableState.value = VideoState(VideoPhase.Error, failure = failure)
    }

    private fun releaseNative() {
        deadline.cancel()
        val native = engine
        engine = null
        mutableSurface.value = null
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
        pendingSeek = null
        mutableState.value = VideoState(VideoPhase.Disposed)
    }

    private companion object {
        val readyPhases = setOf(VideoPhase.Paused, VideoPhase.Playing, VideoPhase.Ended)
    }
}

internal interface PreparationDeadline {
    fun start(action: () -> Unit)
    fun cancel()
}

private class SwingPreparationDeadline : PreparationDeadline {
    private var action: (() -> Unit)? = null
    private val timer = Timer(20_000) { action?.invoke() }.apply { isRepeats = false }
    override fun start(action: () -> Unit) { this.action = action; timer.restart() }
    override fun cancel() { timer.stop(); action = null }
}

class DesktopVideoPlayerOwner internal constructor(private val createPlayer: () -> DesktopVideoPlayer) {
    constructor() : this({ DesktopVideoPlayer() })
    private var active: DesktopVideoPlayer? = null
    fun obtain(): DesktopVideoPlayer {
        val existing = active
        if (existing != null && existing.state.value.phase != VideoPhase.Disposed) return existing
        return createPlayer().also { active = it }
    }
    fun dispose() { active?.dispose(); active = null }
}
