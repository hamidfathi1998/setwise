@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package ir.hfathi.setwise.http

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.HttpTimeoutCapability
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import io.ktor.utils.io.ByteReadChannel
import ir.hfathi.setwise.client.ClientError
import ir.hfathi.setwise.client.ClientResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertSame
import kotlin.test.assertTrue

class ApiClientTest {
    private fun config(environment: ApiEnvironment = ApiEnvironment.Staging, retries: Int = 0) = ApiClientConfig(
        environment, ApiEndpoints("https://staging.invalid/api/v1/", "https://production.invalid/api/v1/"),
        maxGetRetries = retries, retryDelayMillis = 20,
    )

    private fun MockRequestHandleScope.json(body: String = "\"ready\"", status: Int = 200): HttpResponseData =
        respond(body, HttpStatusCode.fromValue(status), headersOf(HttpHeaders.ContentType, "application/json"))

    private suspend fun withClient(
        config: ApiClientConfig = config(),
        observe: (ApiAttempt) -> Unit = {},
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData = { json() },
        check: suspend (ApiClient) -> Unit,
    ) {
        val engine = MockEngine(handler)
        val client = createApiClient(config, engine, observe)
        try { check(client) } finally { client.close(); engine.close() }
    }

    @Test
    fun environmentsCannotAliasOrContainUnsafeConfiguration() {
        for (base in listOf("", "https://[invalid/", "http://staging.invalid/api/v1/", "https:///api/v1/", "https:/api/v1/",
            "https://staging.invalid:not-a-port/api/v1/", "https://%73taging.invalid/api/v1/",
            "https://user@staging.invalid/api/v1/", "https://user:secret@staging.invalid/api/v1/",
            "https://staging.invalid/api/v1", "https://staging.invalid/", "https://staging.invalid/api/v1/?key=private",
            "https://staging.invalid/api/v1/?", "https://staging.invalid/api/v1/#",
            "https://staging.invalid/api/v1/#private", "https://staging.invalid/api/v1/ ",
            "https://staging.invalid/api/v1/\u0000", "https://staging.invalid/api\\v1/")) {
            val thrown = assertFailsWith<IllegalArgumentException> { ApiEndpoints(base, "https://production.invalid/api/v1/") }
            assertFalse(thrown.message.orEmpty().contains("secret"))
        }
        for (alias in listOf("https://STAGING.invalid/api/v1/", "https://staging.invalid:443/api/v1/", "https://staging.invalid./api/v1/")) {
            assertFailsWith<IllegalArgumentException> { ApiEndpoints("https://staging.invalid/api/v1/", alias) }
        }
        ApiEndpoints("https://host.invalid:8443/api/v1/", "https://host.invalid:9443/api/v1/")
    }

    @Test
    fun timeoutsAndRetryBudgetsArePositiveFiniteAndBounded() {
        val endpoints = ApiEndpoints("https://staging.invalid/api/v1/", "https://production.invalid/api/v1/")
        for (invalid in listOf(-1L, 0L, 120_001L)) {
            assertFailsWith<IllegalArgumentException> { ApiClientConfig(ApiEnvironment.Staging, endpoints, requestTimeoutMillis = invalid) }
            assertFailsWith<IllegalArgumentException> { ApiClientConfig(ApiEnvironment.Staging, endpoints, connectTimeoutMillis = invalid) }
            assertFailsWith<IllegalArgumentException> { ApiClientConfig(ApiEnvironment.Staging, endpoints, socketTimeoutMillis = invalid) }
        }
        for (invalid in listOf(-1, 3)) {
            assertFailsWith<IllegalArgumentException> { ApiClientConfig(ApiEnvironment.Staging, endpoints, maxGetRetries = invalid) }
        }
        for (invalid in listOf(-1L, 0L, 5_001L)) {
            assertFailsWith<IllegalArgumentException> { ApiClientConfig(ApiEnvironment.Staging, endpoints, retryDelayMillis = invalid) }
        }
        val defaults = ApiClientConfig(ApiEnvironment.Production, endpoints)
        assertEquals(listOf(10_000L, 5_000L, 10_000L, 250L),
            listOf(defaults.requestTimeoutMillis, defaults.connectTimeoutMillis, defaults.socketTimeoutMillis, defaults.retryDelayMillis))
        assertEquals(2, defaults.maxGetRetries)
        ApiClientConfig(ApiEnvironment.Staging, endpoints, 1, 1, 1, 0, 1)
        ApiClientConfig(ApiEnvironment.Production, endpoints, 120_000, 120_000, 120_000, 2, 5_000)
    }

