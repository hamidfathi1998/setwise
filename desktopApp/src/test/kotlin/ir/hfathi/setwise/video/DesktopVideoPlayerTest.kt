package ir.hfathi.setwise.video

import java.awt.EventQueue
import java.util.concurrent.atomic.AtomicReference
import javax.swing.JPanel
import org.junit.Assert.*
import org.junit.Test

class DesktopVideoPlayerTest {
    private val synthetic = "https://example.test/video.mp4?signature=synthetic-only"

    private fun <T> ui(action: () -> T): T {
        val result = AtomicReference<T>()
        val failure = AtomicReference<Throwable>()
        EventQueue.invokeAndWait { try { result.set(action()) } catch (error: Throwable) { failure.set(error) } }
        failure.get()?.let { throw it }
        return result.get()
    }

    private class Deadline : PreparationDeadline {
        var action: (() -> Unit)? = null
        override fun start(action: () -> Unit) { this.action = action }
        override fun cancel() { action = null }
    }

    /** Only the native boundary is doubled; expectations use independent state values. */
    private class Native : DesktopVideoEngine {
        override var listener: DesktopVideoEngine.Listener? = null
        override val component = JPanel()
        var opened: String? = null
        var playing = false
        var releaseCalls = 0
        val seeks = mutableListOf<Long>()
        override fun prepare(url: String) { opened = url }
        override fun play() { playing = true }
        override fun pause() { playing = false }
        override fun seekTo(positionMs: Long) { seeks.add(positionMs) }
        override fun release() { releaseCalls++ }
        fun ready(duration: Long = 10_000) = listener!!.onReady(duration)
        fun position(ms: Long) = listener!!.onPosition(ms)
    }

    @Test fun invalidInputNeverCreatesAnEngineOrRetriesThePreviousSource() = ui {
        val created = mutableListOf<Native>()
        val port = DesktopVideoPlayer({ Native().also(created::add) }, Deadline())
        try {
            assertEquals(VideoState(), port.state.value)
            port.play(); port.pause(); port.seekTo(10); port.retry()
            for (url in listOf("", "http://example.test/video", "https://user:secret@example.test/video", "https://example.test/#fragment")) {
                port.prepare(url); port.retry()
                assertEquals(VideoState(VideoPhase.Error, failure = VideoFailure.InvalidSource), port.state.value)
            }
            assertTrue(created.isEmpty())
            port.prepare(synthetic); created.single().ready()
            port.prepare("invalid"); port.retry()
            assertEquals(1, created.size)
            assertEquals(1, created.single().releaseCalls)
            assertNull(port.surface.value)
            assertEquals(VideoFailure.InvalidSource, port.state.value.failure)
        } finally { port.dispose() }
    }

    @Test fun nativeReadinessProgressSeekEndReplayAndBackgroundFollowThePort() = ui {
        val native = Native()
        val port = DesktopVideoPlayer({ native }, Deadline())
        try {
            port.prepare(synthetic)
            assertEquals(synthetic, native.opened)
            assertEquals(VideoState(VideoPhase.Preparing), port.state.value)
            assertSame(native.component, port.surface.value)
            port.play(); port.pause(); port.seekTo(100); port.retry()
            assertFalse(native.playing)
            native.ready(); native.ready(99_999)
            assertEquals(VideoState(VideoPhase.Paused, 0, 10_000), port.state.value)
            port.play(); native.position(2_000)
            assertEquals(VideoState(VideoPhase.Playing, 2_000, 10_000), port.state.value)
            port.onBackground(); port.onBackground()
            assertFalse(native.playing)
            assertEquals(VideoState(VideoPhase.Paused, 2_000, 10_000), port.state.value)
            port.seekTo(Long.MIN_VALUE); native.position(8_000)
            assertEquals(0L, port.state.value.positionMs)
            native.position(0)
            port.play(); port.seekTo(Long.MAX_VALUE)
            assertFalse(native.playing)
            assertEquals(VideoState(VideoPhase.Ended, 10_000, 10_000), port.state.value)
            native.position(10_000); port.play()
            assertEquals(VideoState(VideoPhase.Playing, 0, 10_000), port.state.value)
            native.listener!!.onEnded() // Completion queued before the replay seek is stale.
            assertEquals(VideoPhase.Playing, port.state.value.phase)
            native.position(0); native.position(10_000); native.listener!!.onEnded()
            assertEquals(VideoState(VideoPhase.Ended, 10_000, 10_000), port.state.value)
            port.seekTo(500); native.position(500)
            assertEquals(VideoState(VideoPhase.Paused, 500, 10_000), port.state.value)
            assertEquals(listOf(0L, 10_000L, 0L, 500L), native.seeks)
        } finally { port.dispose() }
        assertEquals(1, native.releaseCalls)
    }

