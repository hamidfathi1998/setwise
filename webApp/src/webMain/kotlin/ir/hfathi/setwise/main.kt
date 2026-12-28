package ir.hfathi.setwise

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import ir.hfathi.setwise.resources.AppLanguage
import ir.hfathi.setwise.resources.BrowserFontStatus
import ir.hfathi.setwise.resources.UiLanguage
import ir.hfathi.setwise.video.VideoLabApp
import ir.hfathi.setwise.video.WebVideoPlayerLab
import kotlinx.browser.document
import kotlinx.browser.window
import org.w3c.dom.events.Event

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    ComposeViewport(viewportContainerId = "app", configure = {
        // The lab bundles its English/Persian font; do not fetch fallback fonts from a CDN.
        fontFallbackUrl = null
    }) {
        val scope = rememberCoroutineScope()
        val preferences = remember { AppLanguage(scope, BrowserLanguageStore) }
        var systemTag by remember { mutableStateOf(window.navigator.language) }
        DisposableEffect(Unit) {
            val update: (Event) -> Unit = { systemTag = window.navigator.language }
            window.addEventListener("languagechange", update)
            onDispose { window.removeEventListener("languagechange", update) }
        }
        VideoLabApp(
            appLanguage = preferences,
            systemTag = systemTag,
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
