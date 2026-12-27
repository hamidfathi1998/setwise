package ir.hfathi.setwise.resources

import android.content.res.Configuration
import android.os.Build
import android.view.View
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.view.WindowCompat
import androidx.lifecycle.ViewModelProvider
import ir.hfathi.setwise.MainActivity
import ir.hfathi.setwise.video.AndroidVideoPlayerViewModel
import ir.hfathi.setwise.video.VideoFailure
import ir.hfathi.setwise.video.VideoPhase
import ir.hfathi.setwise.video.VideoState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test

class AndroidVideoResourcesTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private fun click(label: String) {
        compose.onNodeWithContentDescription(label).assertIsEnabled().performScrollTo().performClick()
    }

    private fun assertSystemBars(lightStatusBar: Boolean) = compose.runOnIdle {
        val window = compose.activity.window
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        assertEquals("status bar", lightStatusBar, controller.isAppearanceLightStatusBars)
        if (Build.VERSION.SDK_INT >= 26) {
            val nightMode = compose.activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
            assertEquals(
                "navigation bar", nightMode != Configuration.UI_MODE_NIGHT_YES,
                controller.isAppearanceLightNavigationBars,
            )
        }
    }

    @Test
    fun configurationDispatchKeepsTheSelectedBarContrast() {
        openInEnglish()
        click("Appearance: \u2068System\u2069")
        for (light in listOf(true, false)) {
            if (!light) click("Appearance: \u2068Light\u2069")
            assertSystemBars(lightStatusBar = light)
            compose.runOnIdle {
                val decor = compose.activity.window.decorView
                decor.dispatchConfigurationChanged(Configuration(decor.resources.configuration))
            }
            assertSystemBars(lightStatusBar = light)
        }
    }

    private fun openInEnglish() {
        val english = "Language: \u2068English\u2069"
        val persian = "زبان: \u2068فارسی\u2069"
        compose.waitUntil(timeoutMillis = 15_000) {
            compose.onAllNodes(hasContentDescription(english) or hasContentDescription(persian))
                .fetchSemanticsNodes().size == 1
        }
        if (compose.onAllNodes(hasContentDescription(persian)).fetchSemanticsNodes().isNotEmpty()) click(persian)
        compose.onNodeWithContentDescription(english).assertIsDisplayed()
    }

    @Test
    fun pausedPositionAndFailureStayOnScreenAcrossLanguageAndThemeChanges() {
        openInEnglish()
        click("Appearance: \u2068System\u2069")
        assertSystemBars(lightStatusBar = true)
        click("Open video lab")
        click("Prepare sample")
        click("Complete preparation")
        click("Play")
        click("Advance 5 seconds")
        click("Pause")
        compose.onNodeWithText("\u20665000\u2069 / \u206610000\u2069 ms").performScrollTo().assertIsDisplayed()
        click("Language: \u2068English\u2069")
        click("ظاهر: \u2068روشن\u2069")
        assertSystemBars(lightStatusBar = false)
        compose.onNodeWithText("مکث‌شده").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("\u2066۵۰۰۰\u2069 / \u2066۱۰۰۰۰\u2069 میلی‌ثانیه").performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("جهت تصویر: A -> B").assertExists()
        compose.onNodeWithContentDescription("پخش").assertIsEnabled()
        compose.onNodeWithContentDescription("مکث").assertIsNotEnabled()
        click("شبیه‌سازی خطای پخش")
        compose.onNodeWithText("ویدیو در دسترس نیست؛ دوباره تلاش کنید.").performScrollTo().assertIsDisplayed()
        click("زبان: \u2068فارسی\u2069")
        compose.onNodeWithContentDescription("Appearance: \u2068Dark\u2069").assertExists()
        assertSystemBars(lightStatusBar = false)
        compose.onNodeWithText("Video unavailable. Retry when ready.").performScrollTo().assertIsDisplayed()
        click("Retry")
        compose.onNodeWithText("Preparing video").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun nativeSurfaceAndControlsSwitchLanguagesWithoutReopeningThePlayer() {
        openInEnglish()
        click("Open real playback lab")
        compose.onNodeWithText("Android playback lab").performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("Sintel sample video; unmirrored picture").assertExists()
        click("Release player")
        click("Language: \u2068English\u2069")
        compose.onNodeWithText("آزمایش پخش واقعی Android").performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("ویدیوی نمونهٔ Sintel؛ تصویر بدون آینه‌سازی").assertExists()
        compose.onNodeWithContentDescription("Sintel sample video; unmirrored picture").assertDoesNotExist()
        compose.onNodeWithText("پخش‌کننده آزاد شد").performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("بارگذاری نمونهٔ HTTPS").assertIsNotEnabled()
        click("بازگشت")
        click("باز کردن آزمایش پخش واقعی")
        compose.onNodeWithText("ویدیویی بارگذاری نشده").performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("بارگذاری نمونهٔ HTTPS").assertIsEnabled()
    }

    @Test
    fun activityRecreationKeepsTheLocalizedNativePlayerUntilItsCompositionIsRemoved() {
        openInEnglish()
        click("Appearance: \u2068System\u2069")
        click("Appearance: \u2068Light\u2069")
        click("Open real playback lab")
        val originalActivity = compose.activity
        val player = compose.runOnIdle {
            ViewModelProvider(originalActivity)[AndroidVideoPlayerViewModel::class.java].obtain().also {
                it.prepare("invalid") // Typed failure with no network or decoder dependency.
            }
        }
        click("Language: \u2068English\u2069")
        val failure = "نشانی معتبر ویدیو با HTTPS وارد کنید."
        compose.onNodeWithText(failure).performScrollTo().assertIsDisplayed()

        compose.activityRule.scenario.recreate()
        compose.waitUntil(timeoutMillis = 15_000) {
            compose.onAllNodes(hasContentDescription("زبان: \u2068فارسی\u2069")).fetchSemanticsNodes().size == 1
        }
        compose.onNodeWithText(failure).performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("ظاهر: \u2068تیره\u2069").assertExists()
        assertSystemBars(lightStatusBar = false)
        compose.runOnIdle {
            val recreatedActivity = compose.activity
            assertNotSame(originalActivity, recreatedActivity)
            assertSame(player, ViewModelProvider(recreatedActivity)[AndroidVideoPlayerViewModel::class.java].obtain())
            assertEquals(VideoState(VideoPhase.Error, failure = VideoFailure.InvalidSource), player.state.value)
            // Detach the lab while retaining the Activity and its ViewModel store.
            recreatedActivity.setContentView(View(recreatedActivity))
        }
        assertEquals(VideoState(VideoPhase.Disposed), player.state.value)
    }
}
