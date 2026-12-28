package ir.hfathi.setwise.resources

import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalProvidableLocaleList
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.text.intl.LocaleList
import ir.hfathi.setwise.App
import ir.hfathi.setwise.video.VideoLabApp
import ir.hfathi.setwise.video.VideoPhase
import ir.hfathi.setwise.video.VideoPlayerColors
import ir.hfathi.setwise.video.VideoPlayerLabels
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Executes the real shared controls and resource effects in the Desktop Compose renderer. */
@OptIn(ExperimentalTestApi::class)
class VideoLabResourcesTest {
    private fun catalog(): UiCatalog = runBlocking { checkNotNull(loadBundledCatalog()) }

    @Test
    fun tabShowsAContrastingFocusBoundaryOnLocalizedControlsInBothThemes() {
        val catalog = catalog()
        val english = VideoPlayerLabels(catalog, UiLanguage.English)
        val persian = VideoPlayerLabels(catalog, UiLanguage.Persian)
        runComposeUiTest {
            setContent { VideoLabApp(initialLanguage = UiLanguage.English, loadCatalog = { catalog }) }
            waitUntil(timeoutMillis = 10_000) { onAllNodes(hasText(english.open)).fetchSemanticsNodes().size == 1 }
            for (labels in listOf(english, persian)) {
                onNodeWithText(labels.appearanceChoice(labels.system)).performClick()
                val language = onNodeWithText(labels.languageChoice)
                for (theme in listOf(labels.light, labels.dark)) {
                    val appearance = onNodeWithText(labels.appearanceChoice(theme))
                    language.requestFocus().assertIsFocused()
                    val before = appearance.assertIsNotFocused().captureToImage().toPixelMap()
                    language.performKeyInput { pressKey(Key.Tab) }
                    language.assertIsNotFocused()
                    val focused = appearance.assertIsFocused().captureToImage().toPixelMap()
                    assertFocusBoundary(before, focused)
                    appearance.performKeyInput { pressKey(Key.Enter) }
                }
                onNodeWithText(labels.appearanceChoice(labels.system)).assertIsDisplayed()
                if (labels === english) language.performClick()
            }
        }
    }

    private fun assertFocusBoundary(before: PixelMap, focused: PixelMap) {
        assertEquals(before.width, focused.width)
        assertEquals(before.height, focused.height)
        // Compare the same pixels on both edges, away from the label and rounded corners.
        val middle = before.width / 3 until 2 * before.width / 3
        for (edge in listOf(0 until before.height / 4, 3 * before.height / 4 until before.height)) {
            val contrastingRows = edge.count { y ->
                middle.all { x ->
                    val a = before[x, y].luminance() + 0.05f
                    val b = focused[x, y].luminance() + 0.05f
                    maxOf(a, b) / minOf(a, b) >= 3f
                }
            }
            assertTrue(contrastingRows >= 2, "Only $contrastingRows rows on edge $edge reached 3:1 focus contrast")
        }
    }

