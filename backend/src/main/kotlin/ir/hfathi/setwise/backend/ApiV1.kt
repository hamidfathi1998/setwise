package ir.hfathi.setwise.backend

import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.URLDecodeException
import io.ktor.http.content.TextContent
import io.ktor.http.decodeURLPart
import io.ktor.serialization.JsonConvertException
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.createApplicationPlugin
import io.ktor.server.application.hooks.CallFailed
import io.ktor.server.application.hooks.CallSetup
import io.ktor.server.application.hooks.MonitoringEvent
import io.ktor.server.application.hooks.ResponseBodyReadyForSend
import io.ktor.server.application.hooks.ResponseSent
import io.ktor.server.application.install
import io.ktor.server.engine.defaultExceptionStatusCode
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.request.path
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.RoutingRoot
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import io.ktor.util.AttributeKey
import ir.hfathi.setwise.contract.ApiErrorCode
import ir.hfathi.setwise.contract.ApiFailure
import ir.hfathi.setwise.contract.Page
import ir.hfathi.setwise.contract.PageRequest
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

private val requestContext = AttributeKey<RequestContext>("RequestContext")
private val failure = AttributeKey<ApiFailure>("ApiFailure")

// Ktor defaults to 200 when neither the outgoing content nor the handler sets a status.
private fun ApplicationCall.responseStatus() = response.status() ?: HttpStatusCode.OK

// Match the first two decoded segments as Ktor does, before it parses the rest of the path.
private fun ApplicationCall.isApiV1(): Boolean = try {
    request.path().splitToSequence('/').filter { it.isNotEmpty() }.take(2)
        .map { it.decodeURLPart() }.toList() == listOf("api", "v1")
} catch (_: URLDecodeException) {
    false
}

private val ApiResponses = createApplicationPlugin("ApiResponses") {
    on(CallSetup) { call ->
        val request = RequestContext(call.isApiV1())
        call.attributes.put(requestContext, request)
        if (request.isApiV1) call.response.headers.append("X-Request-ID", request.id)
    }
    on(MonitoringEvent(RoutingRoot.RoutingCallStarted)) { call ->
        call.attributes[requestContext].matched(call.route)
    }
    on(ResponseSent) { call ->
        val code = call.attributes.getOrNull(failure)?.code
        call.attributes[requestContext].responseSent(call.responseStatus().value, code)
    }
    on(CallFailed) { call, cause ->
        val request = call.attributes[requestContext]
        if (cause is CancellationException) {
            request.cancelled()
            throw cause
        }
        if (call.response.isCommitted) {
            request.failedAfterCommit()
            throw cause
        }
        if (!request.isApiV1) {
            // Ktor's default error body can include the original URI on a decoding failure.
            call.respond(defaultExceptionStatusCode(cause) ?: HttpStatusCode.InternalServerError)
            return@on
        }
        val error = when {
            cause is ApiFailure -> cause
            cause is BadRequestException && cause.isJsonConversionFailure() ->
                ApiFailure(ApiErrorCode.MALFORMED_JSON)
            else -> failureFor(defaultExceptionStatusCode(cause) ?: HttpStatusCode.InternalServerError)
        }
        call.attributes.put(failure, error)
        call.respond(HttpStatusCode.fromValue(error.code.status))
    }
    // Normalize plain status responses too, including a handler's accidental text error body.
    on(ResponseBodyReadyForSend) { call, content ->
        val request = call.attributes[requestContext]
        if (!request.isApiV1) return@on
        val status = content.status ?: call.responseStatus()
        if (status.value >= 400) {
            val error = call.attributes.computeIfAbsent(failure) { failureFor(status) }
            call.response.headers.append(HttpHeaders.CacheControl, "no-store")
            transformBodyTo(TextContent(
                error.envelope(request.id).toString(),
                ContentType.Application.Json,
                HttpStatusCode.fromValue(error.code.status),
            ))
        }
    }
}

// Ktor and coroutine stack recovery can both wrap the decoding failure.
private fun BadRequestException.isJsonConversionFailure(): Boolean =
    generateSequence<Throwable>(this) { it.cause }.take(8).any { it is JsonConvertException }

private fun failureFor(status: HttpStatusCode): ApiFailure = ApiFailure(
    ApiErrorCode.entries.firstOrNull { it.status == status.value } ?: ApiErrorCode.INTERNAL_ERROR,
)

private fun ApiFailure.envelope(id: String) = buildJsonObject {
    put("error", buildJsonObject {
        put("code", code.name)
        put("requestId", id)
        put("fields", buildJsonArray {
            for (field in fields) add(buildJsonObject {
                put("path", field.path.wire)
                put("code", field.code.name)
            })
        })
    })
}

internal fun Application.installApiV1(): Route {
    install(ApiResponses)
    return routing {}.route("/api/v1") {
        install(ContentNegotiation) { json(Json) }
    }
}

internal fun <K : Any> ApplicationCall.pageRequest(resolve: (UUID) -> K?): PageRequest<K> =
    PageRequest.parse(request.queryParameters.getAll("limit"), request.queryParameters.getAll("cursor"), resolve)

internal fun <T> Page<T>.toJson(encode: (T) -> JsonElement) = buildJsonObject {
    put("items", JsonArray(items.map(encode)))
    put("nextCursor", nextCursor)
}
