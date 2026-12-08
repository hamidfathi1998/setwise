package ir.hfathi.setwise.http

import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.time.Duration.Companion.seconds

class JvmHttpProbeTest {
    private fun base() = System.getenv("SETWISE_HTTP_PROBE_BASE") ?: ""
    @Test fun realHttpsStatusAndPayload() = runTest(timeout = 60.seconds) {
        val client = HttpClient(CIO) { configureHttpProbe() }
        try { RealHttpProbeChecks.successAndFailure(client, base()) } finally { client.close() }
    }
    @Test fun realRequestDeadline() = runTest(timeout = 20.seconds) {
        val client = HttpClient(CIO) { configureHttpProbe(200) }
        try { RealHttpProbeChecks.timeout(client, base()) } finally { client.close() }
    }
}