    @Test
    fun languageAndAppearanceChangesKeepTheActivePlayerRoutePhaseAndPosition() {
        val catalog = catalog()
        val english = VideoPlayerLabels(catalog, UiLanguage.English)
        val persian = VideoPlayerLabels(catalog, UiLanguage.Persian)
        var catalogReads = 0
        runComposeUiTest {
            setContent {
                VideoLabApp(initialLanguage = UiLanguage.English, loadCatalog = { catalogReads++; catalog })
            }
            waitUntil(timeoutMillis = 10_000) { onAllNodes(hasText(english.open)).fetchSemanticsNodes().size == 1 }
            onNodeWithText(english.open).performClick()
            onNodeWithText(english.prepare).performScrollTo().performClick()
            onNodeWithText(english.ready).performScrollTo().performClick()
            onNodeWithText(english.play).performScrollTo().performClick()
            onNodeWithText(english.advance).performScrollTo().performClick()
            onNodeWithText(english.position(5_000, 10_000)).assertExists()
            for (labels in listOf(english, persian)) {
                if (labels === persian) onNodeWithText(english.languageChoice).performScrollTo().performClick()
                // Start at System; cover Light, Dark and System without leaving the active route.
                for (name in listOf(labels.system, labels.light, labels.dark)) {
                    onNodeWithText(labels.appearanceChoice(name)).performScrollTo().performClick()
                    onNodeWithText(labels.position(5_000, 10_000)).assertExists()
                    onNodeWithText(labels.phases.getValue(ir.hfathi.setwise.video.VideoPhase.Playing)).assertExists()
                }
            }
            onNodeWithText(persian.languageChoice).performScrollTo().performClick()
            onNodeWithText(english.position(5_000, 10_000)).assertExists()
            onNodeWithText(english.phases.getValue(ir.hfathi.setwise.video.VideoPhase.Playing)).assertExists()
            onNodeWithText(english.languageChoice).performScrollTo().performClick()
            onNodeWithText(persian.advance).performScrollTo().performClick()
            onNodeWithText(persian.position(10_000, 10_000)).assertExists()
            onNodeWithText(persian.back).performScrollTo().performClick()
            onNodeWithText(persian.open).performScrollTo().performClick()
            onNodeWithText(persian.position(0, 0)).assertExists()
            runOnIdle { assertEquals(1, catalogReads) }
        }
    }

    @Test
    fun loadingAndInvalidResourcesShowOnlyTheSelectedLanguageBootstrapSurface() {
        for (language in UiLanguage.entries) {
            val pending = CompletableDeferred<UiCatalog?>()
            runComposeUiTest {
                setContent { VideoLabApp(initialLanguage = language, loadCatalog = { pending.await() }) }
                waitUntil(timeoutMillis = 10_000) { onAllNodes(hasText(ResourceBootstrap.loading(language))).fetchSemanticsNodes().size == 1 }
                onNodeWithText(ResourceBootstrap.loading(language)).assertIsDisplayed()
                runOnIdle { pending.complete(null) }
                waitForIdle()
                onNodeWithText(ResourceBootstrap.failure(language)).assertIsDisplayed()
                onNodeWithText(ResourceBootstrap.loading(language)).assertDoesNotExist()
                onNodeWithText(catalog().text(UiText.VideoOpen, language)).assertDoesNotExist()
            }
        }
    }

    @Test
    fun aFailedPreferredFontUsesTheActualBundledFallbackAndKeepsControlsUsable() {
        val catalog = catalog()
        val english = VideoPlayerLabels(catalog, UiLanguage.English)
        val persian = VideoPlayerLabels(catalog, UiLanguage.Persian)
        val requests = mutableListOf<BundledUiFont>()
        runComposeUiTest {
            setContent {
                VideoLabApp(initialLanguage = UiLanguage.English, loadCatalog = { catalog }, loadFont = { font ->
                    requests += font
                    if (font == BundledUiFont.Preferred) throw IllegalStateException("synthetic missing font")
                    loadSkiaUiFont(font)
                })
            }
            waitUntil(timeoutMillis = 10_000) { onAllNodes(hasText(english.open)).fetchSemanticsNodes().size == 1 }
            onNodeWithText(english.text(UiText.FontFallbackNotice)).assertIsDisplayed()
            onNodeWithText(english.languageChoice).performClick()
            onNodeWithText(persian.text(UiText.FontFallbackNotice)).assertIsDisplayed()
            onNodeWithText(persian.open).performScrollTo().performClick()
            onNodeWithText(persian.prepare).performScrollTo().performClick()
            onNodeWithText(persian.ready).performScrollTo().performClick()
            onNodeWithText(persian.play).performScrollTo().performClick()
            onNodeWithText(persian.advance).performScrollTo().performClick()
            onNodeWithText(persian.position(5_000, 10_000)).assertExists()
            runOnIdle { assertEquals(BundledUiFont.entries.toList(), requests) }
        }
    }

