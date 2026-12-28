package ir.hfathi.setwise.resources

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.platform.Typeface
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.skia.Data
import org.jetbrains.skia.FontMgr
import org.jetbrains.skia.impl.use
import setwise.shared.generated.resources.Res

/** Shared by Desktop, Web and the preserved iOS scaffold, all using Skia. */
@Composable
internal actual fun rememberUiFontLoader(): suspend (BundledUiFont) -> FontFamily = remember {
    { font -> loadSkiaUiFont(font) }
}

@OptIn(ExperimentalResourceApi::class)
internal suspend fun loadSkiaUiFont(
    font: BundledUiFont,
    read: suspend (String) -> ByteArray = { Res.readBytes(it) },
): FontFamily = Data.makeFromBytes(read(font.path)).use { data ->
    val native = checkNotNull(FontMgr.default.makeFromData(data))
    FontFamily(Typeface(native))
}
