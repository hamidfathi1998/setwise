package ir.hfathi.setwise.backend.fixtures

import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong

/** Per-test inputs; callers can inject a clock and an ID source into future adapters. */
internal class TestInputs(
    val clock: Clock = Clock.fixed(Instant.parse("2026-01-02T03:04:05Z"), ZoneOffset.UTC),
    val nextId: () -> UUID = sequentialIds(),
) {
    companion object {
        private fun sequentialIds(): () -> UUID {
            val sequence = AtomicLong()
            return { UUID(0, sequence.incrementAndGet()) }
        }
    }
}
