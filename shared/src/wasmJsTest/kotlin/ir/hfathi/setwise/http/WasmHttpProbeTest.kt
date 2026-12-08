@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package ir.hfathi.setwise.http

import io.ktor.client.HttpClient
import io.ktor.client.engine.js.Js
import kotlinx.coroutines.test.runTest
import kotlin.js.js
import kotlin.js.toJsString
import kotlin.test.Test
import kotlin.time.Duration.Companion.seconds

class WasmHttpProbeTest {
    private val base: String get() = configuredHttpBase()
    private val denied: String get() = configuredCorsDenied()
    private fun client(include: Boolean = false, timeout: Long = 10_000) = HttpClient(Js) {
        configureHttpProbe(timeout)
        engine { configureRequest {
            credentials = (if (include) "include" else "omit").toJsString()
            mode = "cors".toJsString()
            referrerPolicy = "no-referrer".toJsString()
            redirect = "manual".toJsString()
        } }
    }
    @Test fun realHttpsStatusAndPayload() = runTest(timeout = 60.seconds) {
        val client = client()
        try { RealHttpProbeChecks.successAndFailure(client, base) } finally { client.close() }
    }
    @Test fun realRequestDeadline() = runTest(timeout = 20.seconds) {
        val client = client(timeout = 200)
        try { RealHttpProbeChecks.timeout(client, base) } finally { client.close() }
    }
    @Test fun realCorsDenial() = runTest(timeout = 20.seconds) {
        val client = client()
        try { RealHttpProbeChecks.browserCorsDenied(client, denied) } finally { client.close() }
    }
    @Test fun explicitCredentialModelWithSyntheticHttpOnlyCookie() = runTest(timeout = 40.seconds) {
        val include = client(true); val omit = client()
        try { RealHttpProbeChecks.browserCredentials(include, omit, base) }
        finally { include.close(); omit.close() }
    }
}

private fun configuredHttpBase(): String = js("globalThis.__karma__.config.setwiseHttp.base")
private fun configuredCorsDenied(): String = js("globalThis.__karma__.config.setwiseHttp.corsDenied")
