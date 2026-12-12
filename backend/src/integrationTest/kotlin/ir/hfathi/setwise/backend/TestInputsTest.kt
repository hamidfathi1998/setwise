package ir.hfathi.setwise.backend

import ir.hfathi.setwise.backend.fixtures.TestInputs
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class TestInputsTest {
    @Test
    fun independentInputsRepeatTheSameTimeAndIdSequence() {
        val first = TestInputs()
        val second = TestInputs()
        assertEquals(Instant.parse("2026-01-02T03:04:05Z"), first.clock.instant())
        assertEquals(first.clock.instant(), second.clock.instant())
        assertEquals(UUID(0, 1), first.nextId())
        assertEquals(UUID(0, 2), first.nextId())
        assertEquals(UUID(0, 1), second.nextId())
    }

    @Test
    fun callersInjectTheirOwnClockAndIdentifiersWithoutGlobalMutation() {
        val instant = Instant.parse("2025-06-07T08:09:10Z")
        val id = UUID.fromString("12345678-1234-5678-9abc-123456789abc")
        val inputs = TestInputs(Clock.fixed(instant, ZoneId.of("Asia/Tehran"))) { id }
        assertEquals(instant, inputs.clock.instant())
        assertEquals(id, inputs.nextId())
        assertNotEquals(instant, TestInputs().clock.instant())
        assertEquals(UUID(0, 1), TestInputs().nextId())
    }

    @Test(timeout = 10_000)
    fun concurrentCallsDoNotRepeatIdsWithinOneFixture() {
        val inputs = TestInputs()
        Executors.newFixedThreadPool(4).use { executor ->
            val ids = executor.invokeAll(List(100) { Callable { inputs.nextId() } }).map { it.get() }.toSet()
            assertEquals((1L..100L).map { UUID(0, it) }.toSet(), ids)
        }
    }
}
