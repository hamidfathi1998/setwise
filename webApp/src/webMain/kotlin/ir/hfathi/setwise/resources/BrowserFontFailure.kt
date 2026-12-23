package ir.hfathi.setwise.resources

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.HtmlElementView
import kotlinx.browser.document
import org.w3c.dom.HTMLElement

/** Native browser text remains readable if neither bundled canvas font can be decoded. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun BrowserFontFailure(language: UiLanguage) {
    HtmlElementView(
        factory = { document.createElement("div") as HTMLElement },
        modifier = Modifier.fillMaxWidth().height(160.dp),
        update = { updateBrowserFontFailure(it, language) },
    )
}

internal fun updateBrowserFontFailure(element: HTMLElement, language: UiLanguage) {
    element.setAttribute("role", "alert")
    element.setAttribute("lang", language.tag)
    element.setAttribute("dir", if (language == UiLanguage.Persian) "rtl" else "ltr")
    element.textContent = ResourceBootstrap.fontFailure(language)
    element.style.apply {
        fontFamily = "system-ui, sans-serif"
        fontSize = "1rem"
        lineHeight = "1.6"
        color = "CanvasText"
        backgroundColor = "Canvas"
        setProperty("color-scheme", "light dark")
        padding = "16px"
        boxSizing = "border-box"
        setProperty("overflow", "auto")
    }
}
