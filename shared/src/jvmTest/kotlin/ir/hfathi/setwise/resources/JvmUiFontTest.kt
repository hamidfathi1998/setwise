package ir.hfathi.setwise.resources

import kotlinx.coroutines.test.runTest
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.skia.Data
import org.jetbrains.skia.Font
import org.jetbrains.skia.FontMgr
import org.jetbrains.skia.TextLine
import setwise.shared.generated.resources.Res
import setwise.shared.generated.resources.allDrawableResources
import setwise.shared.generated.resources.allFontResources
import setwise.shared.generated.resources.allPluralStringResources
import setwise.shared.generated.resources.allStringArrayResources
import setwise.shared.generated.resources.allStringResources
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@OptIn(ExperimentalResourceApi::class)
class JvmUiFontTest {
    @Test
    fun generatedResourceInventoryMatchesThePackagedAssets() {
        assertEquals(setOf("compose_multiplatform"), Res.allDrawableResources.keys)
        assertEquals(setOf("vazirmatn", "notosansarabic"), Res.allFontResources.keys)
        assertTrue(Res.allStringResources.isEmpty())
        assertTrue(Res.allStringArrayResources.isEmpty())
        assertTrue(Res.allPluralStringResources.isEmpty())
        assertTrue(Res.getUri("files/ui-strings.json").endsWith("files/ui-strings.json"))
    }

    @Test
    fun bothPackagedFontsDecodeAndCorruptBytesAreRejectedBeforeRendering() = runTest {
        for (font in BundledUiFont.entries) {
            assertNotNull(loadSkiaUiFont(font))
            assertFailsWith<IllegalStateException> { loadSkiaUiFont(font) { byteArrayOf(0, 1, 2) } }
        }
        val requests = mutableListOf<BundledUiFont>()
        val fallback = loadUiFont { font ->
            requests += font
            loadSkiaUiFont(font) { path ->
                if (font == BundledUiFont.Preferred) byteArrayOf(0, 1, 2) else Res.readBytes(path)
            }
        }
        assertEquals(BundledUiFont.entries.toList(), requests)
        assertEquals(BundledUiFont.Fallback, fallback.source)
    }

    @Test
    fun preferredAndFallbackFontsHavePersianLatinDigitsAndContextualShapingOffline() = runTest {
        val resourceCharacters = buildString {
            append(Res.readBytes("files/ui-strings.json").decodeToString())
            append(Res.readBytes("files/api-errors.json").decodeToString())
            for (language in UiLanguage.entries) {
                append(ResourceBootstrap.loading(language)); append(ResourceBootstrap.failure(language))
                append(ResourceBootstrap.fontFailure(language))
            }
        }.filterNot { it.isWhitespace() || it == '\u200c' }.toSet()
        for (font in BundledUiFont.entries) {
            Data.makeFromBytes(Res.readBytes(font.path)).use { data ->
                assertNotNull(FontMgr.default.makeFromData(data)).use { typeface ->
                    val missing = resourceCharacters.filter { typeface.getUTF32Glyph(it.code).toInt() == 0 }
                    assertTrue(missing.isEmpty(), "${font.name}: missing bundled catalog glyphs $missing")
                    assertTrue(typeface.getStringGlyphs("SetWise فارسی گچپژ کی 0123456789 ۰۱۲۳۴۵۶۷۸۹").all { it.toInt() != 0 })
                    Font(typeface, 24f).use { native ->
                        TextLine.make("سلام", native).use { joined ->
                            assertTrue(joined.width > 0)
                            assertTrue(joined.glyphs.all { it.toInt() != 0 })
                            // Shaped joining forms/ligatures must differ from unshaped character cmap output.
                            assertFalse(joined.glyphs.sorted() == typeface.getStringGlyphs("سلام").sorted())
                        }
                        TextLine.make("می‌خواهم", native).use { zwnj ->
                            assertTrue(zwnj.width > 0)
                            assertTrue(zwnj.glyphs.all { it.toInt() != 0 })
                        }
                    }
                }
            }
        }
    }
}
