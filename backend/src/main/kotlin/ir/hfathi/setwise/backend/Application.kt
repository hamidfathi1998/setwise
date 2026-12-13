package ir.hfathi.setwise.backend

import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationStarted
import io.ktor.server.application.ApplicationStopping
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing

internal fun Application.module(configuration: ServerConfiguration, dependencies: List<DependencyCheck>) {
    val readiness = Readiness(dependencies, configuration.readinessTimeoutMillis)
    monitor.subscribe(ApplicationStarted) { readiness.started() }
    monitor.subscribe(ApplicationStopping) { readiness.stopping() }
    installApiV1()
    routing {
        get("/health/live") {
            call.response.headers.append(HttpHeaders.CacheControl, "no-store")
            call.respondText("{\"status\":\"live\"}", ContentType.Application.Json, HttpStatusCode.OK)
        }
        get("/health/ready") {
            call.response.headers.append(HttpHeaders.CacheControl, "no-store")
            if (readiness.isReady()) {
                call.respondText("{\"status\":\"ready\"}", ContentType.Application.Json, HttpStatusCode.OK)
            } else {
                call.respondText("{\"status\":\"not_ready\"}", ContentType.Application.Json, HttpStatusCode.ServiceUnavailable)
            }
        }
    }
}
