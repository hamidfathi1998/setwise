package ir.hfathi.setwise.video

import android.graphics.SurfaceTexture
import android.os.SystemClock
import android.view.Surface
import androidx.test.platform.app.InstrumentationRegistry
import java.io.IOException
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.*
import org.junit.Test

class AndroidVideoPlayerTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val synthetic = "https://example.test/sample.mp4?signature=synthetic-only"

    private fun <T> main(action: () -> T): T {
        val value = AtomicReference<T>()
        val failure = AtomicReference<Throwable>()
        instrumentation.runOnMainSync {
            try { value.set(action()) } catch (error: Throwable) { failure.set(error) }
        }
        failure.get()?.let { throw it }
        return value.get()
    }

    /** Only the native boundary is doubled; expected states are independent values. */
    private class Native : AndroidVideoEngine {
        override var listener: AndroidVideoEngine.Listener? = null
        override var positionMs = 0L
        override var durationMs = 10_000L
        override var isPlaying = false
        var releaseCalls = 0
        var source: String? = null
        var attachedSurface: Surface? = null
        var seekCalls = 0
        var failOpen = false
        override fun prepare(url: String) { source = url; if (failOpen) throw IOException("synthetic private detail") }
        override fun start() { isPlaying = true }
        override fun pause() { isPlaying = false }
        override fun seekTo(positionMs: Long) { this.positionMs = positionMs; seekCalls++ }
        override fun setSurface(surface: Surface?) { attachedSurface = surface }
        override fun release() { releaseCalls++ }
        fun ready() = listener!!.onPrepared()
        fun seekComplete() = listener!!.onSeekComplete()
    }

    @Test fun invalidSourcesNeverCreateANativePlayerOrRetryTheOldSource() = main {
        val created = mutableListOf<Native>()
        val port = AndroidVideoPlayer { Native().also(created::add) }
        try {
            assertEquals(VideoState(), port.state.value)
            port.play(); port.pause(); port.seekTo(1); port.retry()
            for (url in listOf("", "http://example.test/video", "https://user:secret@example.test/video", "https://example.test/#fragment")) {
                port.prepare(url); port.retry()
                assertEquals(VideoState(VideoPhase.Error, failure = VideoFailure.InvalidSource), port.state.value)
            }
            assertTrue(created.isEmpty())
            port.prepare(synthetic); val first = created.single(); val old = first.listener!!; first.ready()
            port.prepare("invalid"); port.retry(); old.onPrepared(); old.onError(false)
            assertEquals(1, created.size)
            assertEquals(1, first.releaseCalls)
            assertEquals(VideoFailure.InvalidSource, port.state.value.failure)
        } finally { port.dispose() }
    }

    @Test fun preparationCommandsSeekReplayAndBackgroundFollowThePort() = main {
        val native = Native()
        val port = AndroidVideoPlayer { native }
        try {
            port.prepare(synthetic)
            assertEquals(synthetic, native.source)
            assertEquals(VideoState(VideoPhase.Preparing), port.state.value)
            port.play(); port.seekTo(100); port.retry(); port.onBackground()
            assertFalse(native.isPlaying)
            native.ready(); native.ready()
            assertEquals(VideoState(VideoPhase.Paused, 0, 10_000), port.state.value)
            port.play(); native.positionMs = 2_000; port.pause()
            assertEquals(VideoState(VideoPhase.Paused, 2_000, 10_000), port.state.value)
            port.play(); port.onBackground(); port.onBackground()
            assertFalse(native.isPlaying)
            assertEquals(VideoState(VideoPhase.Paused, 2_000, 10_000), port.state.value)
            port.seekTo(Long.MIN_VALUE); native.seekComplete()
            assertEquals(0L, port.state.value.positionMs)
            port.seekTo(Long.MAX_VALUE); native.seekComplete()
            assertEquals(VideoState(VideoPhase.Ended, 10_000, 10_000), port.state.value)
            port.seekTo(500); native.seekComplete()
            assertEquals(VideoState(VideoPhase.Paused, 500, 10_000), port.state.value)
            port.seekTo(10_000); native.seekComplete(); port.play()
            assertEquals(VideoState(VideoPhase.Playing, 0, 10_000), port.state.value)
            native.listener!!.onCompleted() // Old completion while rewind is pending is ignored.
            assertEquals(VideoPhase.Playing, port.state.value.phase)
            native.seekComplete(); native.listener!!.onCompleted()
            assertEquals(VideoState(VideoPhase.Ended, 10_000, 10_000), port.state.value)
        } finally { port.dispose() }
        assertEquals(1, native.releaseCalls)
    }

    @Test fun replacementsAndDisposedPlayersIgnoreEveryLateCallback() = main {
        val created = mutableListOf<Native>()
        val port = AndroidVideoPlayer { Native().also(created::add) }
        port.prepare(synthetic)
        val first = created.single(); val old = first.listener!!
        port.prepare("https://another.example.test/video")
        val second = created.last(); val recent = second.listener!!
        assertEquals(1, first.releaseCalls)
        old.onPrepared(); old.onCompleted(); old.onError(false); old.onSeekComplete(); old.onFrameRendered()
        assertEquals(VideoPhase.Preparing, port.state.value.phase)
        assertFalse(port.frameRendered.value)
        second.ready(); recent.onFrameRendered(); assertTrue(port.frameRendered.value)
        port.onNavigateAway(); port.dispose(); port.onNavigateAway()
        port.prepare(synthetic); port.play(); port.pause(); port.seekTo(50); port.retry()
        recent.onPrepared(); recent.onCompleted(); recent.onError(true); recent.onSeekComplete(); recent.onFrameRendered()
        assertEquals(VideoState(VideoPhase.Disposed), port.state.value)
        assertNull(port.nativeEngine)
        assertEquals(2, port.releaseCount)
        assertEquals(1, second.releaseCalls)
        assertEquals(2, created.size)
    }

    @Test fun errorsReleaseResourcesRetryWithoutAutoplayAndHideNativeDetails() = main {
        val created = mutableListOf<Native>()
        val port = AndroidVideoPlayer { Native().also(created::add) }
        try {
            for ((unsupported, expected) in listOf(false to VideoFailure.Unavailable, true to VideoFailure.UnsupportedMedia)) {
                port.prepare(synthetic); val native = created.last(); native.ready(); native.listener!!.onError(unsupported)
                assertEquals(VideoState(VideoPhase.Error, failure = expected), port.state.value)
                assertFalse(port.state.value.toString().contains("synthetic-only"))
                assertEquals(1, native.releaseCalls)
                assertNull(port.nativeEngine)
                port.play(); port.pause(); port.seekTo(1)
                assertEquals(VideoPhase.Error, port.state.value.phase)
                port.retry(); assertEquals(VideoPhase.Preparing, port.state.value.phase)
                created.last().ready(); assertEquals(VideoPhase.Paused, port.state.value.phase)
                assertFalse(created.last().isPlaying)
            }
            for (duration in listOf(0L, -1L)) {
                port.prepare(synthetic); created.last().durationMs = duration; created.last().ready()
                assertEquals(VideoFailure.UnsupportedMedia, port.state.value.failure)
            }
        } finally { port.dispose() }
        assertTrue(created.all { it.releaseCalls == 1 })
    }

    @Test fun synchronousSourceFailureBecomesAStableError() = main {
        val native = Native().apply { failOpen = true }
        val port = AndroidVideoPlayer { native }
        port.prepare(synthetic)
        assertEquals(VideoState(VideoPhase.Error, failure = VideoFailure.Unavailable), port.state.value)
        assertEquals(1, native.releaseCalls)
        port.dispose()
    }

    @Test fun oldSurfaceDetachmentCannotClearTheRecreatedViewsSurface() = main {
        val native = Native()
        val port = AndroidVideoPlayer { native }
        val oldOwner = Any()
        val newOwner = Any()
        val oldTexture = SurfaceTexture(0)
        val newTexture = SurfaceTexture(0)
        val oldSurface = Surface(oldTexture)
        val newSurface = Surface(newTexture)
        try {
            port.attachSurface(oldOwner, oldSurface)
            port.prepare(synthetic)
            assertSame(oldSurface, native.attachedSurface)
            native.ready()
            port.seekTo(2_000); native.seekComplete()
            val seeksBeforeRotation = native.seekCalls
            port.attachSurface(newOwner, newSurface)
            assertEquals(seeksBeforeRotation + 1, native.seekCalls)
            assertEquals(VideoState(VideoPhase.Paused, 2_000, 10_000), port.state.value)
            assertFalse(native.isPlaying)
            native.seekComplete()
            port.attachSurface(oldOwner, null)
            assertSame(newSurface, native.attachedSurface)
            assertEquals(seeksBeforeRotation + 1, native.seekCalls)
            port.attachSurface(newOwner, null)
            assertNull(native.attachedSurface)
            port.dispose()
            port.attachSurface(oldOwner, oldSurface)
            assertNull(native.attachedSurface)
        } finally {
            port.dispose()
            oldSurface.release()
            newSurface.release()
            oldTexture.release()
            newTexture.release()
        }
    }

    private fun awaitState(port: AndroidVideoPlayer, expected: String, condition: (VideoState) -> Boolean) {
        val deadline = SystemClock.elapsedRealtime() + 45_000
        while (true) {
            val current = main { port.state.value }
            if (condition(current)) return
            if (current.phase == VideoPhase.Error) fail("Unexpected error waiting for $expected; state=$current")
            if (SystemClock.elapsedRealtime() >= deadline) fail("Timed out waiting for $expected; state=$current")
            SystemClock.sleep(25)
        }
    }

    @Test fun realHttpsPlaybackSeeksEndsReplaysAndReleases() {
        val port = main { AndroidVideoPlayer() }
        try {
            main { port.prepare(AndroidVideoSample.URL) }
            awaitState(port, "HTTPS sample ready") { it.phase == VideoPhase.Paused && it.durationMs > 0 }
            main { assertFalse(port.nativeEngine!!.isPlaying); port.play() }
            awaitState(port, "real playback progress") { it.phase == VideoPhase.Playing && it.positionMs >= 500 }
            main {
                port.onBackground(); assertEquals(VideoPhase.Paused, port.state.value.phase)
                assertFalse(port.nativeEngine!!.isPlaying); port.seekTo(port.state.value.durationMs / 2)
            }
            awaitState(port, "seek midpoint") { it.phase == VideoPhase.Paused && it.positionMs >= it.durationMs / 2 - 100 }
            main { port.seekTo(port.state.value.durationMs - 500); port.play() }
            awaitState(port, "natural end") { it.phase == VideoPhase.Ended }
            main { port.play() }
            awaitState(port, "replay") { it.phase == VideoPhase.Playing && it.positionMs < 5_000 }
        } finally { main { port.dispose(); port.dispose() } }
        main { assertEquals(VideoPhase.Disposed, port.state.value.phase); assertNull(port.nativeEngine); assertEquals(1, port.releaseCount) }
    }

    @Test fun realHttpsFailureIsReportedAndReleasesResources() {
        val port = main { AndroidVideoPlayer() }
        try {
            main { port.prepare(AndroidVideoSample.MISSING_URL) }
            awaitState(port, "real HTTPS failure") { it.phase == VideoPhase.Error }
            main {
                assertEquals(VideoFailure.Unavailable, port.state.value.failure)
                assertNull(port.nativeEngine)
                assertEquals(1, port.releaseCount)
            }
        } finally { main { port.dispose() } }
        main {
            assertEquals(VideoPhase.Disposed, port.state.value.phase)
            assertNull(port.nativeEngine)
            assertEquals(1, port.releaseCount)
        }
    }

    @Test fun realHttpsFailureCanRetryAndRecoverWithAReplacementSource() {
        val port = main { AndroidVideoPlayer() }
        try {
            main { port.prepare(AndroidVideoSample.MISSING_URL) }
            awaitState(port, "initial HTTPS failure") { it.phase == VideoPhase.Error }
            main {
                assertEquals(VideoFailure.Unavailable, port.state.value.failure)
                assertEquals(1, port.releaseCount)
                port.retry()
                assertEquals(VideoState(VideoPhase.Preparing), port.state.value)
            }
            awaitState(port, "retried HTTPS failure") { it.phase == VideoPhase.Error }
            main {
                assertEquals(VideoFailure.Unavailable, port.state.value.failure)
                assertEquals(2, port.releaseCount)
                assertNull(port.nativeEngine)
                port.prepare(AndroidVideoSample.URL)
                assertEquals(VideoState(VideoPhase.Preparing), port.state.value)
            }
            awaitState(port, "replacement ready without autoplay") {
                it.phase == VideoPhase.Paused && it.durationMs > 0
            }
            main { assertFalse(port.nativeEngine!!.isPlaying); port.play() }
            awaitState(port, "replacement playback") {
                it.phase == VideoPhase.Playing && it.positionMs >= 500
            }
        } finally { main { port.dispose() } }
        main { assertNull(port.nativeEngine); assertEquals(3, port.releaseCount) }
    }
}
