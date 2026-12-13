package ir.hfathi.setwise.backend

import io.ktor.server.routing.Route
import io.ktor.server.routing.path
import ir.hfathi.setwise.contract.ApiErrorCode
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID
import kotlin.time.TimeSource
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.slf4j.LoggerFactory
import org.slf4j.event.Level

private val events = LoggerFactory.getLogger("setwise.events")

private fun logEvent(level: Level, event: String, fields: JsonObjectBuilder.() -> Unit) {
    val record = buildJsonObject {
        put("timestamp", Instant.now().truncatedTo(ChronoUnit.MILLIS).toString())
        put("level", level.name)
        put("event", event)
        fields()
    }
    events.atLevel(level).log(record.toString())
}

// Only the server's UUID, registered route template and machine values enter the log.
internal class RequestContext(val isApiV1: Boolean) {
    val id = UUID.randomUUID().toString()
    private val started = TimeSource.Monotonic.markNow()
    private var template = "unmatched"

    fun matched(route: Route) {
        template = route.path
    }

    fun responseSent(status: Int, errorCode: ApiErrorCode?) {
        val level = when {
            status >= 500 -> Level.ERROR
            status >= 400 -> Level.WARN
            else -> Level.INFO
        }
        logEvent(level, "http.response") {
            requestFields()
            put("status", status)
            put("errorCode", errorCode?.name)
        }
    }

    fun cancelled() = logEvent(Level.WARN, "http.cancelled") { requestFields() }

    fun failedAfterCommit() = logEvent(Level.ERROR, "http.failure_after_commit") { requestFields() }

    private fun JsonObjectBuilder.requestFields() {
        put("requestId", id)
        put("route", template)
        put("durationMs", started.elapsedNow().inWholeMilliseconds)
    }
}

internal fun logStartupFailure(failure: Throwable) = logEvent(Level.ERROR, "server.startup_failed") {
    if (failure is InvalidSetting) {
        put("setting", failure.key)
        put("requirement", failure.requirement)
    }
}
