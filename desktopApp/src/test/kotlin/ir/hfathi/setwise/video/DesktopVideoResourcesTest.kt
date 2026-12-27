package ir.hfathi.setwise.video

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.v2.runComposeUiTest
import ir.hfathi.setwise.resources.UiLanguage
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class DesktopVideoResourcesTest {
    private fun ComposeUiTest.click(label: String) {
        // Dispatch on the Swing event thread that owns DesktopVideoPlayer.
        onNodeWithContentDescription(label).assertIsEnabled().performScrollTo().assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.OnClick)
    }

    @Test
    fun invalidSourceSurvivesPreferenceChangesAndReopeningStartsFresh() = runComposeUiTest {
        val owner = DesktopVideoPlayerOwner()
        setContent {
            VideoLabApp(initialLanguage = UiLanguage.English) { labels, colors, back ->
                DesktopVideoPlayerLab(owner, labels, colors, back)
            }
        }
        waitUntil(timeoutMillis = 10_000) { onAllNodes(hasText("Open real playback lab")).fetchSemanticsNodes().size == 1 }
        click("Appearance: \u2068System\u2069")
        click("Open real playback lab")
        onNodeWithText("Desktop playback lab").assertIsDisplayed()
        onNodeWithContentDescription("Sintel sample video; unmirrored picture").assertExists()
        click("Test invalid URL")
        onNodeWithText("Use a valid HTTPS video address.").performScrollTo().assertIsDisplayed()
        onNodeWithContentDescription("Retry").assertIsNotEnabled()

        click("Language: \u2068English\u2069")
        click("ظاهر: \u2068روشن\u2069")
        onNodeWithText("آزمایش پخش واقعی دسکتاپ").assertIsDisplayed()
        onNodeWithContentDescription("ویدیوی نمونهٔ Sintel؛ تصویر بدون آینه‌سازی").assertExists()
        onNodeWithContentDescription("Sintel sample video; unmirrored picture").assertDoesNotExist()
        onNodeWithText("نشانی معتبر ویدیو با HTTPS وارد کنید.").performScrollTo().assertIsDisplayed()
        onNodeWithContentDescription("تلاش دوباره").assertIsNotEnabled()
        click("آزادسازی پخش‌کننده")
        onNodeWithText("پخش‌کننده آزاد شد").assertExists()
        onNodeWithContentDescription("بارگذاری نمونهٔ HTTPS").assertIsNotEnabled()
        click("بازگشت")
        click("باز کردن آزمایش پخش واقعی")
        onNodeWithText("ویدیویی بارگذاری نشده").assertExists()
        onNodeWithContentDescription("بارگذاری نمونهٔ HTTPS").assertIsEnabled()
        onNodeWithContentDescription("ظاهر: \u2068تیره\u2069").assertExists()
    }

    @Test
    fun replacingTheOwnerNeverShowsTheOldFailureOnTheFirstFrame() = runComposeUiTest {
        val owner = mutableStateOf(DesktopVideoPlayerOwner())
        setContent {
            VideoLabApp(initialLanguage = UiLanguage.Persian) { labels, colors, back ->
                DesktopVideoPlayerLab(owner.value, labels, colors, back)
            }
        }
        val open = "باز کردن آزمایش پخش واقعی"
        waitUntil(timeoutMillis = 10_000) { onAllNodes(hasText(open)).fetchSemanticsNodes().size == 1 }
        click(open)
        val first = runOnIdle { owner.value.obtain() }
        click("آزمایش نشانی نامعتبر")
        val message = "نشانی معتبر ویدیو با HTTPS وارد کنید."
        onNodeWithText(message).assertExists()

        // Waiting for the next flow emission would hide a stale error in the replacement UI.
        mainClock.autoAdvance = false
        try {
            runOnIdle { owner.value = DesktopVideoPlayerOwner() }
            mainClock.advanceTimeByFrame()
            runOnIdle { assertEquals(VideoPhase.Disposed, first.state.value.phase) }
            onNodeWithText(message).assertDoesNotExist()
            onNodeWithText("ویدیویی بارگذاری نشده").assertExists()
            onNodeWithContentDescription("رفتن به نیمه").assertIsNotEnabled()
        } finally {
            mainClock.autoAdvance = true
        }
    }

    @Test
    fun synchronousDecoderFailuresUseLocalizedCopyAndOnlyExplicitRetryReopens() = runComposeUiTest {
        var attempts = 0
        val owner = DesktopVideoPlayerOwner {
            DesktopVideoPlayer({
                attempts++
                if (attempts == 1) throw IllegalArgumentException("synthetic decoder detail")
                throw UnsupportedOperationException("synthetic runtime detail")
            }, object : PreparationDeadline {
                override fun start(action: () -> Unit) = error("No engine was created")
                override fun cancel() = Unit
            })
        }
        setContent {
            VideoLabApp(initialLanguage = UiLanguage.Persian) { labels, colors, back ->
                DesktopVideoPlayerLab(owner, labels, colors, back)
            }
        }
        waitUntil(timeoutMillis = 10_000) { onAllNodes(hasText("باز کردن آزمایش پخش واقعی")).fetchSemanticsNodes().size == 1 }
        click("باز کردن آزمایش پخش واقعی")
        click("آزمایش قالب پشتیبانی‌نشده")
        onNodeWithText("این رسانه قابل پخش نیست.").performScrollTo().assertIsDisplayed()
        onNodeWithContentDescription("تلاش دوباره").assertIsEnabled()
        click("زبان: \u2068فارسی\u2069")
        onNodeWithText("This media cannot be played.").performScrollTo().assertIsDisplayed()
        runOnIdle { assertEquals(1, attempts) }
        click("Retry")
        onNodeWithText("Video unavailable. Retry when ready.").performScrollTo().assertIsDisplayed()
        onNodeWithText("synthetic", substring = true).assertDoesNotExist()
        click("Language: \u2068English\u2069")
        onNodeWithText("ویدیو در دسترس نیست؛ دوباره تلاش کنید.").performScrollTo().assertIsDisplayed()
        onNodeWithContentDescription("رفتن به نیمه").assertIsNotEnabled()
        runOnIdle { assertEquals(2, attempts) }
    }
}