    @Test
    fun routesCannotEscapeTheSelectedApiOrInjectHeaders() {
        for (path in listOf("", "/sets", "//other.invalid", "https://other.invalid/sets", "../sets", "sets/../private",
            "sets/%2e%2e/private", "sets?token=private", "sets#private", "sets\\private", "sets\nprivate", "sets/")) {
            assertFailsWith<IllegalArgumentException> { ApiRequest(ApiMethod.Get, path) }
        }
        assertFailsWith<IllegalArgumentException> { ApiRequest(ApiMethod.Get, "sets", body = JsonPrimitive("no")) }
        for (token in listOf("", "token\r\nCookie: private", "token with spaces", "توکن", "token\u007f")) {
            assertFailsWith<IllegalArgumentException> { ApiRequest(ApiMethod.Post, "sets", accessToken = token) }
        }
        ApiRequest(ApiMethod.Post, "workouts/id_123/sets", accessToken = "synthetic.fixture-token")
    }

    @Test
    fun selectedEnvironmentEncodingSerializationAndDeadlinesReachTheEngine() = runTest {
        for (environment in ApiEnvironment.entries) {
            val params = mutableMapOf("cursor" to "opaque/?x=۱۲+&", "language" to "fa")
            val request = ApiRequest(ApiMethod.Post, "workout-sessions/id_123/sets", params,
                JsonObject(mapOf("note" to JsonPrimitive("یادداشت / My note"))), "synthetic.fixture-token")
            params["cursor"] = "changed"
            val events = mutableListOf<ApiAttempt>()
            withClient(config(environment), events::add, handler = { data ->
                assertEquals(if (environment == ApiEnvironment.Staging) "staging.invalid" else "production.invalid", data.url.host)
                assertEquals("/api/v1/workout-sessions/id_123/sets", data.url.encodedPath)
                assertEquals("opaque/?x=۱۲+&", data.url.parameters["cursor"])
                assertEquals("fa", data.url.parameters["language"])
                assertEquals("POST", data.method.value)
                assertEquals("application/json", data.headers[HttpHeaders.Accept])
                assertEquals("Bearer synthetic.fixture-token", data.headers[HttpHeaders.Authorization])
                val body = assertIs<TextContent>(data.body)
                assertEquals("application/json", body.contentType.toString())
                assertEquals("{\"note\":\"یادداشت / My note\"}", body.text)
                val timeout = data.getCapabilityOrNull(HttpTimeoutCapability)!!
                assertEquals(10_000L, timeout.requestTimeoutMillis)
                assertEquals(5_000L, timeout.connectTimeoutMillis)
                assertEquals(10_000L, timeout.socketTimeoutMillis)
                json("""{"value":"ready","future":true}""")
            }) { client ->
                val result = client.request(request, JsonObject.serializer())
                assertEquals(JsonPrimitive("ready"), assertIs<ClientResult.Success<JsonObject>>(result).value["value"])
                assertEquals(listOf(ApiAttempt(environment, ApiMethod.Post, 1, 200, null)), events)
            }
        }
    }

    @Test
    fun nullJsonValuesAndEmptyCollectionsAreSuccessfulData() = runTest {
        for (body in listOf("null", "[]", "{}", "\"ready\"")) {
            withClient(handler = { json(body) }) { client ->
                val result = client.request(ApiRequest(ApiMethod.Get, "exercises"), kotlinx.serialization.json.JsonElement.serializer())
                assertEquals(body, assertIs<ClientResult.Success<*>>(result).value.toString())
            }
        }
        val engine = MockEngine { json() }
        val client = createApiClient(config(), engine)
        try {
            assertEquals(ClientResult.Success("ready"), client.request(ApiRequest(ApiMethod.Get, "exercises"), String.serializer()))
        } finally { client.close(); engine.close() }
        withClient(handler = { json("\"ready\"", 201) }) { client ->
            assertEquals(ClientResult.Success("ready"), client.request(ApiRequest(ApiMethod.Post, "sets"), String.serializer()))
        }
    }

