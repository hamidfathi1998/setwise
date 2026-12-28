package ir.hfathi.setwise.video

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.awt.ComposeWindow
import ir.hfathi.setwise.resources.UiLanguage
import java.awt.GraphicsEnvironment
import javax.accessibility.Accessible
import javax.accessibility.AccessibleContext
import javax.accessibility.AccessibleRole
import javax.accessibility.AccessibleState
import javax.swing.JComponent
import javax.swing.JPanel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.swing.Swing
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Uses the real Swing accessibility tree. Only the decoder and its preparation deadline are doubled. */
class DesktopAccessibilityTest {
    private fun tree(root: Accessible): List<AccessibleContext> = buildList {
        fun visit(node: Accessible?) {
            val context = node?.accessibleContext ?: return
            add(context)
            for (index in 0 until context.accessibleChildrenCount) visit(context.getAccessibleChild(index))
        }
        visit(root)
    }

    private suspend fun ComposeWindow.await(
        name: String,
        matches: (AccessibleContext) -> Boolean = { true },
    ): AccessibleContext {
        fun find() = tree(this).singleOrNull { it.accessibleName == name && matches(it) }
        return withTimeoutOrNull(15_000) {
            var node = find()
            while (node == null) {
                delay(16) // Let Compose and Swing publish their next accessibility updates.
                node = find()
            }
            node
        } ?: error("No unique accessible node for $name: ${tree(this).mapNotNull { it.accessibleName }}")
    }

    private suspend fun ComposeWindow.activate(name: String) {
        val button = await(name) {
            it.accessibleRole == AccessibleRole.PUSH_BUTTON && it.accessibleStateSet.contains(AccessibleState.ENABLED)
        }
        assertTrue(button.accessibleAction.doAccessibleAction(0))
    }

    private class Surface(override val component: JComponent) : DesktopVideoEngine {
        override var listener: DesktopVideoEngine.Listener? = null
        val seeks = mutableListOf<Long>()
        var releases = 0
        override fun prepare(url: String) {
            assertEquals(DesktopVideoSample.URL, url)
            checkNotNull(listener).onReady(10_000)
        }
        override fun play() = error("No autoplay")
        override fun pause() = error("Already paused")
        override fun seekTo(positionMs: Long) { seeks += positionMs }
        override fun release() { releases++ }

        val owner = DesktopVideoPlayerOwner {
            DesktopVideoPlayer({ this }, object : PreparationDeadline {
                override fun start(action: () -> Unit) = Unit
                override fun cancel() = Unit
            })
        }
    }

    @Test(timeout = 90_000)
    fun accessibleActionsPreserveTheSurfaceAndLocalizeBothKindsOfSwingPanel() = runBlocking(Dispatchers.Swing) {
        check(!GraphicsEnvironment.isHeadless()) { "Desktop accessibility requires a display" }
        val first = Surface(JPanel())
        // Like JFXPanel, a native host can have no Swing accessibility context of its own.
        val replacement = Surface(object : JComponent() {})
        assertNull(replacement.component.accessibleContext)
        val owner = mutableStateOf(first.owner)
        val window = ComposeWindow()
        try {
            window.setSize(1000, 900)
            window.setContent {
                VideoLabApp(initialLanguage = UiLanguage.English) { labels, colors, back ->
                    DesktopVideoPlayerLab(owner.value, labels, colors, back)
                }
            }
            window.isVisible = true
            val english = "Sintel sample video; unmirrored picture"
            val persian = "ویدیوی نمونهٔ Sintel؛ تصویر بدون آینه‌سازی"
            window.activate("Open real playback lab")
            window.await("Seek to midpoint") {
                it.accessibleRole == AccessibleRole.PUSH_BUTTON && !it.accessibleStateSet.contains(AccessibleState.ENABLED)
            }
            window.activate("Load HTTPS sample")
            window.await(english) {
                it.accessibleRole == AccessibleRole.GROUP_BOX && first.component.isShowing &&
                    first.component.accessibleContext.accessibleName == english
            }
            window.activate("Seek to midpoint")
            window.await("\u20665000\u2069 / \u206610000\u2069 ms")
            window.activate("Language: \u2068English\u2069")
            window.activate("ظاهر: \u2068سیستم\u2069")
            window.await("ظاهر: \u2068روشن\u2069")
            window.await(persian) {
                it.accessibleRole == AccessibleRole.GROUP_BOX && first.component.isShowing &&
                    first.component.accessibleContext.accessibleName == persian
            }
            window.await("\u2066۵۰۰۰\u2069 / \u2066۱۰۰۰۰\u2069 میلی‌ثانیه")
            window.activate("رفتن به پایان")
            window.await("پایان‌یافته")
            assertEquals(listOf(5_000L, 10_000L), first.seeks)
            assertEquals(0, first.releases)
            assertTrue(tree(window).none { it.accessibleName == english })

            owner.value = replacement.owner
            window.await("ویدیویی بارگذاری نشده") { !first.component.isShowing }
            assertEquals(1, first.releases)
            window.activate("بارگذاری نمونهٔ HTTPS")
            window.await("مکث‌شده")
            window.await(persian) { it.accessibleRole == AccessibleRole.GROUP_BOX && replacement.component.isShowing }
            window.activate("زبان: \u2068فارسی\u2069")
            window.await(english) { it.accessibleRole == AccessibleRole.GROUP_BOX && replacement.component.isShowing }
            assertFalse(tree(window).any { it.accessibleName == persian })
            assertEquals(0, replacement.releases)
            window.activate("Back")
            window.await("Open real playback lab")
            assertEquals(1, first.releases)
            assertEquals(1, replacement.releases)
        } finally {
            window.dispose()
        }
    }
}