    @Test fun replacementsAndTerminalDisposalRejectEveryOldCallback() = ui {
        val created = mutableListOf<Native>()
        val port = DesktopVideoPlayer({ Native().also(created::add) }, Deadline())
        port.prepare(synthetic)
        val old = created.single().listener!!
        port.prepare("https://another.example.test/video")
        old.onReady(10_000); old.onPosition(9_000); old.onEnded(); old.onFailure(VideoFailure.Unavailable)
        assertEquals(VideoState(VideoPhase.Preparing), port.state.value)
        assertEquals(1, created.first().releaseCalls)
        val recent = created.last().listener!!
        created.last().ready()
        port.onNavigateAway(); port.dispose(); port.onNavigateAway()
        port.prepare(synthetic); port.play(); port.pause(); port.seekTo(10); port.retry()
        recent.onReady(10_000); recent.onPosition(9_000); recent.onEnded(); recent.onFailure(VideoFailure.UnsupportedMedia)
        assertEquals(VideoState(VideoPhase.Disposed), port.state.value)
        assertNull(port.surface.value)
        assertEquals(2, port.releaseCount)
        assertTrue(created.all { it.releaseCalls == 1 })
    }

    @Test fun unavailableAndUnsupportedFailuresReleaseAndRetryWithoutAutoplay() = ui {
        val created = mutableListOf<Native>()
        val port = DesktopVideoPlayer({ Native().also(created::add) }, Deadline())
        try {
            for (failure in listOf(VideoFailure.Unavailable, VideoFailure.UnsupportedMedia)) {
                port.prepare(synthetic); created.last().ready()
                val old = created.last().listener!!
                old.onFailure(failure); old.onFailure(failure)
                assertEquals(VideoState(VideoPhase.Error, failure = failure), port.state.value)
                assertFalse(port.state.value.toString().contains("synthetic-only"))
                assertNull(port.surface.value)
                assertEquals(1, created.last().releaseCalls)
                port.retry()
                assertEquals(VideoPhase.Preparing, port.state.value.phase)
                created.last().ready()
                assertEquals(VideoPhase.Paused, port.state.value.phase)
                assertFalse(created.last().playing)
            }
        } finally { port.dispose() }
        assertTrue(created.all { it.releaseCalls == 1 })
    }

    @Test fun nonpositiveDurationIsRejected() = ui {
        val created = mutableListOf<Native>()
        val port = DesktopVideoPlayer({ Native().also(created::add) }, Deadline())
        try {
            for (duration in listOf(0L, -1L)) {
                port.prepare(synthetic); created.last().ready(duration)
                assertEquals(VideoState(VideoPhase.Error, failure = VideoFailure.UnsupportedMedia), port.state.value)
            }
        } finally { port.dispose() }
        assertTrue(created.all { it.releaseCalls == 1 })
    }

    @Test fun preparationDeadlineReleasesAndAnOldDeadlineCannotKillTheReplacement() = ui {
        val created = mutableListOf<Native>()
        val deadline = Deadline()
        val port = DesktopVideoPlayer({ Native().also(created::add) }, deadline)
        try {
            port.prepare(synthetic)
            val oldDeadline = deadline.action!!
            oldDeadline()
            assertEquals(VideoState(VideoPhase.Error, failure = VideoFailure.Unavailable), port.state.value)
            assertNull(deadline.action)
            assertEquals(1, created.single().releaseCalls)
            port.retry(); oldDeadline()
            assertEquals(VideoPhase.Preparing, port.state.value.phase)
            val replacementDeadline = deadline.action!!
            created.last().ready(); replacementDeadline()
            assertEquals(VideoPhase.Paused, port.state.value.phase)
            assertNull(deadline.action)
        } finally { port.dispose() }
    }

    @Test fun missingNativeRuntimeProducesATypedFailureAndKeepsPrivateDetailsOutOfState() = ui {
        val port = DesktopVideoPlayer({ throw UnsatisfiedLinkError("synthetic private native path") }, Deadline())
        port.prepare(synthetic)
        assertEquals(VideoState(VideoPhase.Error, failure = VideoFailure.Unavailable), port.state.value)
        assertFalse(port.state.value.toString().contains("private"))
        assertEquals(0, port.releaseCount)
        port.dispose()
    }

    @Test fun reopeningOwnsAFreshPlayerAndClosingTheOwnerReleasesItsNativePlayer() = ui {
        val created = mutableListOf<Native>()
        val owner = DesktopVideoPlayerOwner { DesktopVideoPlayer({ Native().also(created::add) }, Deadline()) }
        val first = owner.obtain()
        assertSame(first, owner.obtain())
        first.prepare(synthetic); created.single().ready(); first.dispose()
        val next = owner.obtain()
        assertNotSame(first, next)
        assertEquals(VideoState(), next.state.value)
        next.prepare(synthetic); owner.dispose(); owner.dispose()
        assertEquals(VideoPhase.Disposed, next.state.value.phase)
        assertTrue(created.all { it.releaseCalls == 1 })
    }

    @Test fun constructionOutsideTheOwnerThreadFailsImmediately() {
        assertThrows(IllegalStateException::class.java) { DesktopVideoPlayer({ Native() }, Deadline()) }
    }
}
