package ir.hfathi.setwise.http

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HttpProbeContractTest {
    private val fixtureUrl = "https://fixture.invalid/get?sw014=ok"

    @Test fun typedSuccessAndJsonAcceptHeader() = runTest {
        val client = HttpClient(MockEngine { request ->
            assertEquals("application/json", request.headers[HttpHeaders.Accept])
            respond("""{"args":{"sw014":["ok"]},"ignored":true}""")
        }) { configureHttpProbe() }
        try { assertEquals(HttpProbeResult.Ready("ok"), HttpProbe(client).request(fixtureUrl)) }
        finally { client.close() }
    }

    @Test fun statusMappingNeverReturnsBackendProseOrFollowsRedirects() = runTest {
        for ((status, key) in listOf(401 to HttpProbeError.Unauthorized, 403 to HttpProbeError.Forbidden,
            429 to HttpProbeError.RateLimited, 500 to HttpProbeError.HttpFailure,
            302 to HttpProbeError.HttpFailure, 204 to HttpProbeError.HttpFailure)) {
            var calls = 0
            val client = HttpClient(MockEngine {
                calls++
                respond("SENSITIVE_BACKEND_ENGLISH", HttpStatusCode.fromValue(status),
                    headersOf(HttpHeaders.Location, "https://other.invalid/"))
            }) { configureHttpProbe() }
            try {
                assertEquals(HttpProbeResult.Failed(key), HttpProbe(client).request(fixtureUrl))
                assertEquals(1, calls)
            } finally { client.close() }
        }
    }

    @Test fun malformedJsonAndWrongSchemaAreSafeFailures() = runTest {
        for (body in listOf("not json", "[]", "{}", """{"args":{"sw014":true}}""",
            """{"args":{"sw014":["wrong"]}}""", """{"args":{"sw014":[1]}}""")) {
            val client = HttpClient(MockEngine { respond(body) }) { configureHttpProbe() }
            try { assertEquals(HttpProbeResult.Failed(HttpProbeError.InvalidResponse), HttpProbe(client).request(fixtureUrl)) }
            finally { client.close() }
        }
    }

    @Test fun unsafeConfigurationNeverReachesTheEngine() = runTest {
        var calls = 0
        val client = HttpClient(MockEngine { calls++; respond("unused") }) { configureHttpProbe() }
        try {
            for (url in listOf("", "http://fixture.invalid/", "https://user:password@fixture.invalid/",
                "https://fixture.invalid/#fragment", "https://fixture.invalid/ space")) {
                assertEquals(HttpProbeResult.Failed(HttpProbeError.Configuration), HttpProbe(client).request(url))
            }
            assertEquals(0, calls)
        } finally { client.close() }
    }

    @Test fun nativeAndBrowserExceptionDetailsAreNotExposed() = runTest {
        val client = HttpClient(MockEngine { error("PRIVATE_EXCEPTION_URL_OR_PAYLOAD") }) { configureHttpProbe() }
        try { assertEquals(HttpProbeResult.Failed(HttpProbeError.Network), HttpProbe(client).request(fixtureUrl)) }
        finally { client.close() }
    }

    @Test fun requestTimeoutMapsToStableKey() = runTest {
        val client = HttpClient(MockEngine { request -> throw HttpRequestTimeoutException(request) }) { configureHttpProbe() }
        try { assertEquals(HttpProbeResult.Failed(HttpProbeError.Timeout), HttpProbe(client).request(fixtureUrl)) }
        finally { client.close() }
    }

    @Test fun callerCancellationPropagatesAndStopsPendingWork() = runTest {
        val entered = CompletableDeferred<Unit>()
        val stopped = CompletableDeferred<Unit>()
        val client = HttpClient(MockEngine {
            entered.complete(Unit)
            try { awaitCancellation() } finally { stopped.complete(Unit) }
        }) { configureHttpProbe() }
        try {
            val pending = async { HttpProbe(client).request(fixtureUrl) }
            entered.await()
            pending.cancelAndJoin()
            stopped.await()
            assertTrue(pending.isCancelled)
        } finally { client.close() }
    }

    @Test fun everyStableFailureHasReviewedEnglishAndPersianResources() {
        for (key in HttpProbeError.entries) {
            val en = HttpProbeCopy.message(key, false)
            val fa = HttpProbeCopy.message(key, true)
            assertTrue(en.isNotBlank() && fa.isNotBlank() && en != fa)
            assertTrue(fa.any { it in '\u0600'..'\u06ff' })
            for (copy in listOf(en, fa)) {
                assertFalse(copy.contains("SENSITIVE") || copy.contains("PRIVATE_") || copy.contains("https://"))
            }
        }
    }
}
