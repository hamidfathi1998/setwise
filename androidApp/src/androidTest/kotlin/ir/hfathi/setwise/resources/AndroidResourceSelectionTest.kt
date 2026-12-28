package ir.hfathi.setwise.resources

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalProvidableLocaleList
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import ir.hfathi.setwise.AppAndroidPreview
import ir.hfathi.setwise.MainActivity
import ir.hfathi.setwise.video.AndroidVideoPlayerLab
import ir.hfathi.setwise.video.AndroidVideoPlayerViewModel
import ir.hfathi.setwise.video.FakeVideoPlayer
import ir.hfathi.setwise.video.VideoLabApp
import ir.hfathi.setwise.video.VideoPhase
import ir.hfathi.setwise.video.VideoPlayerColors
import ir.hfathi.setwise.video.VideoPlayerLabels
import ir.hfathi.setwise.video.VideoPlayerPort
import ir.hfathi.setwise.video.VideoPlayerScreen
import ir.hfathi.setwise.video.VideoState
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class AndroidResourceSelectionTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    // Each launch needs a fresh composition, including the remembered startup language.
    private fun launch(content: @Composable () -> Unit) = compose.runOnUiThread {
        val activity = compose.activity
        activity.setContentView(ComposeView(activity).apply { setContent(content) })
    }

    private fun awaitNode(text: String): SemanticsNodeInteraction {
        compose.waitUntil(timeoutMillis = 15_000) {
            compose.onAllNodes(hasText(text)).fetchSemanticsNodes().size == 1
        }
        return compose.onNodeWithText(text)
    }

    private fun awaitText(text: String) {
        awaitNode(text).performScrollTo().assertIsDisplayed()
    }

    private fun click(label: String) {
        compose.onNodeWithContentDescription(label).assertIsEnabled().performScrollTo().performClick()
    }

    @Test
    fun bundledPreviewResolvesPersianAndUnsupportedLocalesAndPreservesAnExplicitChoice() {
        val locales = mutableStateOf(LocaleList(Locale("fa-IR")))
        val preview: @Composable () -> Unit = {
            CompositionLocalProvider(LocalProvidableLocaleList provides locales.value) { AppAndroidPreview() }
        }
        launch(preview)
        awaitText("باز کردن آزمایش ویدیو")
        val persian = compose.onNodeWithText("باز کردن آزمایش ویدیو").fetchSemanticsNode()
        assertEquals(LayoutDirection.Rtl, persian.layoutInfo.layoutDirection)
        click("زبان: \u2068فارسی\u2069")
        compose.runOnIdle { locales.value = LocaleList(Locale("fa-AF")) }
        awaitText("Open video lab")
        compose.onNodeWithText("Open real playback lab").assertDoesNotExist()

        compose.runOnIdle { locales.value = LocaleList(Locale("de-DE")) }
        launch(preview)
        awaitText("Open video lab")
        val english = compose.onNodeWithText("Open video lab").fetchSemanticsNode()
        assertEquals(LayoutDirection.Ltr, english.layoutInfo.layoutDirection)
        compose.onNodeWithText("باز کردن آزمایش ویدیو").assertDoesNotExist()
    }

    @Test
    fun replacingStartupInputsKeepsTheSelectedLanguageAndLoadedCatalog() {
        val initial = mutableStateOf<UiLanguage?>(null)
        val reads = mutableListOf<UiLanguage?>()
        val firstObserver = mutableListOf<UiLanguage>()
        val nextObserver = mutableListOf<UiLanguage>()
        launch {
            val startup = initial.value
            val observer = if (startup == null) firstObserver else nextObserver
            CompositionLocalProvider(LocalProvidableLocaleList provides LocaleList(Locale("en-US"))) {
                VideoLabApp(
                    initialLanguage = startup,
                    loadCatalog = { reads += startup; loadBundledCatalog() },
                    onLanguageChanged = { observer += it },
                )
            }
        }
        awaitText("Open video lab")
        click("Open video lab")
        click("Language: \u2068English\u2069")
        awaitText("آماده‌سازی نمونه")
        compose.runOnIdle { initial.value = UiLanguage.English }
        awaitText("آماده‌سازی نمونه")
        click("زبان: \u2068فارسی\u2069")
        awaitText("Prepare sample")
        compose.runOnIdle {
            assertEquals(listOf<UiLanguage?>(null), reads)
            assertEquals(UiLanguage.Persian, firstObserver.last())
            assertEquals(UiLanguage.Persian, nextObserver.first())
            assertEquals(UiLanguage.English, nextObserver.last())
        }
    }

    @Test
    fun malformedCatalogReplacesLoadingWithLocalizedFailureAndNoControls() {
        for (language in UiLanguage.entries) {
            val bytes = CompletableDeferred<ByteArray>()
            launch {
                VideoLabApp(initialLanguage = language, loadCatalog = { loadBundledCatalog { bytes.await() } })
            }
            awaitText(ResourceBootstrap.loading(language))
            bytes.complete("{}".encodeToByteArray())
            awaitText(ResourceBootstrap.failure(language))
            compose.onNodeWithText(ResourceBootstrap.loading(language)).assertDoesNotExist()
            compose.onNodeWithText("Open video lab").assertDoesNotExist()
            compose.onNodeWithText("باز کردن آزمایش ویدیو").assertDoesNotExist()
        }
    }

    @Test
    fun unavailableFontsKeepTheSimulationUsableInPersianAndEnglish() {
        val pending = CompletableDeferred<Unit>()
        val requested = mutableListOf<BundledUiFont>()
        val languages = mutableListOf<UiLanguage>()
        launch {
            VideoLabApp(initialLanguage = UiLanguage.Persian, onLanguageChanged = { languages += it },
                loadFont = { requested += it; pending.await(); error("missing font") })
        }
        compose.onNodeWithContentDescription("در حال بارگذاری…").assertIsDisplayed()
        compose.onNodeWithText("باز کردن آزمایش ویدیو").assertDoesNotExist()
        pending.complete(Unit)
        awaitText("قلم اصلی در دسترس نیست. از قلم جایگزین استفاده می‌شود.")
        click("باز کردن آزمایش ویدیو")
        click("آماده‌سازی نمونه")
        click("تکمیل آماده‌سازی")
        click("پخش")
        repeat(2) { click("پنج ثانیه جلو برو") }
        awaitText("پایان‌یافته")
        click("رفتن به ابتدا")
        awaitText("مکث‌شده")
        awaitText("\u2066۰\u2069 / \u2066۱۰۰۰۰\u2069 میلی‌ثانیه")
        click("زبان: \u2068فارسی\u2069")
        awaitText("The preferred font is unavailable. A fallback font is in use.")
        awaitText("Paused")
        click("Release player")
        compose.onNodeWithContentDescription("Prepare sample").assertIsNotEnabled()
        click("Back")
        awaitText("Open video lab")
        compose.runOnIdle {
            assertEquals(listOf(BundledUiFont.Preferred, BundledUiFont.Fallback), requested)
            assertEquals(UiLanguage.Persian, languages.first())
            assertEquals(UiLanguage.English, languages.last())
        }
    }

    @Test
    fun aProvidedFontFailureSurfaceTakesPrecedenceOverTheCatalog() {
        for (language in UiLanguage.entries) {
            val pending = CompletableDeferred<Unit>()
            launch {
                VideoLabApp(initialLanguage = language, loadFont = { pending.await(); error("missing font") },
                    loadCatalog = { null }, fontStatus = { selected, failed ->
                        Text(if (failed) ResourceBootstrap.fontFailure(selected) else ResourceBootstrap.loading(selected))
                    })
            }
            awaitNode(ResourceBootstrap.loading(language)).assertIsDisplayed()
            compose.onNodeWithText(ResourceBootstrap.fontFailure(language)).assertDoesNotExist()
            pending.complete(Unit)
            awaitNode(ResourceBootstrap.fontFailure(language)).assertIsDisplayed()
            compose.onNodeWithText(ResourceBootstrap.loading(language)).assertDoesNotExist()
            compose.onNodeWithText(ResourceBootstrap.failure(language)).assertDoesNotExist()
        }
    }

    @Test
    fun stoppingTheActivityPausesTheReplacementPlayerWithItsPersianPositionIntact() {
        fun playing(position: Long) = FakeVideoPlayer().apply {
            prepare("https://media.example.test/sample.mp4")
            completePreparation(preparationId, 10_000)
            play()
            advanceBy(position)
        }
        val first = playing(1_234)
        val second = playing(2_345)
        val current = mutableStateOf<VideoPlayerPort>(first)
        launch {
            VideoLabApp(initialLanguage = UiLanguage.English) { labels, colors, back ->
                VideoPlayerScreen(current.value, labels, colors, back) { Text(labels.text(UiText.VideoMarker)) }
            }
        }
        awaitText("Open real playback lab")
        click("Open real playback lab")
        awaitText("\u20661234\u2069 / \u206610000\u2069 ms")
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        assertEquals(VideoState(VideoPhase.Paused, 1_234, 10_000), first.state.value)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        awaitText("Paused")
        click("Language: \u2068English\u2069")
        compose.runOnIdle { current.value = second }
        val position = "\u2066۲۳۴۵\u2069 / \u2066۱۰۰۰۰\u2069 میلی‌ثانیه"
        awaitText(position)
        assertEquals(LayoutDirection.Ltr, compose.onNodeWithText(position).fetchSemanticsNode().layoutInfo.layoutDirection)
        assertEquals(1, first.releaseCount)
        awaitText("در حال پخش")
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        assertEquals(VideoState(VideoPhase.Paused, 2_345, 10_000), second.state.value)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        awaitText("مکث‌شده")
        awaitText(position)
        click("بازگشت")
        awaitText("باز کردن آزمایش پخش واقعی")
        assertEquals(1, second.releaseCount)
    }

    @Test
    fun losingAndRestoringTheNativeLabPreservesTheLanguageAndReleasesTheOldPlayer() {
        val available = mutableStateOf(true)
        val native: @Composable (VideoPlayerLabels, VideoPlayerColors, () -> Unit) -> Unit =
            { labels, colors, back -> AndroidVideoPlayerLab(labels, colors, back) }
        launch {
            VideoLabApp(initialLanguage = UiLanguage.English, platformLab = if (available.value) native else null)
        }
        awaitText("Open real playback lab")
        click("Open real playback lab")
        click("Language: \u2068English\u2069")
        awaitText("آزمایش پخش واقعی Android")
        val original = compose.runOnIdle {
            ViewModelProvider(compose.activity)[AndroidVideoPlayerViewModel::class.java].obtain()
        }
        compose.runOnIdle { available.value = false }
        awaitText("باز کردن آزمایش ویدیو")
        assertEquals(VideoPhase.Disposed, original.state.value.phase)
        compose.onNodeWithText("باز کردن آزمایش پخش واقعی").assertDoesNotExist()
        compose.runOnIdle { available.value = true }
        awaitText("آزمایش پخش واقعی Android")
        awaitText("ویدیویی بارگذاری نشده")
        click("بازگشت")
        awaitText("باز کردن آزمایش پخش واقعی")
    }
}
