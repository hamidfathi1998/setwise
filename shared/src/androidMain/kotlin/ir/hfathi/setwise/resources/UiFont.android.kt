package ir.hfathi.setwise.resources

import android.content.res.AssetManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.Typeface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.ExperimentalResourceApi
import setwise.shared.generated.resources.Res

@Composable
internal actual fun rememberUiFontLoader(): suspend (BundledUiFont) -> FontFamily {
    val assets = LocalContext.current.applicationContext.assets
    return remember(assets) { { font -> loadAndroidUiFont(assets, font) } }
}

/** AssetManager decoding works on minSdk 24 without temporary files or API-26-only builders. */
@OptIn(ExperimentalResourceApi::class)
internal suspend fun loadAndroidUiFont(assets: AssetManager, font: BundledUiFont): FontFamily =
    withContext(Dispatchers.IO) {
        val uri = Res.getUri(font.path)
        val prefix = "file:///android_asset/"
        check(uri.startsWith(prefix))
        FontFamily(Typeface(android.graphics.Typeface.createFromAsset(assets, uri.removePrefix(prefix))))
    }
