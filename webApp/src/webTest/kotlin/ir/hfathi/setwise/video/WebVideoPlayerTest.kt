package ir.hfathi.setwise.video

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.w3c.dom.HTMLVideoElement
import org.w3c.dom.events.Event

class WebVideoPlayerTest {
    private class Engine : WebVideoEngine {
        override val element: HTMLVideoElement? = null
        override var listener: WebVideoEngine.Listener? = null
        var address: String? = null
        var plays = 0
        var pauses = 0
        var releases = 0
        val seeks = mutableListOf<Long>()
        var rejected: ((VideoFailure) -> Unit)? = null
        override fun prepare(url: String) { address = url }
        override fun play(onRejected: (VideoFailure) -> Unit) { plays++; rejected = onRejected }
        override fun pause() { pauses++ }
        override fun seekTo(positionMs: Long) { seeks.add(positionMs) }
        override fun release() { releases++ }
    }

    private class Deadline : WebPreparationDeadline {
        var action: (() -> Unit)? = null
        override fun start(action: () -> Unit) { this.action = action }
        override fun cancel() { action = null }
    }

    private class Fixture {
        val engines = mutableListOf<Engine>()
        val deadline = Deadline()
        val player = WebVideoPlayer({ Engine().also { engines.add(it) } }, deadline)
        val native get() = engines.last()
        fun ready() {
            player.prepare("https://media.example.test/video.mp4?signature=fixture%2Bvalue")
            native.listener!!.onReady(10_000)
        }
    }

    @Test fun prepareDoesNotPlayAndOnlyCurrentMetadataCompletes() {
        val f = Fixture()
        f.player.play(); f.player.seekTo(500); f.player.retry(); f.player.pause()
        assertEquals(VideoState(), f.player.state.value)
        f.player.prepare("https://media.example.test/one.mp4")
        val first = f.native
        val stale = first.listener!!
        val timeout = f.deadline.action!!
        f.player.prepare("https://media.example.test/two.mp4")
        assertEquals(1, first.releases)
        assertNull(first.listener)
        stale.onReady(8_000); stale.onPlaying(); stale.onPaused(); stale.onEnded()
        stale.onPosition(7_000, false); stale.onFailure(VideoFailure.Unavailable); timeout()
        assertEquals(VideoState(VideoPhase.Preparing), f.player.state.value)
        f.native.listener!!.onReady(10_000)
        f.native.listener!!.onReady(20_000)
        assertEquals(VideoState(VideoPhase.Paused, 0, 10_000), f.player.state.value)
        assertEquals(0, f.native.plays)
        assertNull(f.deadline.action)
        f.player.dispose()
    }

    @Test fun playingRequiresNativeEventAndPauseCancelsPendingPromise() {
        val f = Fixture(); f.ready()
        f.player.play(); f.player.play()
        assertEquals(1, f.native.plays)
        assertEquals(VideoPhase.Paused, f.player.state.value.phase)
        val rejection = f.native.rejected!!
        f.player.pause()
        rejection(VideoFailure.PlaybackDenied)
        f.native.listener!!.onPlaying()
        assertEquals(VideoPhase.Paused, f.player.state.value.phase)
        f.player.play(); f.native.listener!!.onPlaying()
        f.native.listener!!.onPosition(2_500, false)
        assertEquals(VideoState(VideoPhase.Playing, 2_500, 10_000), f.player.state.value)
        f.native.listener!!.onPaused()
        assertEquals(VideoState(VideoPhase.Paused, 2_500, 10_000), f.player.state.value)
        f.player.dispose()
    }

    @Test fun seekClampsAndDiscardsOldPositionsUntilNativeSeekCompletes() {
        val f = Fixture(); f.ready()
        f.player.seekTo(-100)
        assertEquals(0, f.native.seeks.last())
        f.player.play(); f.native.listener!!.onPlaying()
        f.player.seekTo(5_000)
        f.native.listener!!.onPosition(500, false)
        f.native.listener!!.onPosition(5_000, true)
        f.native.listener!!.onEnded()
        assertEquals(VideoState(VideoPhase.Playing, 5_000, 10_000), f.player.state.value)
        f.native.listener!!.onPosition(5_000, false)
        f.native.listener!!.onPosition(5_800, false)
        assertEquals(5_800, f.player.state.value.positionMs)
        f.player.seekTo(Long.MAX_VALUE)
        assertEquals(10_000, f.native.seeks.last())
        assertEquals(VideoState(VideoPhase.Ended, 10_000, 10_000), f.player.state.value)
        f.player.seekTo(4_000)
        assertEquals(VideoState(VideoPhase.Paused, 4_000, 10_000), f.player.state.value)
        f.player.dispose()
    }

