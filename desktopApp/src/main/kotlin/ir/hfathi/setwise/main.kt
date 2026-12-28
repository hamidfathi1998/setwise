package ir.hfathi.setwise

import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import ir.hfathi.setwise.resources.AppLanguage
import ir.hfathi.setwise.video.DesktopVideoPlayerLab
import ir.hfathi.setwise.video.DesktopVideoPlayerOwner
import ir.hfathi.setwise.video.JavaFxVideoRuntime
import ir.hfathi.setwise.video.VideoLabApp
import java.util.Locale

fun main() = application {
    val playerOwner = remember { DesktopVideoPlayerOwner() }
    val scope = rememberCoroutineScope()
    val preferences = remember { AppLanguage(scope, DesktopLanguageStore()) }
    Window(
        onCloseRequest = {
            playerOwner.dispose()
            JavaFxVideoRuntime.shutdown()
            exitApplication()
        },
        title = "SetWise",
    ) {
        val systemTag = remember(LocalWindowInfo.current.isWindowFocused) {
            Locale.getDefault(Locale.Category.DISPLAY).toLanguageTag()
        }
        VideoLabApp(appLanguage = preferences, systemTag = systemTag) { labels, colors, onBack ->
            DesktopVideoPlayerLab(playerOwner, labels, colors, onBack)
        }
    }
}
