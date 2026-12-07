package ir.hfathi.setwise

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    ComposeViewport(configure = {
        // The lab bundles its English/Persian font; do not fetch fallback fonts from a CDN.
        fontFallbackUrl = null
    }) {
        App()
    }
}
