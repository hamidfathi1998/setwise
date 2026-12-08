package ir.hfathi.setwise.http

import androidx.test.platform.app.InstrumentationRegistry
import io.ktor.client.HttpClient
import io.ktor.client.engine.android.Android
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.time.Duration.Companion.seconds

class AndroidHttpProbeTest {
    private fun base() = InstrumentationRegistry.getArguments().getString("sw014BaseUrl") ?: ""
    @Test fun realHttpsStatusAndPayload() = runTest(timeout = 60.seconds) {
        val client = HttpClient(Android) { configureHttpProbe() }
        try { RealHttpProbeChecks.successAndFailure(client, base()) } finally { client.close() }
    }
    @Test fun realRequestDeadline() = runTest(timeout = 20.seconds) {
        val client = HttpClient(Android) { configureHttpProbe(200) }
        try { RealHttpProbeChecks.timeout(client, base()) } finally { client.close() }
    }
}
