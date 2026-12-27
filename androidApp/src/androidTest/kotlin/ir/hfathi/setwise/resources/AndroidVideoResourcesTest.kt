package ir.hfathi.setwise.resources

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import ir.hfathi.setwise.MainActivity
import org.junit.Rule
import org.junit.Test

class AndroidVideoResourcesTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private fun click(label: String) {
        compose.onNodeWithContentDescription(label).assertIsEnabled().performScrollTo().performClick()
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
        click("Open video lab")
        click("Prepare sample")
        click("Complete preparation")
        click("Play")
        click("Advance 5 seconds")
        click("Pause")
        compose.onNodeWithText("\u20665000\u2069 / \u206610000\u2069 ms").performScrollTo().assertIsDisplayed()
        click("Language: \u2068English\u2069")
        click("ظاهر: \u2068روشن\u2069")
        compose.onNodeWithText("مکث‌شده").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("\u2066۵۰۰۰\u2069 / \u2066۱۰۰۰۰\u2069 میلی‌ثانیه").performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("جهت تصویر: A -> B").assertExists()
        compose.onNodeWithContentDescription("پخش").assertIsEnabled()
        compose.onNodeWithContentDescription("مکث").assertIsNotEnabled()
        click("شبیه‌سازی خطای پخش")
        compose.onNodeWithText("ویدیو در دسترس نیست؛ دوباره تلاش کنید.").performScrollTo().assertIsDisplayed()
        click("زبان: \u2068فارسی\u2069")
        compose.onNodeWithContentDescription("Appearance: \u2068Dark\u2069").assertExists()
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
}
