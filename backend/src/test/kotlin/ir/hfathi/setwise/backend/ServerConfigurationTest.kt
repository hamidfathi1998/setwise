package ir.hfathi.setwise.backend

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ServerConfigurationTest {
    @Test
    fun validSettingsAreTypedAndReadinessHasABoundedDefault() {
        val config = ServerConfiguration.fromEnvironment(mapOf(
            "SETWISE_BACKEND_HOST" to "::1", "SETWISE_BACKEND_PORT" to "65535",
        ))
        assertEquals("::1", config.host)
        assertEquals(65535, config.port)
        assertEquals(1000L, config.readinessTimeoutMillis)
    }

    @Test
    fun ephemeralPortAndExplicitTimeoutBoundariesAreSupported() {
        for (timeout in listOf("1", "5000")) {
            val config = ServerConfiguration.fromEnvironment(BackendLifecycleTest.validEnvironment() +
                ("SETWISE_BACKEND_READINESS_TIMEOUT_MS" to timeout))
            assertEquals(0, config.port)
            assertEquals(timeout.toLong(), config.readinessTimeoutMillis)
        }
    }

    @Test
    fun absentAndBlankBindSettingsFailWithOnlyTheVariableName() {
        for (key in listOf("SETWISE_BACKEND_HOST", "SETWISE_BACKEND_PORT")) {
            for (value in listOf(null, "", " \t")) {
                val env = BackendLifecycleTest.validEnvironment().toMutableMap()
                if (value == null) env.remove(key) else env[key] = value
                val error = assertFailsWith<IllegalArgumentException> { ServerConfiguration.fromEnvironment(env) }
                assertEquals("$key is required", error.message)
            }
        }
    }

    @Test
    fun hostRejectsUrlsCredentialsAndWhitespaceWithoutEchoingValues() {
        for (value in listOf("http://example.invalid", "user:synthetic-secret@example.invalid", "bad host", "host\nvalue")) {
            assertInvalid("SETWISE_BACKEND_HOST", value)
        }
    }

    @Test
    fun invalidAndOutOfRangeNumbersFailWithoutEchoingValues() {
        for (value in listOf("not-a-port", "-1", "65536", "999999999999999999999999")) {
            assertInvalid("SETWISE_BACKEND_PORT", value)
        }
        for (value in listOf("", "not-a-timeout", "0", "5001", "999999999999999999999999")) {
            assertInvalid("SETWISE_BACKEND_READINESS_TIMEOUT_MS", value)
        }
    }

    private fun assertInvalid(key: String, value: String) {
        val failure = assertFailsWith<IllegalArgumentException> {
            ServerConfiguration.fromEnvironment(BackendLifecycleTest.validEnvironment() + (key to value))
        }
        assertTrue(failure.message.orEmpty().startsWith("$key must be"))
        assertFalse(failure.message.orEmpty().contains(value.takeIf { it.length > 5 } ?: "synthetic-secret"))
        assertEquals(null, failure.cause)
    }
}
