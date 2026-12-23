package ir.hfathi.setwise.resources

import kotlinx.browser.document
import org.w3c.dom.HTMLElement
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BrowserFontFailureTest {
    @Test
    fun nativeFailureTextDirectionAndLanguageUpdateWithoutAFontOrCatalogReader() {
        val element = document.createElement("div") as HTMLElement
        for (language in UiLanguage.entries) {
            updateBrowserFontFailure(element, language)
            assertEquals(ResourceBootstrap.fontFailure(language), element.textContent)
            assertEquals(language.tag, element.getAttribute("lang"))
            assertEquals(if (language == UiLanguage.Persian) "rtl" else "ltr", element.getAttribute("dir"))
            assertEquals("alert", element.getAttribute("role"))
            assertTrue(element.style.fontFamily.contains("system-ui"))
            assertEquals("auto", element.style.getPropertyValue("overflow"))
        }
        assertEquals(0, element.querySelectorAll("link, script, style").length)
    }
}