    @Test
    fun pendingFontHasLocalizedLoadingSemanticsAndTwoFailuresUseThePlatformDefault() {
        val catalog = catalog()
        for (language in UiLanguage.entries) {
            val pending = CompletableDeferred<Unit>()
            val requests = mutableListOf<BundledUiFont>()
            val labels = VideoPlayerLabels(catalog, language)
            runComposeUiTest {
                setContent {
                    VideoLabApp(initialLanguage = language, loadCatalog = { catalog }, loadFont = { font ->
                        requests += font
                        pending.await()
                        throw IllegalStateException("synthetic missing fonts")
                    })
                }
                onNodeWithContentDescription(ResourceBootstrap.loading(language)).assertIsDisplayed()
                onNodeWithText(labels.open).assertDoesNotExist()
                runOnIdle { pending.complete(Unit) }
                waitUntil(timeoutMillis = 10_000) { onAllNodes(hasText(labels.open)).fetchSemanticsNodes().size == 1 }
                onNodeWithText(labels.text(UiText.FontFallbackNotice)).assertIsDisplayed()
                onNodeWithText(labels.open).performScrollTo().performClick()
                onNodeWithText(labels.prepare).performScrollTo().performClick()
                onNodeWithText(labels.ready).performScrollTo().performClick()
                onNodeWithText(labels.position(0, 10_000)).assertExists()
                runOnIdle { assertEquals(BundledUiFont.entries.toList(), requests) }
            }
        }
    }

    @Test
    fun platformSlotReceivesNewLabelsWithoutDisposingItsOwnerOnPreferenceChanges() {
        val catalog = catalog()
        val english = VideoPlayerLabels(catalog, UiLanguage.English)
        val persian = VideoPlayerLabels(catalog, UiLanguage.Persian)
        var owners = 0
        var disposals = 0
        val languages = mutableListOf<UiLanguage>()
        val darkThemes = mutableListOf<Boolean>()
        runComposeUiTest {
            setContent {
                VideoLabApp(initialLanguage = UiLanguage.English, loadCatalog = { catalog },
                    onLanguageChanged = { languages += it }, onDarkThemeChanged = { darkThemes += it }) { labels, _, back ->
                    DisposableEffect(Unit) { owners++; onDispose { disposals++ } }
                    Text(labels.title)
                    Button(onClick = back) { Text(labels.back) }
                }
            }
            waitUntil(timeoutMillis = 10_000) { onAllNodes(hasText(english.platformOpen)).fetchSemanticsNodes().size == 1 }
            onNodeWithText(english.platformOpen).performScrollTo().performClick()
            onNodeWithText(english.title).assertIsDisplayed()
            onNodeWithText(english.languageChoice).performScrollTo().performClick()
            onNodeWithText(persian.title).assertIsDisplayed()
            onNodeWithText(persian.appearanceChoice(persian.system)).performScrollTo().performClick()
            onNodeWithText(persian.title).assertIsDisplayed()
            runOnIdle { assertEquals(false, darkThemes.last()) }
            onNodeWithText(persian.appearanceChoice(persian.light)).performScrollTo().performClick()
            onNodeWithText(persian.appearanceChoice(persian.dark)).assertIsDisplayed()
            runOnIdle {
                assertEquals(listOf(false, true), darkThemes.takeLast(2))
                assertEquals(1, owners)
                assertEquals(0, disposals)
                assertEquals(UiLanguage.Persian, languages.last())
            }
            onNodeWithText(persian.back).performScrollTo().performClick()
            onNodeWithText(persian.platformOpen).assertIsDisplayed()
            runOnIdle { assertEquals(1, disposals) }
        }
    }

