package ir.hfathi.setwise

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.runtime.remember
import ir.hfathi.setwise.video.DesktopVideoPlayerLab
import ir.hfathi.setwise.video.DesktopVideoPlayerOwner
import ir.hfathi.setwise.video.JavaFxVideoRuntime
import ir.hfathi.setwise.video.VideoLabApp

fun main() = application {
    val playerOwner = remember { DesktopVideoPlayerOwner() }
    Window(
        onCloseRequest = {
            playerOwner.dispose()
            JavaFxVideoRuntime.shutdown()
            exitApplication()
        },
        title = "SetWise",
    ) {
        VideoLabApp { labels, colors, onBack -> DesktopVideoPlayerLab(playerOwner, labels, colors, onBack) }
    }
}
