package ir.hfathi.setwise.backend

import io.ktor.server.application.ApplicationStopping
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.sql.SQLException
import java.time.Duration
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class HealthRoutesTest {
    @Test(timeout = 30_000)
    fun exactHealthResponsesAreStableDuringDatabaseFailureRecoveryAndShutdown() = runBlocking {
        var databaseAvailable = true
        var throwFailure = false
        val secret = "synthetic-database-password"
        val server = createServer(ServerConfiguration.fromEnvironment(BackendLifecycleTest.validEnvironment()), listOf(
            DependencyCheck {
                if (throwFailure) throw SQLException(secret)
                databaseAvailable
            },
        ))
        try {
            server.start(wait = false)
            val port = withTimeout(10_000) { server.engine.resolvedConnectors().single().port }
            HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build().use { client ->
                fun assertHealth(path: String, status: Int, body: String) {
                    for (language in listOf("en", "fa")) {
                        val request = HttpRequest.newBuilder(URI("http://127.0.0.1:$port$path"))
                            .header("Accept-Language", language).header("X-Theme", "dark")
                            .timeout(Duration.ofSeconds(5)).build()
                        val response = client.send(request, HttpResponse.BodyHandlers.ofString())
                        assertEquals(status, response.statusCode())
                        assertEquals(body, response.body())
                        assertEquals("application/json", response.headers().firstValue("Content-Type").orElse(""))
                        assertEquals("no-store", response.headers().firstValue("Cache-Control").orElse(""))
                        assertFalse(response.body().contains(secret))
                        assertFalse(response.headers().firstValue("Set-Cookie").isPresent)
                    }
                }
                assertHealth("/health/live", 200, "{\"status\":\"live\"}")
                assertHealth("/health/ready", 200, "{\"status\":\"ready\"}")
                databaseAvailable = false
                assertHealth("/health/live", 200, "{\"status\":\"live\"}")
                assertHealth("/health/ready", 503, "{\"status\":\"not_ready\"}")
                databaseAvailable = true
                assertHealth("/health/ready", 200, "{\"status\":\"ready\"}")
                throwFailure = true
                assertHealth("/health/ready", 503, "{\"status\":\"not_ready\"}")
                throwFailure = false
                server.monitor.raise(ApplicationStopping, server.application)
                assertHealth("/health/ready", 503, "{\"status\":\"not_ready\"}")
                assertHealth("/health/live", 200, "{\"status\":\"live\"}")
                for (path in listOf("/", "/health")) {
                    val response = client.send(HttpRequest.newBuilder(URI("http://127.0.0.1:$port$path"))
                        .timeout(Duration.ofSeconds(5)).build(), HttpResponse.BodyHandlers.discarding())
                    assertEquals(404, response.statusCode())
                }
            }
        } finally {
            server.stop(0, 5_000)
        }
    }
}