    @Test
    fun providedLocaleAndExplicitInitialLanguageDoNotOverrideAnActiveLabChoice() {
        val catalog = catalog()
        val cases = listOf(
            Triple("fa-IR", null, UiLanguage.Persian),
            Triple("fa-AF", null, UiLanguage.Persian),
            Triple("en-US", null, UiLanguage.English),
            Triple("de-DE", null, UiLanguage.English),
            Triple("fa-IR", UiLanguage.English, UiLanguage.English),
            Triple("en-US", UiLanguage.Persian, UiLanguage.Persian),
        )
        for ((localeTag, initialLanguage, expected) in cases) {
            val locales = mutableStateOf(LocaleList(Locale(localeTag)))
            val initial = mutableStateOf(initialLanguage)
            val labels = VideoPlayerLabels(catalog, expected)
            val selected = if (expected == UiLanguage.English) UiLanguage.Persian else UiLanguage.English
            val selectedLabels = VideoPlayerLabels(catalog, selected)
            val selections = mutableListOf<UiLanguage>()
            val fonts = mutableListOf<BundledUiFont>()
            var catalogReads = 0
            runComposeUiTest {
                setContent {
                    CompositionLocalProvider(LocalProvidableLocaleList provides locales.value) {
                        VideoLabApp(initialLanguage = initial.value,
                            loadCatalog = { catalogReads++; catalog },
                            loadFont = { fonts += it; loadSkiaUiFont(it) },
                            onLanguageChanged = { selections += it })
                    }
                }
                waitUntil(timeoutMillis = 10_000) { onAllNodes(hasText(labels.open)).fetchSemanticsNodes().size == 1 }
                onNodeWithText(labels.languageChoice).assertIsDisplayed()
                onNodeWithText(selectedLabels.languageChoice).assertDoesNotExist()
                onNodeWithText(labels.open).performClick()
                onNodeWithText(labels.prepare).performScrollTo().performClick()
                onNodeWithText(labels.ready).performScrollTo().performClick()
                onNodeWithText(labels.play).performScrollTo().performClick()
                onNodeWithText(labels.advance).performScrollTo().performClick()
                onNodeWithText(labels.languageChoice).performScrollTo().performClick()
                onNodeWithText(selectedLabels.phases.getValue(VideoPhase.Playing)).assertExists()
                onNodeWithText(selectedLabels.position(5_000, 10_000)).assertExists()
                runOnIdle {
                    // These are initialization inputs, not a production preference controller.
                    locales.value = LocaleList(Locale(if (selected == UiLanguage.Persian) "en-US" else "fa-IR"))
                    initial.value = expected
                }
                onNodeWithText(selectedLabels.languageChoice).assertExists()
                onNodeWithText(selectedLabels.phases.getValue(VideoPhase.Playing)).assertExists()
                onNodeWithText(selectedLabels.position(5_000, 10_000)).assertExists()
                onNodeWithText(labels.languageChoice).assertDoesNotExist()
                runOnIdle {
                    assertEquals(expected, selections.first())
                    assertEquals(selected, selections.last())
                    assertEquals(1, catalogReads)
                    assertEquals(listOf(BundledUiFont.Preferred), fonts)
                }
            }
        }
    }

