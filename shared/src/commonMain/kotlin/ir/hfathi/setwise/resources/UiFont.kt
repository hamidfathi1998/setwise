package ir.hfathi.setwise.resources

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontFamily
import kotlinx.coroutines.CancellationException

enum class BundledUiFont(val path: String) {
    Preferred("font/vazirmatn.ttf"),
    Fallback("font/notosansarabic.ttf"),
}

/** A null source means both packaged fonts failed and only the platform default remains. */
data class UiFont(val family: FontFamily, val source: BundledUiFont?)

/** Read AND decode before publishing a font; a failed preferred font never crashes composition. */
suspend fun loadUiFont(load: suspend (BundledUiFont) -> FontFamily): UiFont {
    for (font in BundledUiFont.entries) {
        try {
            return UiFont(load(font), font)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Do not retain/log paths, exception details or a corrupt native typeface.
        }
    }
    return UiFont(FontFamily.SansSerif, null)
}

@Composable
internal expect fun rememberUiFontLoader(): suspend (BundledUiFont) -> FontFamily
