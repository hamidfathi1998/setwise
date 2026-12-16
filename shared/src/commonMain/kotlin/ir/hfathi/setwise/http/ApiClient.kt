package ir.hfathi.setwise.http

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.accept
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.prepareRequest
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.BadContentTypeFormatException
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.encodedPath
import io.ktor.http.takeFrom
import io.ktor.utils.io.readBuffer
import ir.hfathi.setwise.client.ClientError
import ir.hfathi.setwise.client.ClientOperationException
import ir.hfathi.setwise.client.ClientResult
import ir.hfathi.setwise.client.clientResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.io.IOException
import kotlinx.io.readByteArray
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** An allowlist log record: no URL, route IDs, headers, credentials, body or exception. */
data class ApiAttempt(
    val environment: ApiEnvironment,
    val method: ApiMethod,
    val attempt: Int,
    val status: Int?,
    val error: ClientError?,
)

fun createApiClient(config: ApiClientConfig, observe: (ApiAttempt) -> Unit = {}): ApiClient =
    ApiClient(platformApiHttpClient(config), config, observe)

/** The caller owns the injected engine; platform factories own their engines. */
internal fun createApiClient(config: ApiClientConfig, engine: HttpClientEngine, observe: (ApiAttempt) -> Unit = {}): ApiClient =
    ApiClient(HttpClient(engine) { configureApiHttpClient(config) }, config, observe)

internal expect fun platformApiHttpClient(config: ApiClientConfig): HttpClient

internal fun HttpClientConfig<*>.configureApiHttpClient(config: ApiClientConfig) {
    expectSuccess = false
    followRedirects = false
    install(HttpTimeout) {
        requestTimeoutMillis = config.requestTimeoutMillis
        connectTimeoutMillis = config.connectTimeoutMillis
        socketTimeoutMillis = config.socketTimeoutMillis
    }
}

class ApiClient internal constructor(
    private val http: HttpClient,
    private val config: ApiClientConfig,
    private val observe: (ApiAttempt) -> Unit,
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun <T> request(request: ApiRequest, deserializer: DeserializationStrategy<T>): ClientResult<T> = clientResult {
        var attempt = 0
        while (true) {
            currentCoroutineContext().ensureActive()
            attempt++
            val outcome = attempt(request, deserializer)
            currentCoroutineContext().ensureActive()
            val error = (outcome.result as? ClientResult.Failure)?.error
            try {
                observe(ApiAttempt(config.environment, request.method, attempt, outcome.status, error))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // A failing diagnostics sink cannot repeat a successfully completed mutation.
            }
            currentCoroutineContext().ensureActive()
            if (request.method != ApiMethod.Get || !outcome.retryable || attempt > config.maxGetRetries) {
                return@clientResult when (val result = outcome.result) {
                    is ClientResult.Success -> result.value
                    is ClientResult.Failure -> throw ClientOperationException(result.error)
                }
            }
            delay(config.retryDelayMillis * attempt)
        }
        @Suppress("UNREACHABLE_CODE")
        error("Unreachable request state")
    }

    private suspend fun <T> attempt(request: ApiRequest, deserializer: DeserializationStrategy<T>): AttemptOutcome<T> = try {
        http.prepareRequest {
            method = request.method.http
            url {
                takeFrom(config.endpoints.base(config.environment))
                encodedPath += request.path
                request.parameters.forEach { (key, value) -> parameters.append(key, value) }
            }
            accept(ContentType.Application.Json)
            request.accessToken?.let { bearerAuth(it) }
            request.jsonBody?.let {
                contentType(ContentType.Application.Json)
                setBody(it)
            }
        }.execute { response ->
            val status = response.status.value
            val result = try {
                if (response.contentType()?.match(ContentType.Application.Json) != true) {
                    throw SerializationException("Expected JSON")
                }
                val bytes = response.bodyAsChannel().readBuffer(1_048_577L).readByteArray()
                if (bytes.size > 1_048_576) throw SerializationException("Response exceeds the JSON limit")
                val body = bytes.decodeToString(throwOnInvalidSequence = true)
                if (status in 200..299) ClientResult.Success(json.decodeFromString(deserializer, body))
                else ClientResult.Failure(decodeError(status, body))
            } catch (_: SerializationException) {
                ClientResult.Failure(ClientError.INVALID_RESPONSE)
            } catch (_: BadContentTypeFormatException) {
                ClientResult.Failure(ClientError.INVALID_RESPONSE)
            } catch (_: CharacterCodingException) {
                ClientResult.Failure(ClientError.INVALID_RESPONSE)
            } catch (_: IllegalArgumentException) {
                ClientResult.Failure(ClientError.INVALID_RESPONSE)
            }
            AttemptOutcome(result, status in listOf(502, 503, 504), status)
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: HttpRequestTimeoutException) {
        AttemptOutcome(ClientResult.Failure(ClientError.TIMEOUT), true, null)
    } catch (_: ConnectTimeoutException) {
        AttemptOutcome(ClientResult.Failure(ClientError.TIMEOUT), true, null)
    } catch (_: SocketTimeoutException) {
        AttemptOutcome(ClientResult.Failure(ClientError.TIMEOUT), true, null)
    } catch (_: IOException) {
        AttemptOutcome(ClientResult.Failure(ClientError.NETWORK), true, null)
    }

    private fun decodeError(status: Int, body: String): ClientError {
        val root = json.parseToJsonElement(body) as? JsonObject
        val envelope = root?.get("error") as? JsonObject
        val code = envelope?.get("code") as? JsonPrimitive
        if (code?.isString != true) return ClientError.UNKNOWN
        val error = ClientError.fromApiCode(code.content)
        val expectedStatus = when (error) {
            ClientError.INVALID_REQUEST, ClientError.MALFORMED_JSON, ClientError.INVALID_CURSOR -> 400
            ClientError.UNAUTHENTICATED -> 401
            ClientError.FORBIDDEN -> 403
            ClientError.NOT_FOUND -> 404
            ClientError.METHOD_NOT_ALLOWED -> 405
            ClientError.REVISION_CONFLICT -> 409
            ClientError.PAYLOAD_TOO_LARGE -> 413
            ClientError.UNSUPPORTED_MEDIA_TYPE -> 415
            ClientError.VALIDATION_FAILED -> 422
            ClientError.RATE_LIMITED -> 429
            ClientError.INTERNAL_ERROR -> 500
            ClientError.SERVICE_UNAVAILABLE -> 503
            else -> null
        }
        return if (status == expectedStatus) error else ClientError.UNKNOWN
    }

    fun close() = http.close()
}

private class AttemptOutcome<T>(val result: ClientResult<T>, val retryable: Boolean, val status: Int?)