    @Test fun naturalEndAndReplayRetainDurationAndNeverAutoplayOnRetry() {
        val f = Fixture(); f.ready()
        f.native.listener!!.onEnded()
        assertEquals(VideoPhase.Paused, f.player.state.value.phase)
        f.player.play(); f.native.listener!!.onPlaying(); f.native.listener!!.onEnded()
        assertEquals(VideoState(VideoPhase.Ended, 10_000, 10_000), f.player.state.value)
        f.player.play()
        assertEquals(0, f.native.seeks.last())
        f.native.listener!!.onPlaying(); f.native.listener!!.onPosition(0, false)
        assertEquals(VideoState(VideoPhase.Playing, 0, 10_000), f.player.state.value)
        val old = f.native
        old.rejected!!(VideoFailure.PlaybackDenied)
        assertEquals(VideoState(VideoPhase.Error, failure = VideoFailure.PlaybackDenied), f.player.state.value)
        assertEquals(1, old.releases)
        f.player.retry()
        assertEquals(old.address, f.native.address)
        f.native.listener!!.onReady(10_000)
        assertEquals(0, f.native.plays)
        assertEquals(VideoPhase.Paused, f.player.state.value.phase)
        old.rejected!!(VideoFailure.Unavailable)
        assertEquals(VideoPhase.Paused, f.player.state.value.phase)
        f.player.dispose()
    }

    @Test fun failuresAndTimeoutReleaseMediaAndInvalidInputCannotRetryAnOldSource() {
        val f = Fixture(); f.ready()
        f.native.listener!!.onFailure(VideoFailure.Unavailable)
        assertEquals(VideoFailure.Unavailable, f.player.state.value.failure)
        f.player.retry()
        val native = f.native
        val callback = native.listener!!
        f.deadline.action!!()
        callback.onReady(10_000)
        assertEquals(VideoState(VideoPhase.Error, failure = VideoFailure.Unavailable), f.player.state.value)
        assertEquals(1, native.releases)
        f.player.prepare("http://media.example.test/private.mp4")
        val count = f.engines.size
        f.player.retry()
        assertEquals(count, f.engines.size)
        assertEquals(VideoState(VideoPhase.Error, failure = VideoFailure.InvalidSource), f.player.state.value)
        f.player.dispose()
    }

    @Test fun invalidDurationAndUnsupportedMediaAreTypedAndRedacted() {
        for (duration in listOf(0L, -1L)) {
            val f = Fixture()
            f.player.prepare("https://media.example.test/private.mp4?signature=never-log-me")
            f.native.listener!!.onReady(duration)
            assertEquals(VideoState(VideoPhase.Error, failure = VideoFailure.UnsupportedMedia), f.player.state.value)
            assertFalse(f.player.state.value.toString().contains("signature"))
            assertEquals(1, f.native.releases)
            f.player.dispose()
        }
        val f = Fixture(); f.ready()
        f.native.listener!!.onFailure(VideoFailure.UnsupportedMedia)
        assertEquals(VideoFailure.UnsupportedMedia, f.player.state.value.failure)
        f.player.dispose()
    }

    @Test fun backgroundPausesAndDisposeIsTerminalAndIdempotent() {
        val f = Fixture(); f.ready(); f.player.play(); f.native.listener!!.onPlaying()
        f.player.onBackground()
        assertEquals(VideoPhase.Paused, f.player.state.value.phase)
        val native = f.native
        val callback = native.listener!!
        f.player.onNavigateAway(); f.player.dispose()
        f.player.prepare("https://media.example.test/new.mp4"); f.player.play(); f.player.pause()
        f.player.seekTo(1_000); f.player.retry()
        callback.onReady(1_000); callback.onPosition(1_000, false); callback.onPlaying()
        callback.onPaused(); callback.onEnded(); callback.onFailure(VideoFailure.Unavailable)
        assertEquals(VideoState(VideoPhase.Disposed), f.player.state.value)
        assertEquals(1, native.releases)
        assertNull(native.listener)
        assertNull(f.deadline.action)
        assertEquals(1, f.engines.size)
    }

    @Test fun htmlElementHasNoAutoplayOrCookiesAndReleaseAbortsItsSource() {
        val engine = HtmlVideoEngine()
        val video = engine.element
        assertFalse(video.autoplay)
        assertFalse(video.controls)
        assertFalse(video.loop)
        assertEquals("anonymous", video.crossOrigin)
        assertEquals("metadata", video.preload)
        assertEquals("no-referrer", video.getAttribute("referrerpolicy"))
        assertEquals("ltr", video.getAttribute("dir"))
        assertEquals("none", video.style.getPropertyValue("transform"))
        var ended = 0
        engine.listener = object : WebVideoEngine.Listener {
            override fun onReady(durationMs: Long) {}
            override fun onPosition(positionMs: Long, seeking: Boolean) {}
            override fun onPlaying() {}
            override fun onPaused() {}
            override fun onEnded() { ended++ }
            override fun onFailure(failure: VideoFailure) {}
        }
        video.dispatchEvent(Event("ended"))
        assertEquals(1, ended)
        engine.release(); engine.release()
        video.dispatchEvent(Event("ended"))
        assertEquals(1, ended)
        assertNull(video.getAttribute("src"))
        assertTrue(video.paused)
        assertNull(engine.listener)
    }
}
