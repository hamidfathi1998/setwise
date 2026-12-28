package ir.hfathi.setwise.resources

import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.LayoutDirection
import ir.hfathi.setwise.video.VideoLabApp
import kotlinx.coroutines.CompletableDeferred
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class LanguageSelectionTest {
    @Test
    fun pendingRestoreHasNoWrongLanguageFrameAndAStoredChoiceIgnoresSystemChanges() = runComposeUiTest {
        val pending = CompletableDeferred<String>()
        val store = object : LanguageStore {
            override suspend fun read() = pending.await()
            override suspend fun write(language: UiLanguage) = error("No user action")
        }
        val tags = mutableStateOf("en-US")
        val observed = mutableListOf<UiLanguage>()
        setContent {
            val scope = rememberCoroutineScope()
            VideoLabApp(appLanguage = remember { AppLanguage(scope, store) }, systemTag = tags.value,
                onLanguageChanged = { observed += it })
        }
        runOnIdle { assertTrue(observed.isEmpty()) }
        onNodeWithText("Open video lab").assertDoesNotExist()
        pending.complete("fa")
        val open = "باز کردن آزمایش ویدیو"
        waitUntil(timeoutMillis = 10_000) { onAllNodes(hasText(open)).fetchSemanticsNodes().size == 1 }
        runOnIdle { tags.value = "de-DE" }
        assertEquals(LayoutDirection.Rtl, onNodeWithText(open).fetchSemanticsNode().layoutInfo.layoutDirection)
        runOnIdle { assertEquals(setOf(UiLanguage.Persian), observed.toSet()) }
    }

    @Test
    fun systemChangesFailedWriteAndRetryKeepTheDirtyEditorAndItsSingleRequest() = runComposeUiTest {
        val tags = mutableStateOf("fa-IR")
        val writes = mutableListOf<String>()
        val requests = mutableListOf<String>()
        val store = object : LanguageStore {
            override suspend fun read() = "fa-AF" // Regional tags are not explicit choices.
            override suspend fun write(language: UiLanguage) {
                writes += language.tag
                if (writes.size == 1) error("denied")
            }
        }
        setContent {
            val scope = rememberCoroutineScope()
            VideoLabApp(appLanguage = remember { AppLanguage(scope, store) }, systemTag = tags.value) { _, _, _ ->
                // A test-only route: state and its request belong to the editor, not the locale.
                var draft by remember { mutableStateOf("") }
                LaunchedEffect(Unit) { requests += "draft-001" }
                BasicTextField(draft, onValueChange = { draft = it })
            }
        }
        val open = "باز کردن آزمایش پخش واقعی"
        waitUntil(timeoutMillis = 10_000) { onAllNodes(hasText(open)).fetchSemanticsNodes().size == 1 }
        onNodeWithText("زبان انتخابی شما خوانده نشد.", substring = true).assertIsDisplayed()
        onNodeWithText(open).performClick()
        val raw = "A تمرین ۰۱۲٫"
        onNode(hasSetTextAction()).performTextInput(raw)
        runOnIdle { tags.value = "ar-IR" }
        assertEquals(LayoutDirection.Ltr, onNodeWithText(raw).fetchSemanticsNode().layoutInfo.layoutDirection)
        onNodeWithText("Couldn’t load your language preference.", substring = true).assertIsDisplayed()
        runOnIdle { assertTrue(writes.isEmpty()) }
        onNodeWithText("Appearance: \u2068System\u2069").performClick()
        onNodeWithText("Language: \u2068English\u2069").performClick()
        onNodeWithText("زبان ذخیره نشد.", substring = true).performScrollTo().assertIsDisplayed()
        assertEquals(LayoutDirection.Rtl, onNodeWithText(raw).fetchSemanticsNode().layoutInfo.layoutDirection)
        val retry = "تلاش دوباره برای ذخیرهٔ زبان"
        onNodeWithText(retry).performScrollTo().performClick()
        onNodeWithText(retry).assertDoesNotExist()
        onNodeWithText("ظاهر: \u2068روشن\u2069").assertExists()
        onNodeWithText(raw).performScrollTo().assertIsDisplayed()
        runOnIdle {
            assertEquals(listOf("fa", "fa"), writes)
            assertEquals(listOf("draft-001"), requests)
        }
    }
}