    @Test
    fun removingAndRestoringThePlatformSlotKeepsPreferencesAndReleasesEachOwner() {
        val catalog = catalog()
        val english = VideoPlayerLabels(catalog, UiLanguage.English)
        val persian = VideoPlayerLabels(catalog, UiLanguage.Persian)
        val available = mutableStateOf(true)
        var owners = 0
        var disposals = 0
        var catalogReads = 0
        val fonts = mutableListOf<BundledUiFont>()
        val platform: @Composable (VideoPlayerLabels, VideoPlayerColors, () -> Unit) -> Unit = { labels, _, back ->
            DisposableEffect(Unit) { owners++; onDispose { disposals++ } }
            Text(labels.title)
            Button(onClick = back) { Text(labels.back) }
        }
        runComposeUiTest {
            setContent {
                VideoLabApp(initialLanguage = UiLanguage.English,
                    loadCatalog = { catalogReads++; catalog },
                    loadFont = { fonts += it; loadSkiaUiFont(it) },
                    platformLab = if (available.value) platform else null)
            }
            waitUntil(timeoutMillis = 10_000) { onAllNodes(hasText(english.platformOpen)).fetchSemanticsNodes().size == 1 }
            onNodeWithText(english.platformOpen).performClick()
            onNodeWithText(english.languageChoice).performScrollTo().performClick()
            onNodeWithText(persian.appearanceChoice(persian.system)).performScrollTo().performClick()
            onNodeWithText(persian.title).assertIsDisplayed()
            runOnIdle { assertEquals(1, owners); assertEquals(0, disposals); available.value = false }
            onNodeWithText(persian.open).assertIsDisplayed()
            onNodeWithText(persian.platformOpen).assertDoesNotExist()
            onNodeWithText(persian.title).assertDoesNotExist()
            onNodeWithText(persian.appearanceChoice(persian.light)).assertIsDisplayed()
            runOnIdle { assertEquals(1, disposals); available.value = true }
            onNodeWithText(persian.title).assertIsDisplayed()
            onNodeWithText(persian.open).assertDoesNotExist()
            onNodeWithText(persian.appearanceChoice(persian.light)).assertIsDisplayed()
            runOnIdle { assertEquals(2, owners); assertEquals(1, disposals) }
            onNodeWithText(persian.back).performScrollTo().performClick()
            onNodeWithText(persian.platformOpen).assertIsDisplayed()
            runOnIdle {
                assertEquals(2, disposals)
                assertEquals(1, catalogReads)
                assertEquals(listOf(BundledUiFont.Preferred), fonts)
            }
        }
        assertEquals(2, disposals)
    }

    @Test
    fun sharedAppEntrypointLoadsTheBundledResources() {
        val catalog = catalog()
        val english = VideoPlayerLabels(catalog, UiLanguage.English)
        val persian = VideoPlayerLabels(catalog, UiLanguage.Persian)
        runComposeUiTest {
            setContent { App() }
            waitUntil(timeoutMillis = 10_000) {
                onAllNodes(hasText(english.open)).fetchSemanticsNodes().isNotEmpty() ||
                    onAllNodes(hasText(persian.open)).fetchSemanticsNodes().isNotEmpty()
            }
            if (onAllNodes(hasText(english.open)).fetchSemanticsNodes().isNotEmpty()) {
                onNodeWithText(english.open).assertIsDisplayed()
            } else {
                onNodeWithText(persian.open).assertIsDisplayed()
            }
        }
    }

    @Test
    fun aPlatformFontFailureSurfaceReplacesUnreadableControlsOnlyAfterBothFontsFail() {
        for (language in UiLanguage.entries) runComposeUiTest {
            val pending = CompletableDeferred<Unit>()
            setContent {
                VideoLabApp(initialLanguage = language, loadFont = { pending.await(); error("missing font") },
                    fontStatus = { selected, failed ->
                        Text(if (failed) ResourceBootstrap.fontFailure(selected) else ResourceBootstrap.loading(selected))
                    })
            }
            onNodeWithText(ResourceBootstrap.loading(language)).assertIsDisplayed()
            onNodeWithText(ResourceBootstrap.fontFailure(language)).assertDoesNotExist()
            runOnIdle { pending.complete(Unit) }
            waitUntil(timeoutMillis = 10_000) {
                onAllNodes(hasText(ResourceBootstrap.fontFailure(language))).fetchSemanticsNodes().size == 1
            }
            onNodeWithText(ResourceBootstrap.loading(language)).assertDoesNotExist()
            onNodeWithText(ResourceBootstrap.fontFailure(language)).assertIsDisplayed()
            onNodeWithText(catalog().text(UiText.VideoOpen, language)).assertDoesNotExist()
        }
    }
}
