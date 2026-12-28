package ir.hfathi.setwise

import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import ir.hfathi.setwise.video.AndroidVideoPlayerLab
import ir.hfathi.setwise.video.VideoLabApp

class MainActivity : ComponentActivity() {
    private val languageOwner by viewModels<LanguageViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // AndroidX retains the first detector for configuration changes on this window.
        // Read the latest lab theme, including an explicit override of the OS appearance.
        var dark = false
        val status = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
        // Three-button taskbars can keep the OS icon tint even when the app overrides it.
        // Give those buttons a matching opaque surface instead of tinting the lab beneath.
        val nightMode = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        val navigation = if (nightMode == Configuration.UI_MODE_NIGHT_YES) {
            SystemBarStyle.dark(Color.BLACK)
        } else {
            SystemBarStyle.light(Color.WHITE, Color.BLACK)
        }
        setContent {
            VideoLabApp(appLanguage = languageOwner.language, onDarkThemeChanged = { resolvedDark ->
                dark = resolvedDark
                enableEdgeToEdge(statusBarStyle = status, navigationBarStyle = navigation)
            }) { labels, colors, onBack -> AndroidVideoPlayerLab(labels, colors, onBack) }
        }
    }
}

@Preview
@Composable
fun AppAndroidPreview() {
    App()
}