    @Test
    fun allServerCodesHaveStatusCheckedMachineMappings() = runTest {
        val codes = mapOf("INVALID_REQUEST" to 400, "MALFORMED_JSON" to 400, "INVALID_CURSOR" to 400,
            "UNAUTHENTICATED" to 401, "FORBIDDEN" to 403, "NOT_FOUND" to 404, "METHOD_NOT_ALLOWED" to 405,
            "REVISION_CONFLICT" to 409, "PAYLOAD_TOO_LARGE" to 413, "UNSUPPORTED_MEDIA_TYPE" to 415,
            "VALIDATION_FAILED" to 422, "RATE_LIMITED" to 429, "INTERNAL_ERROR" to 500, "SERVICE_UNAVAILABLE" to 503)
        for ((code, status) in codes) {
            withClient(handler = { json("""{"error":{"code":"$code","message":"PRIVATE_BACKEND_PROSE","fields":[]}}""", status) }) { client ->
                val result = client.request(ApiRequest(ApiMethod.Get, "exercises"), String.serializer())
                assertEquals(ClientResult.Failure(ClientError.fromApiCode(code)), result)
                assertFalse(result.toString().contains("PRIVATE"))
            }
        }
    }

    @Test
    fun missingUnknownWrongTypeAndMismatchedErrorCodesDiscardBackendProse() = runTest {
        for (body in listOf("[]", "{}", "{\"error\":[]}", "{\"error\":{}}", "{\"error\":{\"code\":[]}}",
            "{\"error\":{\"code\":401}}", "{\"error\":{\"code\":null}}",
            "{\"error\":{\"code\":\"NETWORK\"}}", "{\"error\":{\"code\":\"PRIVATE_UNKNOWN\"}}",
            "{\"error\":{\"code\":\"FORBIDDEN\"}}")) {
            withClient(handler = { json(body, 401) }) { client ->
                assertEquals(ClientResult.Failure(ClientError.UNKNOWN), client.request(ApiRequest(ApiMethod.Get, "exercises"), String.serializer()))
            }
        }
    }

    @Test
    fun malformedWrongSchemaNonJsonAndOversizedResponsesAreBoundedFailures() = runTest {
        for ((body, type) in listOf("not json" to "application/json", "{\"wrong\":1}" to "application/json",
            "\"ready\"" to "not a content type",
            "\"PRIVATE_HTML\"" to "text/html", "\"ready\"" to null, "x".repeat(1_048_577) to "application/json")) {
            withClient(handler = { respond(body, headers = if (type == null) headersOf() else headersOf(HttpHeaders.ContentType, type)) }) { client ->
                assertEquals(ClientResult.Failure(ClientError.INVALID_RESPONSE), client.request(ApiRequest(ApiMethod.Get, "exercises"), String.serializer()))
            }
        }
        withClient(handler = { respond(ByteReadChannel(byteArrayOf(0xc3.toByte(), 0x28)), headers = headersOf(HttpHeaders.ContentType, "application/json")) }) { client ->
            assertEquals(ClientResult.Failure(ClientError.INVALID_RESPONSE), client.request(ApiRequest(ApiMethod.Get, "exercises"), String.serializer()))
        }
        withClient(handler = { json("not json", 400) }) { client ->
            assertEquals(ClientResult.Failure(ClientError.INVALID_RESPONSE), client.request(ApiRequest(ApiMethod.Get, "exercises"), String.serializer()))
        }
        withClient(handler = { json("{}", 199) }) { client ->
            assertEquals(ClientResult.Failure(ClientError.UNKNOWN), client.request(ApiRequest(ApiMethod.Get, "exercises"), String.serializer()))
        }
        val knownValue = object : DeserializationStrategy<String> by String.serializer() {
            override fun deserialize(decoder: kotlinx.serialization.encoding.Decoder): String {
                val value = decoder.decodeString()
                require(value == "ready") { "Unsupported wire value" }
                return value
            }
        }
        withClient(handler = { json("\"unsupported\"") }) { client ->
            assertEquals(ClientResult.Failure(ClientError.INVALID_RESPONSE), client.request(ApiRequest(ApiMethod.Get, "exercises"), knownValue))
        }
    }

