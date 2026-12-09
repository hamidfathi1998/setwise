package ir.hfathi.setwise.coverageproof

import androidx.compose.runtime.AbstractApplier
import androidx.compose.runtime.Composition
import androidx.compose.runtime.Recomposer
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CoverageFixtureTest {
    @Test fun coversMostOutcomes() {
        assertEquals("فارسی", fixtureLabel(true))
        assertEquals(0x202A35L, fixturePalette(true))
        assertEquals(0xFFFFFFL, fixturePalette(false))
        assertTrue(fixtureReady(true, true))
        assertFalse(fixtureReady(true, false))
        assertFalse(fixtureReady(false, true))
        assertEquals(7, fixtureFallback(7))
        assertEquals(5, fixtureFallback(null))
        // Deliberately omit fixtureLabel(false); all four lines still execute.
    }

    @Test fun coversRemainingOutcome() {
        assertEquals("English", fixtureLabel(false))
    }
}

class RenderFixtureTest {
    @Test fun realCompositionEmitsEveryLanguageAndThemePair() {
        for (persian in listOf(false, true)) for (dark in listOf(false, true)) {
            val recomposer = Recomposer(EmptyCoroutineContext)
            val applier = object : AbstractApplier<Unit>(Unit) {
                override fun insertBottomUp(index: Int, instance: Unit) = Unit
                override fun insertTopDown(index: Int, instance: Unit) = Unit
                override fun move(from: Int, to: Int, count: Int) = Unit
                override fun remove(index: Int, count: Int) = Unit
                override fun onClear() = Unit
            }
            val composition = Composition(applier, recomposer)
            val emitted = mutableListOf<Pair<String, Long>>()
            try {
                composition.setContent { RenderFixture(persian, dark) { text, color -> emitted += text to color } }
                assertEquals(listOf((if (persian) "فارسی" else "English") to
                    (if (dark) 0x202A35L else 0xFFFFFFL)), emitted)
            } finally {
                composition.dispose()
                recomposer.close()
            }
        }
    }
}
