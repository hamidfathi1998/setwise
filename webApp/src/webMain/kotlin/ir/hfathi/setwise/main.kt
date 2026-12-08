package ir.hfathi.setwise

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import ir.hfathi.setwise.video.WebVideoPlayerLab
import ir.hfathi.setwise.video.VideoLabApp

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    ComposeViewport(configure = {
        // The lab bundles its English/Persian font; do not fetch fallback fonts from a CDN.
        fontFallbackUrl = null
    }) {
        VideoLabApp { labels, colors, onBack -> WebVideoPlayerLab(labels, colors, onBack) }
    }
}
