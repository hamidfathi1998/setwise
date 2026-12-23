package ir.hfathi.setwise.resources

import androidx.compose.ui.text.font.FontFamily
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertSame

class UiFontTest {
    @Test
    fun aValidPreferredFontDoesNotReadTheFallback() = runTest {
        val requests = mutableListOf<BundledUiFont>()
        val loaded = loadUiFont { requests += it; FontFamily.Serif }
        assertEquals(listOf(BundledUiFont.Preferred), requests)
        assertSame(FontFamily.Serif, loaded.family)
        assertEquals(BundledUiFont.Preferred, loaded.source)
        assertEquals("font/vazirmatn.ttf", BundledUiFont.Preferred.path)
        assertEquals("font/notosansarabic.ttf", BundledUiFont.Fallback.path)
    }

    @Test
    fun readOrDecodeFailureUsesTheBundledFallbackBeforeTheSystemFont() = runTest {
        val requests = mutableListOf<BundledUiFont>()
        val fallback = loadUiFont {
            requests += it
            if (it == BundledUiFont.Preferred) throw IllegalArgumentException("synthetic decoder failure")
            FontFamily.Monospace
        }
        assertEquals(BundledUiFont.entries.toList(), requests)
        assertSame(FontFamily.Monospace, fallback.family)
        assertEquals(BundledUiFont.Fallback, fallback.source)
        val system = loadUiFont { throw IllegalStateException("synthetic reader failure") }
        assertSame(FontFamily.SansSerif, system.family)
        assertNull(system.source)
    }

    @Test
    fun cancellationAndFatalErrorsNeverBecomeSilentFontFallbacks() = runTest {
        val cancelled = CancellationException("cancelled")
        val fatal = object : Error("fatal") {}
        for (source in BundledUiFont.entries) {
            assertSame(cancelled, assertFailsWith<CancellationException> {
                loadUiFont { if (it == source) throw cancelled else throw IllegalStateException() }
            })
            assertSame(fatal, assertFailsWith<Error> {
                loadUiFont { if (it == source) throw fatal else throw IllegalStateException() }
            })
        }
    }

    @Test
    fun materialTypographyAppliesTheChosenFontToEveryNormalAndEmphasizedStyle() {
        val family = FontFamily.Monospace
        for (language in UiLanguage.entries) with(uiTypography(family, language)) {
            val styles = listOf(displayLarge, displayMedium, displaySmall, headlineLarge, headlineMedium, headlineSmall,
                titleLarge, titleMedium, titleSmall, bodyLarge, bodyMedium, bodySmall, labelLarge, labelMedium, labelSmall,
                displayLargeEmphasized, displayMediumEmphasized, displaySmallEmphasized,
                headlineLargeEmphasized, headlineMediumEmphasized, headlineSmallEmphasized,
                titleLargeEmphasized, titleMediumEmphasized, titleSmallEmphasized,
                bodyLargeEmphasized, bodyMediumEmphasized, bodySmallEmphasized,
                labelLargeEmphasized, labelMediumEmphasized, labelSmallEmphasized)
            assertEquals(30, styles.size)
            for (style in styles) {
                assertSame(family, style.fontFamily)
                assertEquals(language.tag, style.localeList?.first()?.language)
            }
        }
    }
}
