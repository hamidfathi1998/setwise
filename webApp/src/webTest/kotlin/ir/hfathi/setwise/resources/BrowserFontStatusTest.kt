package ir.hfathi.setwise.resources

import kotlinx.browser.document
import org.w3c.dom.HTMLElement
import kotlin.test.Test
import kotlin.test.assertEquals

class BrowserFontStatusTest {
    @Test
    fun localizedStatusBecomesAnAlertOnlyAfterBothFontsFail() {
        val element = document.createElement("div") as HTMLElement
        for (language in UiLanguage.entries) {
            updateBrowserFontStatus(element, language, failed = false)
            assertEquals(ResourceBootstrap.loading(language), element.textContent)
            assertEquals("status", element.getAttribute("role"))
            assertEquals(-1, element.tabIndex)
            assertEquals(language.tag, element.getAttribute("lang"))
            assertEquals(if (language == UiLanguage.Persian) "rtl" else "ltr", element.getAttribute("dir"))
            updateBrowserFontStatus(element, language, failed = true)
            assertEquals(ResourceBootstrap.fontFailure(language), element.textContent)
            assertEquals(language.tag, element.getAttribute("lang"))
            assertEquals(if (language == UiLanguage.Persian) "rtl" else "ltr", element.getAttribute("dir"))
            assertEquals("alert", element.getAttribute("role"))
            assertEquals(0, element.tabIndex)
        }
        assertEquals(0, element.querySelectorAll("link, script, style").length)
    }
}
