package ir.hfathi.setwise.resources

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import ir.hfathi.setwise.video.FakeVideoPlayer
import ir.hfathi.setwise.video.VideoFailure
import ir.hfathi.setwise.video.VideoLabApp
import ir.hfathi.setwise.video.VideoPhase
import ir.hfathi.setwise.video.VideoPlayerColors
import ir.hfathi.setwise.video.VideoPlayerLabels
import ir.hfathi.setwise.video.VideoPlayerPort
import ir.hfathi.setwise.video.VideoPlayerScreen
import ir.hfathi.setwise.video.VideoState
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

/** Exercise translated controls in the actual Compose renderer, not a duplicated UI model. */
@OptIn(ExperimentalTestApi::class)
class VideoPlayerResourcesTest {
    private val catalog = runBlocking { checkNotNull(loadBundledCatalog()) }
    private val colors = VideoPlayerColors(Color.White, Color.Black, Color.Green, Color.Black)
    private val sample = "https://media.example.test/sample.mp4"

    private fun ComposeUiTest.click(label: String) {
        onNodeWithText(label).performScrollTo().performClick()
    }

    private fun prepared(): FakeVideoPlayer = FakeVideoPlayer().also {
        it.prepare(sample)
        it.completePreparation(it.preparationId, 10_000)
    }

    private class ObservedPlayer(val delegate: FakeVideoPlayer) : VideoPlayerPort by delegate {
        var pauses = 0
            private set

        override fun pause() { pauses++; delegate.pause() }
    }

