package ir.hfathi.setwise.resources

import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class AndroidUiFontTest {
    @Test
    fun bothPackagedFontsDecodeWithTheRealAssetManager() = runBlocking {
        val assets = InstrumentationRegistry.getInstrumentation().targetContext.assets
        for (font in BundledUiFont.entries) assertNotNull(loadAndroidUiFont(assets, font))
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
}