    @Test
    fun redirectsNeverForwardSensitiveHeadersOrRetry() = runTest {
        var calls = 0
        withClient(config(retries = 2), handler = {
            calls++
            respond("PRIVATE_REDIRECT", HttpStatusCode.Found, headersOf(HttpHeaders.Location, "https://other.invalid/private"))
        }) { client ->
            assertEquals(ClientResult.Failure(ClientError.INVALID_RESPONSE), client.request(ApiRequest(ApiMethod.Get, "exercises", accessToken = "synthetic.fixture-token"), String.serializer()))
            assertEquals(1, calls)
        }
    }

    @Test
    fun transientGetResponsesRetryWithABoundedDelayAndStopAfterSuccess() = runTest {
        var calls = 0
        val events = mutableListOf<ApiAttempt>()
        val before = currentTime
        withClient(config(retries = 2), events::add, handler = {
            calls++
            if (calls < 3) json("""{"error":{"code":"SERVICE_UNAVAILABLE"}}""", 503) else json()
        }) { client ->
            assertEquals(ClientResult.Success("ready"), client.request(ApiRequest(ApiMethod.Get, "exercises"), String.serializer()))
        }
        assertEquals(3, calls)
        assertEquals(60L, currentTime - before)
        assertEquals(listOf(1, 2, 3), events.map { it.attempt })
        assertEquals(listOf(ClientError.SERVICE_UNAVAILABLE, ClientError.SERVICE_UNAVAILABLE, null), events.map { it.error })
    }

    @Test
    fun retryableStatusesExhaustTheBudgetAndOtherStatusesNeverRetry() = runTest {
        for (status in listOf(400, 401, 403, 404, 409, 422, 429, 500, 502, 503, 504)) {
            var calls = 0
            withClient(config(retries = 2), handler = { calls++; json("{}", status) }) { client ->
                assertIs<ClientResult.Failure>(client.request(ApiRequest(ApiMethod.Get, "exercises"), String.serializer()))
                assertEquals(if (status in listOf(502, 503, 504)) 3 else 1, calls)
            }
        }
    }

    @Test
    fun mutationsNeverRetryEvenWhenTheServerOrTransportFails() = runTest {
        for (method in listOf(ApiMethod.Post, ApiMethod.Put, ApiMethod.Patch, ApiMethod.Delete)) {
            for (network in listOf(false, true)) {
                var calls = 0
                withClient(config(retries = 2), handler = {
                    calls++
                    if (network) throw IOException("PRIVATE_CONNECTION")
                    json("""{"error":{"code":"SERVICE_UNAVAILABLE"}}""", 503)
                }) { client ->
                    val result = client.request(ApiRequest(method, "sets", body = JsonPrimitive("immutable fixture")), String.serializer())
                    assertEquals(ClientResult.Failure(if (network) ClientError.NETWORK else ClientError.SERVICE_UNAVAILABLE), result)
                    assertEquals(1, calls)
                }
            }
        }
    }

    @Test
    fun connectionSocketAndRequestTimeoutsMapToSafeCodesAndRetryOnlyGets() = runTest {
        val failures = listOf<(HttpRequestData) -> Throwable>(
            { HttpRequestTimeoutException(it) }, { ConnectTimeoutException("PRIVATE_CONNECT") },
            { SocketTimeoutException("PRIVATE_SOCKET") }, { IOException("PRIVATE_NETWORK") })
        for ((index, failure) in failures.withIndex()) {
            var calls = 0
            withClient(config(retries = 1), handler = { data -> calls++; throw failure(data) }) { client ->
                val result = client.request(ApiRequest(ApiMethod.Get, "exercises"), String.serializer())
                assertEquals(ClientResult.Failure(if (index == 3) ClientError.NETWORK else ClientError.TIMEOUT), result)
                assertEquals(2, calls)
            }
        }
    }

    @Test
    fun unexpectedExceptionsDoNotRetryOrExposeTheirDetails() = runTest {
        var calls = 0
        withClient(config(retries = 2), handler = { calls++; error("PRIVATE_INTERNAL_STATE") }) { client ->
            assertEquals(ClientResult.Failure(ClientError.UNKNOWN), client.request(ApiRequest(ApiMethod.Get, "exercises"), String.serializer()))
            assertEquals(1, calls)
        }
    }

