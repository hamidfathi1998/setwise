package ir.hfathi.setwise.resources

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.HtmlElementView
import kotlinx.browser.document
import org.w3c.dom.HTMLElement

/** Static, localized DOM text works before either canvas font is ready and if both fail. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun BrowserFontStatus(language: UiLanguage, failed: Boolean) {
    HtmlElementView(
        factory = { document.createElement("div") as HTMLElement },
        modifier = Modifier.fillMaxSize(),
        update = { updateBrowserFontStatus(it, language, failed) },
    )
}

internal fun updateBrowserFontStatus(element: HTMLElement, language: UiLanguage, failed: Boolean) {
    element.className = "font-status"
    element.setAttribute("role", if (failed) "alert" else "status")
    element.setAttribute("lang", language.tag)
    element.setAttribute("dir", if (language == UiLanguage.Persian) "rtl" else "ltr")
    // A persistent recovery message may need keyboard scrolling in a short viewport.
    element.tabIndex = if (failed) 0 else -1
    element.textContent = if (failed) ResourceBootstrap.fontFailure(language) else ResourceBootstrap.loading(language)
}
