package ir.hfathi.setwise.http

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import ir.hfathi.setwise.client.ClientError
import ir.hfathi.setwise.client.ClientResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertFailsWith
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** Deterministic Fetch boundary tests; no request leaves the browser. */
class BrowserApiClientTest {
    private fun config() = ApiClientConfig(ApiEnvironment.Staging,
        ApiEndpoints("https://staging.invalid/api/v1/", "https://production.invalid/api/v1/"),
        maxGetRetries = 1, retryDelayMillis = 1)

    @Test
    fun realJsEngineUsesCorsWithoutCookiesReferrersOrRedirects() = runTest {
        installApiFetchFixture("success")
        val client = createApiClient(config())
        try {
            assertEquals(ClientResult.Success("ready"), client.request(ApiRequest(ApiMethod.Get, "exercises"), String.serializer()))
            val calls = Json.parseToJsonElement(apiFetchFixtureState()) as JsonArray
            assertEquals(1, calls.size)
            val call = calls.single() as JsonObject
            assertEquals(JsonPrimitive("https://staging.invalid/api/v1/exercises"), call["url"])
            assertEquals(JsonPrimitive("omit"), call["credentials"])
            assertEquals(JsonPrimitive("cors"), call["mode"])
            assertEquals(JsonPrimitive("no-referrer"), call["referrerPolicy"])
            assertEquals(JsonPrimitive("error"), call["redirect"])
        } finally { client.close(); restoreApiFetchFixture() }
    }

    @Test
    fun rejectedFetchMapsToNetworkWithBoundedRetries() = runTest {
        installApiFetchFixture("reject")
        val client = createApiClient(config())
        try {
            val result = client.request(ApiRequest(ApiMethod.Get, "exercises"), String.serializer())
            assertEquals(ClientResult.Failure(ClientError.NETWORK), result)
            assertFalse(result.toString().contains("PRIVATE"))
            assertEquals(2, (Json.parseToJsonElement(apiFetchFixtureState()) as JsonArray).size)
        } finally { client.close(); restoreApiFetchFixture() }
    }

    @Test
    fun otherErrorsRemainFatalAcrossTheBrowserAdapter() = runTest {
        for (failure in listOf(Error("fatal fixture"), Error("Fail to fetch"))) {
            val engine = MockEngine { throw failure }
            val transport = HttpClient(engine) { configureApiHttpClient(config()) }.apply { normalizeBrowserNetworkFailures() }
            val client = ApiClient(transport, config()) {}
            try {
                assertSame(failure, assertFailsWith<Error> { client.request(ApiRequest(ApiMethod.Get, "exercises"), String.serializer()) })
            } finally { client.close(); engine.close() }
        }
    }

    @Test
    fun callerCancellationAbortsTheActualFetchSignal() = runTest {
        installApiFetchFixture("pending")
        val client = createApiClient(config())
        val started = CompletableDeferred<Unit>()
        try {
            // The fixture exposes only whether the engine registered its request and abort.
            val pending = async {
                started.complete(Unit)
                client.request(ApiRequest(ApiMethod.Get, "exercises"), String.serializer())
            }
            started.await()
            awaitApiFetchFixtureRequest()
            pending.cancelAndJoin()
            val call = (Json.parseToJsonElement(apiFetchFixtureState()) as JsonArray).single() as JsonObject
            assertEquals(JsonPrimitive(true), call["aborted"])
            assertTrue(pending.isCancelled)
        } finally { client.close(); restoreApiFetchFixture() }
    }
}

internal expect fun installApiFetchFixture(mode: String)
internal expect fun apiFetchFixtureState(): String
internal expect suspend fun awaitApiFetchFixtureRequest()
internal expect fun restoreApiFetchFixture()
