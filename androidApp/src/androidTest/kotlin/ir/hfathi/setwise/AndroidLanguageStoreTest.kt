package ir.hfathi.setwise

import android.app.LocaleManager
import android.os.LocaleList
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.filters.SdkSuppress
import ir.hfathi.setwise.resources.AppLanguage
import ir.hfathi.setwise.resources.UiLanguage
import ir.hfathi.setwise.resources.UiText
import ir.hfathi.setwise.video.VideoLabApp
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AndroidLanguageStoreTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val temporary = TemporaryFolder()

    @Test
    fun deviceFilesDistinguishFirstLaunchFromAnUnreadableOrCorruptPreference() = runBlocking {
        val root = temporary.root
        val store = AndroidLanguageStore { root }
        assertNull(store.read())
        val theme = temporary.newFile("appearance").apply { writeText("dark") }
        for (language in UiLanguage.entries) {
            store.write(language)
            assertEquals(language.tag, AndroidLanguageStore { root }.read())
            assertEquals("dark", theme.readText())
        }
        val file = root.resolve("language").apply { writeText("fa-IR") }
        for (source in listOf(store, AndroidLanguageStore { theme })) {
            val app = AppLanguage(this, source)
            app.restore()
            assertEquals(UiText.LanguageReadFailure, app.choice?.warning)
            assertEquals(UiLanguage.Persian, app.choice?.resolve("fa-IR"))
            assertEquals("fa-IR", file.readText())
        }
    }

    private fun launch(content: @Composable (AppLanguage) -> Unit) {
        val root = temporary.root
        val store = AndroidLanguageStore { root }
        compose.runOnUiThread {
            val activity = compose.activity
            activity.setContentView(ComposeView(activity).apply {
                setContent {
                    val scope = rememberCoroutineScope()
                    content(remember { AppLanguage(scope, store) })
                }
            })
        }
    }

    private fun await(label: String) {
        compose.waitUntil(timeoutMillis = 15_000) {
            compose.onAllNodes(hasText(label)).fetchSemanticsNodes().size == 1
        }
        compose.onNodeWithText(label).performScrollTo().assertIsDisplayed()
    }

    private fun click(label: String) = compose.onNodeWithContentDescription(label).performScrollTo().performClick()

    private fun playFiveSeconds() {
        await("Open video lab")
        click("Open video lab")
        click("Prepare sample")
        click("Complete preparation")
        click("Play")
        click("Advance 5 seconds")
        await("\u20665000\u2069 / \u206610000\u2069 ms")
    }

    @Test
    @SdkSuppress(minSdkVersion = 33) // Per-app framework locales require Android 13.
    fun frameworkLocaleAndDirectionChangesKeepPlayingWithoutWritingAnOverride() {
        val activity = compose.activity
        val manager = checkNotNull(activity.getSystemService(LocaleManager::class.java))
        val original = manager.applicationLocales
        try {
            launch { VideoLabApp(appLanguage = it) }
            if (activity.resources.configuration.locales[0].language == "fa") {
                manager.applicationLocales = LocaleList.forLanguageTags("de-DE")
            }
            playFiveSeconds()
            manager.applicationLocales = LocaleList.forLanguageTags("fa-IR")
            await("در حال پخش")
            await("\u2066۵۰۰۰\u2069 / \u2066۱۰۰۰۰\u2069 میلی‌ثانیه")
            assertEquals(LayoutDirection.Rtl, compose.onNodeWithText("در حال پخش").fetchSemanticsNode().layoutInfo.layoutDirection)
            manager.applicationLocales = LocaleList.forLanguageTags("de-DE")
            await("Playing")
            await("\u20665000\u2069 / \u206610000\u2069 ms")
            assertEquals(LayoutDirection.Ltr, compose.onNodeWithText("Playing").fetchSemanticsNode().layoutInfo.layoutDirection)
            assertSame(activity, compose.activity)
            assertTrue(temporary.root.list()!!.isEmpty())
        } finally {
            manager.applicationLocales = original
        }
    }

    @Test
    fun writeFailureAndRetryKeepTheActiveRouteAndPosition() {
        val root = temporary.root
        val conflict = temporary.newFolder("language")
        launch { VideoLabApp(appLanguage = it, systemTag = "de-DE") }
        await("Couldn’t load your language preference. Using the default language.")
        playFiveSeconds()
        click("Language: \u2068English\u2069")
        val retry = "تلاش دوباره برای ذخیرهٔ زبان"
        await(retry)
        val position = "\u2066۵۰۰۰\u2069 / \u2066۱۰۰۰۰\u2069 میلی‌ثانیه"
        await(position)
        assertEquals(listOf("language"), root.list()!!.toList())
        check(conflict.delete())
        click(retry)
        compose.waitUntil(timeoutMillis = 15_000) { root.resolve("language").isFile }
        assertEquals("fa", root.resolve("language").readText())
        compose.onNodeWithText(retry).assertDoesNotExist()
        await("در حال پخش")
        await(position)
    }
}
