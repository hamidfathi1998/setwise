package ir.hfathi.setwise.video

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VideoPlayerContractTest {
    private val url = "https://media.example.test/workout.mp4?signature=synthetic-secret"

    private fun prepared(): FakeVideoPlayer = FakeVideoPlayer().also {
        it.prepare(url)
        it.completePreparation(it.preparationId, 10_000)
    }

    @Test
    fun validSourcesPreserveOpaqueSignedBytesAndRedactDiagnostics() {
        for (candidate in listOf(url, "HTTPS://MEDIA.EXAMPLE.TEST/a%20b?q=x%2Fy", "https://127.0.0.1:443/video",
            "https://a-b.test:65535", "https://example.test?key=value")) {
            val source = assertNotNull(VideoSource.parse(candidate))
            assertEquals(candidate, source.url)
            assertEquals("VideoSource(<redacted>)", source.toString())
            assertFalse(source.toString().contains("signature"))
        }
    }

    @Test
    fun invalidSourcesDoNotReachPreparation() {
        for (candidate in listOf("", "http://example.test/v", "file:///private/video", "javascript:alert(1)",
            "https://", " https://example.test/v", "https://example.test/a b", "https://example.test/\n",
            "https://user:password@example.test/v", "https://user@example.test/v", "https://a..test/v",
            "https://-a.test/v", "https://a-.test/v", "https://a_test/v", "https://مثال.test/v",
            "https://example.test\\video", "https://example.test/v#fragment", "https://example.test:",
            "https://example.test/%", "https://example.test/%ZZ", "https://example.test/\u007f",
            "https://example.test/<video>", "https://example.test/مسیر",
            "https://example.test:0", "https://example.test:65536", "https://example.test:-1",
            "https://example.test:no", "https://example.test:99999999999999999999", "https://[::1]/v",
            "https://${"a".repeat(64)}.test", "https://${"a.".repeat(127)}a")) {
            assertNull(VideoSource.parse(candidate), "Invalid source was accepted")
            val player = FakeVideoPlayer()
            player.prepare(candidate)
            assertEquals(VideoState(VideoPhase.Error, failure = VideoFailure.InvalidSource), player.state.value)
            player.retry()
            assertEquals(VideoPhase.Error, player.state.value.phase)
        }
    }

    @Test
    fun preparationHasNoAutoplayAndRequiresPositiveDuration() {
        val player = FakeVideoPlayer()
        assertEquals(VideoState(), player.state.value)
        player.prepare(url)
        assertEquals(VideoState(VideoPhase.Preparing), player.state.value)
        player.play()
        assertEquals(VideoPhase.Preparing, player.state.value.phase)
        player.completePreparation(player.preparationId, 10_000)
        assertEquals(VideoState(VideoPhase.Paused, durationMs = 10_000), player.state.value)
        for (duration in listOf(0L, -1L)) {
            player.prepare(url)
            player.completePreparation(player.preparationId, duration)
            assertEquals(VideoState(VideoPhase.Error, failure = VideoFailure.UnsupportedMedia), player.state.value)
        }
    }

    @Test
    fun playPauseSeekEndAndReplayFollowOneTimeline() {
        val player = prepared()
        player.play()
        assertEquals(VideoPhase.Playing, player.state.value.phase)
        player.advanceBy(2_000)
        player.pause()
        assertEquals(VideoState(VideoPhase.Paused, 2_000, 10_000), player.state.value)
        player.advanceBy(5_000)
        assertEquals(2_000L, player.state.value.positionMs)
        player.seekTo(4_000)
        assertEquals(VideoState(VideoPhase.Paused, 4_000, 10_000), player.state.value)
        player.play()
        player.advanceBy(6_000)
        assertEquals(VideoState(VideoPhase.Ended, 10_000, 10_000), player.state.value)
        player.play()
        assertEquals(VideoState(VideoPhase.Playing, 0, 10_000), player.state.value)
    }

    @Test
    fun seekAndManualClockSaturateWithoutOverflow() {
        val player = prepared()
        player.seekTo(Long.MIN_VALUE)
        assertEquals(0L, player.state.value.positionMs)
        player.seekTo(Long.MAX_VALUE)
        assertEquals(VideoState(VideoPhase.Ended, 10_000, 10_000), player.state.value)
        player.seekTo(500)
        assertEquals(VideoState(VideoPhase.Paused, 500, 10_000), player.state.value)
        player.play()
        player.advanceBy(0)
        player.advanceBy(-1)
        assertEquals(500L, player.state.value.positionMs)
        player.advanceBy(Long.MAX_VALUE)
        assertEquals(VideoState(VideoPhase.Ended, 10_000, 10_000), player.state.value)
    }

    @Test
    fun irrelevantCommandsAreIdempotent() {
        val player = FakeVideoPlayer()
        player.play(); player.pause(); player.seekTo(10); player.retry(); player.advanceBy(50)
        player.fail(player.preparationId)
        assertEquals(VideoState(), player.state.value)
        player.prepare(url)
        player.pause(); player.seekTo(20); player.retry()
        assertEquals(VideoState(VideoPhase.Preparing), player.state.value)
        player.completePreparation(player.preparationId, 100)
        player.pause(); player.pause(); player.retry()
        assertEquals(VideoState(VideoPhase.Paused, durationMs = 100), player.state.value)
        player.play(); player.play()
        assertEquals(VideoState(VideoPhase.Playing, durationMs = 100), player.state.value)
        player.seekTo(100)
        player.pause(); player.advanceBy(500)
        assertEquals(VideoState(VideoPhase.Ended, 100, 100), player.state.value)
    }

    @Test
    fun replacedSourcesIgnoreOldReadyAndErrorCallbacks() {
        val player = prepared()
        val previous = player.preparationId
        player.play(); player.advanceBy(100)
        player.prepare("https://other.example.test/new")
        player.completePreparation(previous, 5_000)
        player.fail(previous)
        assertEquals(VideoState(VideoPhase.Preparing), player.state.value)
        player.completePreparation(player.preparationId, 3_000)
        val ready = player.state.value
        player.completePreparation(player.preparationId, 8_000)
        assertEquals(ready, player.state.value)
    }

    @Test
    fun failureRetryAndReplacementHaveNoSensitiveState() {
        val player = prepared()
        val oldId = player.preparationId
        player.play(); player.advanceBy(1_000)
        player.fail(oldId)
        assertEquals(VideoState(VideoPhase.Error, failure = VideoFailure.Unavailable), player.state.value)
        assertFalse(player.state.value.toString().contains("synthetic-secret"))
        player.play(); player.pause(); player.seekTo(0)
        assertEquals(VideoPhase.Error, player.state.value.phase)
        player.retry()
        assertTrue(player.preparationId > oldId)
        player.completePreparation(oldId, 100)
        assertEquals(VideoPhase.Preparing, player.state.value.phase)
        player.completePreparation(player.preparationId, 20_000)
        assertEquals(VideoState(VideoPhase.Paused, durationMs = 20_000), player.state.value)
        player.prepare("invalid")
        val invalidId = player.preparationId
        player.retry(); player.fail(invalidId)
        assertEquals(VideoFailure.InvalidSource, player.state.value.failure)
        player.prepare(url)
        player.fail(player.preparationId, VideoFailure.UnsupportedMedia)
        assertEquals(VideoFailure.UnsupportedMedia, player.state.value.failure)
    }

    @Test
    fun backgroundPausesWithoutResumingOrResetting() {
        val player = prepared()
        player.play(); player.advanceBy(1_234)
        player.onBackground(); player.onBackground()
        assertEquals(VideoState(VideoPhase.Paused, 1_234, 10_000), player.state.value)
        val snapshot = player.state.value
        player.play(); player.advanceBy(1)
        assertEquals(VideoState(VideoPhase.Paused, 1_234, 10_000), snapshot)
    }

    @Test
    fun navigationAndRepeatedDisposalAreTerminalInEveryState() {
        for (phase in VideoPhase.entries) {
            val player = FakeVideoPlayer()
            if (phase != VideoPhase.Idle) player.prepare(url)
            if (phase in setOf(VideoPhase.Paused, VideoPhase.Playing, VideoPhase.Ended)) {
                player.completePreparation(player.preparationId, 100)
            }
            if (phase == VideoPhase.Playing) player.play()
            if (phase == VideoPhase.Ended) player.seekTo(100)
            if (phase == VideoPhase.Error) player.fail(player.preparationId)
            if (phase == VideoPhase.Disposed) player.dispose()
            val callback = player.preparationId
            player.onNavigateAway(); player.dispose(); player.onNavigateAway()
            player.prepare(url); player.play(); player.pause(); player.retry(); player.seekTo(20)
            player.completePreparation(callback, 100); player.fail(callback); player.advanceBy(100)
            assertEquals(VideoState(VideoPhase.Disposed), player.state.value)
            assertEquals(1, player.releaseCount)
        }
        assertEquals(VideoState(), FakeVideoPlayer().state.value)
    }

    @Test
    fun allStatesAndErrorsHaveBothLanguageAccessibilityCopy() {
        for (labels in listOf(VideoPlayerLabels.English, VideoPlayerLabels.Persian)) {
            assertEquals(VideoPhase.entries.toSet(), labels.phases.keys)
            assertEquals(VideoFailure.entries.toSet(), labels.failures.keys)
            for (label in labels.phases.values + labels.failures.values) assertTrue(label.isNotBlank())
            for (label in listOf(labels.play, labels.pause, labels.retry, labels.dispose, labels.seek,
                labels.back, labels.mediaDescription)) assertTrue(label.isNotBlank())
        }
        assertEquals("Play", VideoPlayerLabels.English.play)
        assertEquals("پخش", VideoPlayerLabels.Persian.play)
        assertTrue(VideoPlayerLabels.Persian.mediaDescription.contains("A -> B"))
    }

    @Test
    fun missingAndBlankCopyIsRejectedRatherThanDisplayedAsAKey() {
        val labels = VideoPlayerLabels.English
        assertFailsWith<IllegalArgumentException> { labels.copy(phases = emptyMap()) }
        assertFailsWith<IllegalArgumentException> { labels.copy(failures = emptyMap()) }
        assertFailsWith<IllegalArgumentException> { labels.copy(play = " ") }
        assertFailsWith<IllegalArgumentException> {
            labels.copy(phases = labels.phases + (VideoPhase.Idle to ""))
        }
        assertFailsWith<IllegalArgumentException> {
            labels.copy(failures = labels.failures + (VideoFailure.InvalidSource to ""))
        }
    }
}
