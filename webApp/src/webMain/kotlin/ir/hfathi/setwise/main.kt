package ir.hfathi.setwise

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import ir.hfathi.setwise.resources.BrowserFontStatus
import ir.hfathi.setwise.resources.UiLanguage
import ir.hfathi.setwise.video.VideoLabApp
import ir.hfathi.setwise.video.WebVideoPlayerLab
import kotlinx.browser.document

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    ComposeViewport(viewportContainerId = "app", configure = {
        // The lab bundles its English/Persian font; do not fetch fallback fonts from a CDN.
        fontFallbackUrl = null
    }) {
        VideoLabApp(
            fontStatus = { language, failed -> BrowserFontStatus(language, failed) },
            onLanguageChanged = { language ->
                document.documentElement?.apply {
                    setAttribute("lang", language.tag)
                    setAttribute("dir", if (language == UiLanguage.Persian) "rtl" else "ltr")
                }
            },
        ) { labels, colors, onBack -> WebVideoPlayerLab(labels, colors, onBack) }
    }
}
