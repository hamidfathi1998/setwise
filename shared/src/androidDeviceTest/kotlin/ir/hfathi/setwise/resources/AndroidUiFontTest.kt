package ir.hfathi.setwise.resources

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.ExperimentalResourceApi
import setwise.shared.generated.resources.Res
import setwise.shared.generated.resources.allDrawableResources
import setwise.shared.generated.resources.allFontResources
import setwise.shared.generated.resources.allPluralStringResources
import setwise.shared.generated.resources.allStringArrayResources
import setwise.shared.generated.resources.allStringResources
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class AndroidUiFontTest {
    @OptIn(ExperimentalResourceApi::class)
    @Test
    fun generatedInventoryAndLocalApkAssetsAgreeOnFontsAndCatalogs() {
        val assets = InstrumentationRegistry.getInstrumentation().targetContext.assets
        fun siblingsOf(path: String): Set<String> {
            val uri = Res.getUri(path)
            assertTrue(uri.startsWith("file:///android_asset/"))
            val directory = uri.removePrefix("file:///android_asset/").substringBeforeLast('/')
            return checkNotNull(assets.list(directory)).toSet()
        }
        val fonts = setOf("vazirmatn", "notosansarabic")
        assertEquals(fonts, Res.allFontResources.keys)
        assertEquals(fonts.map { "$it.ttf" }.toSet(), siblingsOf(BundledUiFont.Preferred.path))
        assertEquals(setOf("ui-strings.json", "api-errors.json", "vazirmatn-OFL.txt", "notosansarabic-OFL.txt"),
            siblingsOf("files/ui-strings.json"))
        assertEquals(setOf("compose_multiplatform"), Res.allDrawableResources.keys)
        assertTrue(Res.allStringResources.isEmpty())
        assertTrue(Res.allStringArrayResources.isEmpty())
        assertTrue(Res.allPluralStringResources.isEmpty())
    }

    @Test
    fun bothPackagedFontsResolveDistinctTypefacesAndShapePersianOnAndroid() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val resolver = createFontFamilyResolver(context)
        val faces = BundledUiFont.entries.map { font ->
            val family = loadAndroidUiFont(context.assets, font)
            val face = resolver.resolve(family).value as Typeface
            assertNotEquals(Typeface.DEFAULT, face, font.name)
            val paint = Paint(Paint.SUBPIXEL_TEXT_FLAG).apply { typeface = face; textSize = 48f }
            for (character in "SetWiseگچپژکی0123456789۰۱۲۳۴۵۶۷۸۹") {
                assertTrue(paint.hasGlyph(character.toString()), "${font.name}: $character")
            }
            // A zero-width non-joiner keeps both pehs isolated. The joining form is narrower
            // in both bundled fonts; measuring in RTL avoids treating the run as Latin text.
            fun advance(run: String) = paint.getRunAdvance(run, 0, run.length, 0, run.length, true, run.length)
            val joined = advance("پپ")
            val separated = advance("پ\u200cپ")
            assertTrue(joined > 0 && joined < separated, "${font.name}: $joined vs $separated")
            assertEquals(2 * advance("پ"), separated, 0.1f, font.name)
            face
        }
        assertEquals(BundledUiFont.entries.size, faces.distinct().size)
    }

    @Test
    fun preferredFontFailureUsesTheRealOfflineFallback() = runBlocking {
        val assets = InstrumentationRegistry.getInstrumentation().targetContext.assets
        val result = loadUiFont {
            if (it == BundledUiFont.Preferred) throw IllegalStateException("synthetic missing font")
            loadAndroidUiFont(assets, it)
        }
        assertEquals(BundledUiFont.Fallback, result.source)
    }

    @OptIn(ExperimentalResourceApi::class)
    @Test
    fun unreadableFontBytesCannotMasqueradeAsABundledTypeface() = runBlocking {
        val assets = InstrumentationRegistry.getInstrumentation().targetContext.assets
        assertFailsWith<IllegalStateException> { decodeAndroidUiFont(assets, "https://example.test/font.ttf") }
        // An existing non-font asset exercises native decode failure, not a missing file.
        val invalid = Res.getUri("files/ui-strings.json")
        assets.open(invalid.removePrefix("file:///android_asset/")).use { assertTrue(it.read() >= 0) }
        val fallback = loadUiFont { font ->
            if (font == BundledUiFont.Preferred) decodeAndroidUiFont(assets, invalid)
            else loadAndroidUiFont(assets, font)
        }
        assertEquals(BundledUiFont.Fallback, fallback.source)
        val system = loadUiFont { decodeAndroidUiFont(assets, invalid) }
        assertNull(system.source)
        assertSame(FontFamily.SansSerif, system.family)
    }
}
