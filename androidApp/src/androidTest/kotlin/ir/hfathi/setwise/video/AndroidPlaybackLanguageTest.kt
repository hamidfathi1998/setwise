package ir.hfathi.setwise.video

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.ViewModelProvider
import ir.hfathi.setwise.MainActivity
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Uses the public HTTPS sample, so this runs with the device video suite, outside offline resources. */
class AndroidPlaybackLanguageTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private fun click(label: String) {
        compose.onNodeWithContentDescription(label).assertIsEnabled().performScrollTo().assertIsDisplayed().performClick()
    }

    private fun awaitText(text: String) {
        compose.waitUntil(timeoutMillis = 30_000) {
            compose.onAllNodes(hasText(text)).fetchSemanticsNodes().size == 1
        }
        compose.onNodeWithText(text).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun renderedFrameFollowsThePlayingLanguageAndClearsOnNetworkFailure() {
        val english = "Language: \u2068English\u2069"
        val persian = "زبان: \u2068فارسی\u2069"
        compose.waitUntil(timeoutMillis = 15_000) {
            compose.onAllNodes(hasText(english) or hasText(persian)).fetchSemanticsNodes().size == 1
        }
        if (compose.onAllNodes(hasText(persian)).fetchSemanticsNodes().isNotEmpty()) click(persian)
        click("Open real playback lab")
        click("Load HTTPS sample")
        awaitText("Paused")
        click("Play")
        awaitText("Video frame received")
        val owner = compose.runOnIdle {
            ViewModelProvider(compose.activity)[AndroidVideoPlayerViewModel::class.java]
        }
        val engine = compose.runOnIdle { checkNotNull(owner.obtain().nativeEngine) }

        click(english)
        awaitText("تصویر ویدیو دریافت شد")
        compose.onNodeWithText("Video frame received").assertDoesNotExist()
        awaitText("در حال پخش")
        compose.runOnIdle { assertSame(engine, owner.obtain().nativeEngine) }
        click("مکث")
        click("رفتن به نیمه")
        awaitText("مکث‌شده")
        val midpoint = compose.runOnIdle { owner.obtain().state.value }
        // A device may report the closest decoded frame rather than the exact millisecond.
        assertTrue(kotlin.math.abs(midpoint.positionMs - midpoint.durationMs / 2) < 1_000)
        click("رفتن به پایان")
        awaitText("پایان‌یافته")

        click("آزمایش خطای شبکه")
        awaitText("ویدیو در دسترس نیست؛ دوباره تلاش کنید.")
        compose.onNodeWithText("تصویر ویدیو دریافت شد").assertDoesNotExist()
        compose.onNodeWithContentDescription("رفتن به نیمه").assertIsNotEnabled()
        compose.onNodeWithContentDescription("تلاش دوباره").assertIsEnabled()
        click(persian)
        awaitText("Video unavailable. Retry when ready.")
        compose.onNodeWithText("Video frame received").assertDoesNotExist()
    }
}