    private fun resumedOwner(): LifecycleOwner = object : LifecycleOwner {
        override val lifecycle = LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.RESUMED }
    }

    @Test
    fun localizedControlsRecoverSeekPauseReplayAndReleaseInBothLanguagesAndThemes() {
        for (language in UiLanguage.entries) for (dark in listOf(false, true)) {
            val labels = VideoPlayerLabels(catalog, language)
            runComposeUiTest {
                setContent { VideoLabApp(initialLanguage = language, loadCatalog = { catalog }) }
                waitUntil(timeoutMillis = 10_000) { onAllNodes(hasText(labels.open)).fetchSemanticsNodes().size == 1 }
                click(labels.appearanceChoice(labels.system))
                if (dark) click(labels.appearanceChoice(labels.light))
                onNodeWithText(labels.appearanceChoice(if (dark) labels.dark else labels.light)).assertExists()
                click(labels.open)
                onNodeWithContentDescription(labels.mediaDescription).assertExists()
                for (label in listOf(labels.play, labels.pause, labels.seek, labels.retry, labels.simulateFailure)) {
                    onNodeWithText(label).assertIsNotEnabled()
                }
                click(labels.prepare)
                click(labels.ready)
                click(labels.play)
                click(labels.advance)
                click(labels.pause)
                onNodeWithText(labels.phases.getValue(VideoPhase.Paused)).assertExists()
                onNodeWithText(labels.position(5_000, 10_000)).assertExists()
                click(labels.seek)
                onNodeWithText(labels.position(0, 10_000)).assertExists()
                click(labels.simulateFailure)
                onNodeWithText(labels.failures.getValue(VideoFailure.Unavailable)).assertExists()
                onNodeWithText(labels.phases.getValue(VideoPhase.Error)).assertExists()
                onNodeWithText(labels.retry).assertIsEnabled()
                click(labels.retry)
                onNodeWithText(labels.failures.getValue(VideoFailure.Unavailable)).assertDoesNotExist()
                onNodeWithText(labels.phases.getValue(VideoPhase.Preparing)).assertExists()
                onNodeWithText(labels.ready).assertIsEnabled()
                onNodeWithText(labels.retry).assertIsNotEnabled()
                click(labels.ready)
                click(labels.play)
                click(labels.advance)
                click(labels.advance)
                onNodeWithText(labels.phases.getValue(VideoPhase.Ended)).assertExists()
                onNodeWithText(labels.position(10_000, 10_000)).assertExists()
                onNodeWithText(labels.play).assertIsEnabled()
                click(labels.play)
                onNodeWithText(labels.position(0, 10_000)).assertExists()
                click(labels.dispose)
                onNodeWithText(labels.phases.getValue(VideoPhase.Disposed)).assertExists()
                for (label in listOf(labels.play, labels.pause, labels.seek, labels.retry, labels.dispose,
                    labels.prepare, labels.ready, labels.advance, labels.simulateFailure)) {
                    onNodeWithText(label).assertIsNotEnabled()
                }
                click(labels.back)
                onNodeWithText(labels.open).assertIsDisplayed()
            }
        }
    }

    @Test
    fun everyFailureRendersSelectedLanguageCopyAndOnlyValidSourcesCanRetry() {
        for (language in UiLanguage.entries) {
            val labels = VideoPlayerLabels(catalog, language)
            val player = prepared()
            runComposeUiTest {
                setContent {
                    MaterialTheme {
                        VideoPlayerScreen(player, labels, colors, onBack = {}) { Text(labels.text(UiText.VideoMarker)) }
                    }
                }
                for (failure in VideoFailure.entries) {
                    runOnIdle {
                        if (failure == VideoFailure.InvalidSource) player.prepare("invalid")
                        else {
                            player.prepare(sample)
                            player.fail(player.preparationId, failure)
                        }
                    }
                    onNodeWithText(labels.phases.getValue(VideoPhase.Error)).assertIsDisplayed()
                    onNodeWithText(labels.failures.getValue(failure)).assertIsDisplayed()
                    onNodeWithText(labels.play).assertIsNotEnabled()
                    onNodeWithText(labels.seek).assertIsNotEnabled()
                    if (failure == VideoFailure.InvalidSource) onNodeWithText(labels.retry).assertIsNotEnabled()
                    else {
                        onNodeWithText(labels.retry).assertIsEnabled()
                        onNodeWithText(labels.retry).performClick()
                        onNodeWithText(labels.phases.getValue(VideoPhase.Preparing)).assertIsDisplayed()
                        onNodeWithText(labels.failures.getValue(failure)).assertDoesNotExist()
                        runOnIdle { assertEquals(VideoState(VideoPhase.Preparing), player.state.value) }
                    }
                }
            }
            assertEquals(1, player.releaseCount)
        }
    }

    @Test
    fun lifecyclePausesTheCurrentOwnerAndExternalOwnershipSurvivesReplacement() {
        val labels = VideoPlayerLabels(catalog, UiLanguage.Persian)
        val first = prepared().also { it.play(); it.advanceBy(1_234) }
        val second = prepared().also { it.play(); it.advanceBy(2_345) }
        val active = mutableStateOf(first)
        val releaseOnDispose = mutableStateOf(false)
        val shown = mutableStateOf(true)
        val owner = object : LifecycleOwner {
            override val lifecycle = LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.RESUMED }
        }
        runComposeUiTest {
            setContent {
                CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                    MaterialTheme {
                        if (shown.value) VideoPlayerScreen(active.value, labels, colors,
                            onBack = { shown.value = false }, releaseOnDispose = releaseOnDispose.value,
                            media = { Text(labels.text(UiText.VideoMarker)) })
                    }
                }
            }
            runOnIdle { owner.lifecycle.currentState = Lifecycle.State.CREATED }
            onNodeWithText(labels.phases.getValue(VideoPhase.Paused)).assertIsDisplayed()
            onNodeWithText(labels.position(1_234, 10_000)).assertIsDisplayed()
            runOnIdle { owner.lifecycle.currentState = Lifecycle.State.RESUMED }
            onNodeWithText(labels.phases.getValue(VideoPhase.Paused)).assertIsDisplayed()
            runOnIdle { first.play(); active.value = second }
            onNodeWithText(labels.position(2_345, 10_000)).assertIsDisplayed()
            runOnIdle { owner.lifecycle.currentState = Lifecycle.State.CREATED }
            onNodeWithText(labels.phases.getValue(VideoPhase.Paused)).assertIsDisplayed()
            runOnIdle {
                assertEquals(VideoState(VideoPhase.Playing, 1_234, 10_000), first.state.value)
                assertEquals(0, first.releaseCount)
                assertEquals(VideoState(VideoPhase.Paused, 2_345, 10_000), second.state.value)
                releaseOnDispose.value = true
            }
            waitForIdle()
            runOnIdle { assertEquals(0, second.releaseCount); shown.value = false }
            onNodeWithText(labels.title).assertDoesNotExist()
            runOnIdle {
                assertEquals(VideoState(VideoPhase.Disposed), second.state.value)
                assertEquals(1, second.releaseCount)
                owner.lifecycle.currentState = Lifecycle.State.RESUMED
                owner.lifecycle.currentState = Lifecycle.State.CREATED
                assertEquals(VideoPhase.Playing, first.state.value.phase)
                assertEquals(1, second.releaseCount)
                first.dispose()
                owner.lifecycle.currentState = Lifecycle.State.DESTROYED
            }
        }
    }

    @Test
    fun recompositionUsesTheLatestLabelsBackCallbackPlayerAndLifecycleOwner() {
        val english = VideoPlayerLabels(catalog, UiLanguage.English)
        val persian = VideoPlayerLabels(catalog, UiLanguage.Persian)
        val labels = mutableStateOf(english)
        val first = ObservedPlayer(prepared().also { it.play(); it.advanceBy(1_234) })
        val second = ObservedPlayer(prepared().also { it.play(); it.advanceBy(2_345) })
        val active = mutableStateOf<VideoPlayerPort>(first)
        val firstOwner = resumedOwner()
        val secondOwner = resumedOwner()
        val owner = mutableStateOf(firstOwner)
        val shown = mutableStateOf(true)
        var previousBackCalls = 0
        var currentBackCalls = 0
        val back = mutableStateOf<() -> Unit>({ previousBackCalls++; shown.value = false })
        runComposeUiTest {
            setContent {
                CompositionLocalProvider(LocalLifecycleOwner provides owner.value) {
                    MaterialTheme {
                        if (shown.value) VideoPlayerScreen(active.value, labels.value, colors, onBack = back.value) {
                            Text(labels.value.text(UiText.VideoMarker))
                        }
                    }
                }
            }
            onNodeWithText(english.position(1_234, 10_000)).assertIsDisplayed()
            runOnIdle {
                labels.value = persian
                back.value = { currentBackCalls++; shown.value = false }
            }
            onNodeWithText(persian.title).assertIsDisplayed()
            onNodeWithText(english.title).assertDoesNotExist()
            onNodeWithContentDescription(persian.mediaDescription).assertExists()
            onNodeWithText(persian.position(1_234, 10_000)).assertIsDisplayed()
            runOnIdle { owner.value = secondOwner }
            waitForIdle()
            runOnIdle { (firstOwner.lifecycle as LifecycleRegistry).currentState = Lifecycle.State.CREATED }
            onNodeWithText(persian.phases.getValue(VideoPhase.Playing)).assertIsDisplayed()
            runOnIdle {
                assertEquals(0, first.pauses)
                assertEquals(0, first.delegate.releaseCount)
                (secondOwner.lifecycle as LifecycleRegistry).currentState = Lifecycle.State.CREATED
            }
            onNodeWithText(persian.phases.getValue(VideoPhase.Paused)).assertIsDisplayed()
            runOnIdle {
                assertEquals(1, first.pauses)
                (secondOwner.lifecycle as LifecycleRegistry).currentState = Lifecycle.State.RESUMED
            }
            onNodeWithText(persian.phases.getValue(VideoPhase.Paused)).assertIsDisplayed()
            runOnIdle { active.value = second }
            onNodeWithText(persian.position(2_345, 10_000)).assertIsDisplayed()
            runOnIdle {
                assertEquals(1, first.delegate.releaseCount)
                assertEquals(0, second.delegate.releaseCount)
                (secondOwner.lifecycle as LifecycleRegistry).currentState = Lifecycle.State.CREATED
            }
            onNodeWithText(persian.phases.getValue(VideoPhase.Paused)).assertIsDisplayed()
            runOnIdle { assertEquals(1, first.pauses); assertEquals(1, second.pauses) }
            onNodeWithText(persian.back).performClick()
            onNodeWithText(persian.title).assertDoesNotExist()
            runOnIdle {
                assertEquals(0, previousBackCalls)
                assertEquals(1, currentBackCalls)
                assertEquals(1, second.delegate.releaseCount)
                for (lifecycleOwner in listOf(firstOwner, secondOwner)) {
                    val registry = lifecycleOwner.lifecycle as LifecycleRegistry
                    registry.currentState = Lifecycle.State.RESUMED
                    registry.currentState = Lifecycle.State.CREATED
                    registry.currentState = Lifecycle.State.DESTROYED
                }
                assertEquals(1, first.pauses)
                assertEquals(1, second.pauses)
                assertEquals(1, first.delegate.releaseCount)
                assertEquals(1, second.delegate.releaseCount)
            }
        }
    }
}
