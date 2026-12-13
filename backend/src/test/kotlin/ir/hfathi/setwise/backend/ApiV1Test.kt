package ir.hfathi.setwise.backend

import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.read.ListAppender
import io.ktor.http.HttpStatusCode
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.plugins.NotFoundException
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.put
import io.ktor.server.routing.routing
import ir.hfathi.setwise.contract.ApiErrorCode
import ir.hfathi.setwise.contract.ApiFailure
import ir.hfathi.setwise.contract.FieldCode
import ir.hfathi.setwise.contract.FieldError
import ir.hfathi.setwise.contract.FieldPath
import ir.hfathi.setwise.contract.SetLogDto
import java.net.Socket
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.time.Instant
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test
import org.slf4j.LoggerFactory
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ApiV1Test {
    @Test(timeout = 30_000)
    fun responseLogsCorrelateWithoutRequestDataOrNestedExceptions() {
        val responses = mutableMapOf<String, HttpResponse<String>>()
        val payload = """{"input":{"phone":"+447700900427","otp":"۰۰۳۲۱۴","challenge":"binding-private",
            "notes":"برنامهٔ شخصی","sets":[{"weight":"78.625","prescriptionId":"set-private"}]}}"""
        val events = captureLogs {
            withApi {
                fun check(response: HttpResponse<String>, status: Int) {
                    assertEquals(status, response.statusCode())
                    responses[response.headers().allValues("X-Request-ID").single()] = response
                }
                for (language in listOf("en", "fa")) {
                    for (theme in listOf("light", "dark", "system")) {
                        check(send("/validate", language, payload, theme = theme), 200)
                    }
                }
                check(send("/sessions/session-private/sets/set-private", body = openApiExample("RecordSet").toString(),
                    method = "PUT"), 200)
                check(send("/validate", body = payload.dropLast(2)), 400)
                check(send("/validate", body = """{"$PRIVATE":$payload}"""), 422)
                check(send("/pages?cursor=cursor-private"), 400)
                check(send("/denied"), 403)
                check(send("/invite-private?signature=url-private"), 404)
                check(send("/failure-status"), 500)
                check(send("/fail"), 500)
                check(send("/completed"), 200)
                check(send("/cancelled"), 500)
            }
        }
        val rows = events.map { event ->
            assertNull(event.throwableProxy)
            assertTrue(event.mdcPropertyMap.isEmpty())
            val row = Json.parseToJsonElement(event.formattedMessage).jsonObject
            assertEquals(JsonPrimitive(event.level.toString()), row["level"])
            Instant.parse(row.getValue("timestamp").jsonPrimitive.content)
            assertTrue(row.getValue("durationMs").jsonPrimitive.content.toLong() >= 0)
            row
        }
        val (sent, failures) = rows.partition { it["event"] == JsonPrimitive("http.response") }
        assertResponseEvents(sent, responses)
        assertExceptionalEvents(failures, sent)
        val output = events.joinToString("\n") { it.formattedMessage }
        for (secret in listOf(PRIVATE, "auth-private", "cookie-private", "csrf-private", "binding-private",
            "+447700900427", "۰۰۳۲۱۴", "برنامهٔ شخصی", "78.625", "set-private", "session-private", "cursor-private",
            "invite-private", "url-private", "nested-private", "suppressed-private", "response-private")) {
            assertFalse(output.contains(secret))
        }
    }

    private fun assertResponseEvents(sent: List<JsonObject>, responses: Map<String, HttpResponse<String>>) {
        assertEquals(responses.size, sent.size)
        assertEquals(responses.keys, sent.map { it.getValue("requestId").jsonPrimitive.content }.toSet())
        for (row in sent) {
            assertEquals(requestFields + setOf("status", "errorCode"), row.keys)
            val response = responses.getValue(row.getValue("requestId").jsonPrimitive.content)
            val status = response.statusCode()
            assertEquals(JsonPrimitive(status), row["status"])
            val level = when (status) {
                200 -> "INFO"
                500 -> "ERROR"
                else -> "WARN"
            }
            assertEquals(JsonPrimitive(level), row["level"])
            val code = if (status == 200) JsonNull else Json.parseToJsonElement(response.body())
                .jsonObject.getValue("error").jsonObject.getValue("code")
            assertEquals(code, row["errorCode"])
            val route = when (val path = response.uri().path) {
                "/api/v1/invite-private" -> "unmatched"
                "/api/v1/sessions/session-private/sets/set-private" -> "/api/v1/sessions/{id}/sets/{clientSetId}"
                else -> path
            }
            assertEquals(JsonPrimitive(route), row["route"])
        }
    }

    private fun assertExceptionalEvents(failures: List<JsonObject>, sent: List<JsonObject>) {
        assertEquals(2, failures.size)
        for ((event, level, route) in listOf(
            Triple("http.cancelled", "WARN", "/api/v1/cancelled"),
            Triple("http.failure_after_commit", "ERROR", "/api/v1/completed"),
        )) {
            val row = failures.single { it["event"] == JsonPrimitive(event) }
            assertEquals(requestFields, row.keys)
            assertEquals(JsonPrimitive(level), row["level"])
            assertEquals(JsonPrimitive(route), row["route"])
            assertEquals(sent.single { it["route"] == row["route"] }["requestId"], row["requestId"])
        }
    }

    private fun captureLogs(test: () -> Unit): List<ILoggingEvent> {
        // A framework logger could leak a request even if the application JSON is safe.
        val loggers = listOf(Logger.ROOT_LOGGER_NAME, "setwise.events").map { LoggerFactory.getLogger(it) as Logger }
        val appender = object : ListAppender<ILoggingEvent>() {
            override fun append(event: ILoggingEvent) {
                // Logback reads MDC lazily. Capture it on the request thread.
                event.prepareForDeferredProcessing()
                super.append(event)
            }
        }.apply { start() }
        loggers.forEach { it.addAppender(appender) }
        try {
            test()
            return appender.list.toList()
        } finally {
            loggers.forEach { it.detachAppender(appender) }
            appender.stop()
        }
    }

    @Test(timeout = 30_000)
    fun setContractPreservesWireValuesAcrossPresentationHintsAndRejectsUnknownFields() = withApi {
        val path = "/sessions/session-a/sets/0012"
        val body = openApiExample("RecordSet")
        val expected = openApiExample("SetLog")
        for (language in listOf("en", "fa-IR", "de")) {
            for (theme in listOf("light", "dark", "system")) {
                val response = send(path, language, body.toString(), theme = theme, method = "PUT")
                assertEquals(200, response.statusCode())
                assertEquals(expected, Json.parseToJsonElement(response.body()))
            }
        }
        val encoded = send("/sessions/A%2BB/sets/%DB%B0%DB%B1%2520", "fa", body.toString(), method = "PUT")
        assertEquals(200, encoded.statusCode())
        val log = Json.parseToJsonElement(encoded.body()).jsonObject
        assertEquals(JsonPrimitive("A+B"), log["sessionId"])
        assertEquals(JsonPrimitive("۰۱%20"), log["clientSetId"])
        val extra = JsonObject(body + (PRIVATE to JsonPrimitive(true)))
        errorResponse(send(path, body = extra.toString(), method = "PUT"), 422, "VALIDATION_FAILED",
            """[{"path":"body","code":"INVALID_VALUE"}]""")
        val missing = JsonObject(body - "performedReps")
        errorResponse(send(path, "fa", missing.toString(), method = "PUT"), 422, "VALIDATION_FAILED",
            """[{"path":"body.performedReps","code":"REQUIRED"}]""")
        for ((key, value) in listOf("performedWeightKg" to "12.0001", "recordedAt" to "2026-01-01T12:01:00+03:30")) {
            val invalid = JsonObject(body + (key to JsonPrimitive(value)))
            errorResponse(send(path, body = invalid.toString(), method = "PUT"), 422, "VALIDATION_FAILED",
                """[{"path":"body.$key","code":"INVALID_VALUE"}]""")
        }
        errorResponse(send(path, body = "{", method = "PUT"), 400, "MALFORMED_JSON")
    }

    @Test(timeout = 30_000)
    fun errorBodiesContainOnlyStableCodesAllowedFieldsAndAnIndependentRequestId() = withApi {
        for (language in listOf("en", "fa-IR", "de-DE", "*", "invalid;q=oops")) {
            errorResponse(send("/fail", language), 500, "INTERNAL_ERROR")
            errorResponse(send("/missing", language), 404, "NOT_FOUND")
            errorResponse(send("/$PRIVATE/unknown", language), 404, "NOT_FOUND")
            errorResponse(send("/validate", language, """{"$PRIVATE":"داده"}"""), 422, "VALIDATION_FAILED",
                """[{"path":"body","code":"REQUIRED"}]""")
            errorResponse(send("/validate", language, """{"input":"$PRIVATE"""), 400, "MALFORMED_JSON")
        }
        errorResponse(send(""), 404, "NOT_FOUND")
        errorResponse(send("/"), 404, "NOT_FOUND")
        errorResponse(send("/bad-request"), 400, "INVALID_REQUEST")
        errorResponse(send("/validate"), 405, "METHOD_NOT_ALLOWED")
        errorResponse(send("/validate", body = ""), 400, "MALFORMED_JSON")
        errorResponse(send("/validate", body = "{unquoted:1}"), 400, "MALFORMED_JSON")
        errorResponse(send("/validate", body = "{}", media = "text/plain"), 415, "UNSUPPORTED_MEDIA_TYPE")
        errorResponse(send("/denied"), 403, "FORBIDDEN")
        errorResponse(send("/failure-status"), 500, "INTERNAL_ERROR")
        val success = send("/validate", body = """{"input":"تمرین"}""")
        assertEquals(200, success.statusCode())
        assertEquals("ok", success.body())
    }

    @Test(timeout = 30_000)
    fun pagingPreservesOrderAndRestrictsContinuationToTheSameScope() = withApi {
        val first = send("/pages?limit=2")
        assertEquals(200, first.statusCode())
        val token = Json.parseToJsonElement(first.body()).jsonObject.getValue("nextCursor").jsonPrimitive.content
        assertEquals("""{"items":["یک","two"],"nextCursor":"$token"}""", first.body())
        val after = send("/pages?limit=2&cursor=$token", "fa")
        assertEquals(200, after.statusCode())
        assertEquals("""{"items":["سه"],"nextCursor":null}""", after.body())
        for (path in listOf(
            "/other?cursor=$token", "/pages?cursor=$PRIVATE", "/pages?cursor=", "/pages?cursor",
            "/pages?cursor=$token&cursor=$token", "/pages?cursor=v1.${UUID.randomUUID()}",
        )) {
            errorResponse(send(path), 400, "INVALID_CURSOR", """[{"path":"query.cursor","code":"INVALID_VALUE"}]""")
        }
        errorResponse(send("/pages?limit=101"), 422, "VALIDATION_FAILED",
            """[{"path":"query.limit","code":"OUT_OF_RANGE"}]""")
        errorResponse(send("/pages?limit=1&limit=2"), 422, "VALIDATION_FAILED",
            """[{"path":"query.limit","code":"INVALID_VALUE"}]""")
    }

    @Test(timeout = 30_000)
    fun completedResponsesAreNotRewrittenAndCancellationNeverDisclosesItsMessage() = withApi {
        val completed = send("/completed")
        assertEquals(200, completed.statusCode())
        assertEquals("ok", completed.body())
        errorResponse(send("/cancelled"), 500, "INTERNAL_ERROR")
    }

    @Test(timeout = 30_000)
    fun malformedPathBeforeRoutingNeverReflectsTheRequestTarget() = withApi {
        // java.net.URI rejects this input before it reaches Ktor.
        fun malformed(target: String) = Socket("127.0.0.1", port).use { socket ->
            socket.soTimeout = 5_000
            val request = "GET $target?value=$PRIVATE HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\n\r\n"
            socket.getOutputStream().write(request.toByteArray())
            socket.getInputStream().bufferedReader().readText()
        }
        val response = malformed("/api/v1/%XX")
        assertTrue(response.startsWith("HTTP/1.1 400"))
        assertFalse(response.contains(PRIVATE))
        val header = response.lineSequence().single { it.startsWith("X-Request-ID:", ignoreCase = true) }
        val id = UUID.fromString(header.substringAfter(':').trim())
        assertEquals("""{"error":{"code":"INVALID_REQUEST","requestId":"$id","fields":[]}}""",
            response.substringAfter("\r\n\r\n"))
        val encoded = malformed("/%61pi/v1/%XX")
        assertTrue(encoded.startsWith("HTTP/1.1 400"))
        assertTrue(encoded.contains("\"code\":\"INVALID_REQUEST\""))
        assertFalse(encoded.contains(PRIVATE))
        val outside = malformed("/api/%XX")
        assertTrue(outside.startsWith("HTTP/1.1 400"))
        assertFalse(outside.contains(PRIVATE))
        assertFalse(outside.contains("X-Request-ID", ignoreCase = true))
        val unrelated = http.send(HttpRequest.newBuilder(URI("http://127.0.0.1:$port/api/v10"))
            .timeout(Duration.ofSeconds(5)).build(), HttpResponse.BodyHandlers.ofString())
        assertEquals(404, unrelated.statusCode())
        assertFalse(unrelated.headers().firstValue("X-Request-ID").isPresent)
        assertTrue(unrelated.body().isEmpty())
        val failed = http.send(HttpRequest.newBuilder(URI("http://127.0.0.1:$port/outside"))
            .timeout(Duration.ofSeconds(5)).build(), HttpResponse.BodyHandlers.ofString())
        assertEquals(500, failed.statusCode())
        assertTrue(failed.body().isEmpty())
    }

    private fun withApi(test: Client.() -> Unit) = runBlocking {
        val server = embeddedServer(CIO, host = "127.0.0.1", port = 0) {
            installApiV1().fixtureRoutes()
            routing { get("/outside") { throw IllegalStateException(PRIVATE) } }
        }
        try {
            server.start(wait = false)
            val port = withTimeout(10_000) { server.engine.resolvedConnectors().single().port }
            HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build().use { Client(it, port).test() }
        } finally {
            server.stop(0, 5_000)
        }
    }

    private fun Route.fixtureRoutes() {
        // Test the wire boundary without installing a workout route in the standalone app.
        put("sessions/{id}/sets/{clientSetId}") {
            val input = call.receive<JsonObject>().toRecordSetDto()
            val session = requireNotNull(call.parameters["id"])
            val set = requireNotNull(call.parameters["clientSetId"])
            call.respond(SetLogDto(session, set, 1, input).toJson())
        }
        get("fail") {
            throw IllegalStateException(PRIVATE, IllegalArgumentException("nested-private")).apply {
                addSuppressed(IllegalArgumentException("suppressed-private"))
            }
        }
        get("missing") { throw NotFoundException(PRIVATE) }
        get("bad-request") { throw BadRequestException(PRIVATE) }
        get("cancelled") { throw CancellationException(PRIVATE) }
        get("completed") {
            call.response.headers.append("Set-Cookie", "session=response-private; HttpOnly")
            call.respondText("ok")
            throw IllegalStateException(PRIVATE)
        }
        get("denied") { call.respondText(PRIVATE, status = HttpStatusCode.Forbidden) }
        get("failure-status") { call.respond(HttpStatusCode.BadGateway, PRIVATE) }
        post("validate") {
            val body = call.receive<JsonObject>()
            if ("input" !in body) {
                throw ApiFailure(ApiErrorCode.VALIDATION_FAILED, FieldError(FieldPath.BODY, FieldCode.REQUIRED))
            }
            call.respondText("ok")
        }
        for (scope in listOf("pages", "other")) {
            val positions = ConcurrentHashMap<UUID, String>()
            val rows = listOf("یک", "two", "سه")
            get(scope) {
                val request = call.pageRequest(positions::get)
                val start = request.after?.let { rows.indexOf(it) + 1 } ?: 0
                val page = request.page(rows.drop(start).take(request.limit + 1)) { id, row -> positions[id] = row }
                call.respond(page.toJson(::JsonPrimitive))
            }
        }
    }

    private class Client(val http: HttpClient, val port: Int) {
        private val ids = mutableSetOf<UUID>()

        fun send(
            path: String,
            language: String = "en",
            body: String? = null,
            media: String = "application/json",
            theme: String = if (language == "en") "light" else "dark",
            method: String = "POST",
        ): HttpResponse<String> {
            val request = HttpRequest.newBuilder(URI("http://127.0.0.1:$port/api/v1$path"))
                .timeout(Duration.ofSeconds(5))
                .header("Accept-Language", language)
                .header("X-Request-ID", PRIVATE)
                .header("Authorization", "Bearer auth-private")
                .header("Cookie", "session=cookie-private")
                .header("X-CSRF-Token", "csrf-private")
                .header("X-Theme", theme)
            if (body != null) request.header("Content-Type", media).method(method, HttpRequest.BodyPublishers.ofString(body))
            val response = http.send(request.build(), HttpResponse.BodyHandlers.ofString())
            val id = response.headers().allValues("X-Request-ID").single()
            val uuid = UUID.fromString(id)
            assertEquals(4, uuid.version())
            assertTrue(ids.add(uuid))
            assertFalse(response.headers().map().toString().contains(PRIVATE))
            assertFalse(response.body().contains(PRIVATE))
            return response
        }

        fun errorResponse(response: HttpResponse<String>, status: Int, code: String, fields: String = "[]") {
            assertEquals(status, response.statusCode())
            assertEquals("application/json", response.headers().allValues("Content-Type").single())
            assertEquals("no-store", response.headers().allValues("Cache-Control").single())
            val id = response.headers().allValues("X-Request-ID").single()
            assertEquals("""{"error":{"code":"$code","requestId":"$id","fields":$fields}}""", response.body())
        }
    }

    private companion object {
        const val PRIVATE = "synthetic-private-value"
        val requestFields = setOf("timestamp", "level", "event", "requestId", "route", "durationMs")
    }
}