    @Test
    fun fatalErrorsAndCancelledDeserializationPropagate() = runTest {
        val fatal = object : Error("fatal fixture") {}
        val cancelled = CancellationException("cancelled fixture")
        for (failure in listOf(fatal, cancelled)) {
            val deserializer = object : DeserializationStrategy<String> by String.serializer() {
                override fun deserialize(decoder: kotlinx.serialization.encoding.Decoder): String = throw failure
            }
            withClient { client ->
                assertSame(failure, assertFailsWith<Throwable> { client.request(ApiRequest(ApiMethod.Get, "exercises"), deserializer) })
            }
        }
    }

    @Test
    fun callerCancellationStopsTheEngineWithoutReturningOrRetrying() = runTest {
        val started = CompletableDeferred<Unit>()
        val stopped = CompletableDeferred<Unit>()
        var calls = 0
        var returned = false
        withClient(config(retries = 2), handler = {
            calls++; started.complete(Unit)
            try { awaitCancellation() } finally { stopped.complete(Unit) }
        }) { client ->
            val pending = async { client.request(ApiRequest(ApiMethod.Get, "exercises"), String.serializer()); returned = true }
            started.await()
            pending.cancelAndJoin()
            stopped.await()
            assertTrue(pending.isCancelled)
            assertFalse(returned)
            assertEquals(1, calls)
        }
    }

    @Test
    fun cancellingBeforeStartAndDuringBackoffPreventsFurtherNetworkCalls() = runTest {
        var calls = 0
        withClient(config(retries = 2), handler = { calls++; json("{}", 503) }) { client ->
            val pending = async {
                currentCoroutineContext()[Job]!!.cancel()
                client.request(ApiRequest(ApiMethod.Get, "exercises"), String.serializer())
            }
            assertFailsWith<CancellationException> { pending.await() }
            assertEquals(0, calls)
        }
        val first = CompletableDeferred<Unit>()
        withClient(config(retries = 2), observe = { first.complete(Unit) }, handler = { calls++; json("{}", 503) }) { client ->
            val pending = async { client.request(ApiRequest(ApiMethod.Get, "exercises"), String.serializer()) }
            first.await()
            pending.cancelAndJoin()
            assertEquals(1, calls)
        }
    }

    @Test
    fun diagnosticRecordsCannotContainSensitiveHeadersBodiesOrUrls() = runTest {
        val events = mutableListOf<ApiAttempt>()
        withClient(observe = events::add, handler = {
            json("""{"error":{"code":"FORBIDDEN","message":"PRIVATE_SERVER_PROSE"}}""", 403)
        }) { client ->
            client.request(ApiRequest(ApiMethod.Post, "accounts/PRIVATE_ROUTE", mapOf("otp" to "PRIVATE_CODE"),
                JsonPrimitive("PRIVATE_BODY"), "PRIVATE_TOKEN"), String.serializer())
        }
        assertEquals(listOf(ApiAttempt(ApiEnvironment.Staging, ApiMethod.Post, 1, 403, ClientError.FORBIDDEN)), events)
        assertEquals(ApiEnvironment.Staging, events.single().environment)
        assertEquals(ApiMethod.Post, events.single().method)
        assertEquals(403, events.single().status)
        assertFalse(events.toString().contains("PRIVATE"))
        assertFalse(events.toString().contains("https://"))
        withClient(observe = { error("PRIVATE_LOGGER_FAILURE") }) { client ->
            assertEquals(ClientResult.Success("ready"), client.request(ApiRequest(ApiMethod.Post, "sets"), String.serializer()))
        }
        val cancellation = CancellationException("caller cancelled")
        withClient(observe = { throw cancellation }) { client ->
            assertSame(cancellation, assertFailsWith<CancellationException> { client.request(ApiRequest(ApiMethod.Get, "exercises"), String.serializer()) })
        }
    }

    @Test
    fun platformFactoryOwnsItsTransportAndSupportsRepeatedClose() = runTest {
        val transport = platformApiHttpClient(config())
        val engineJob = transport.engine.coroutineContext[Job]!!
        transport.close()
        engineJob.join()
        assertTrue(engineJob.isCompleted)
        val client = createApiClient(config())
        client.close()
        client.close()
        assertFailsWith<CancellationException> { client.request(ApiRequest(ApiMethod.Get, "exercises"), String.serializer()) }
    }
}
