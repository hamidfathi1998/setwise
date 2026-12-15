package ir.hfathi.setwise.backend

import io.ktor.server.application.ApplicationStarted
import io.ktor.server.application.ApplicationStopped
import java.io.IOException
import java.lang.management.ManagementFactory
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Files
import java.nio.file.Path
import java.time.Duration
import java.time.Instant
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class BackendLifecycleTest {
    @Test(timeout = 60_000)
    fun standaloneEntrypointStartsFromExternalEnvironment() = runBlocking {
        val port = ServerSocket(0).use { it.localPort }
        val output = Files.createTempFile("setwise-backend-entrypoint-", ".log")
        val process = startEntrypoint(validEnvironment(port), output)
        try {
            val client = HttpClient.newBuilder().connectTimeout(Duration.ofMillis(250)).build()
            val response = withTimeoutOrNull(SERVER_START_TIMEOUT_MILLIS) {
                while (process.isAlive) {
                    try {
                        return@withTimeoutOrNull client.send(
                            HttpRequest.newBuilder(URI("http://127.0.0.1:$port/health/live"))
                                .timeout(Duration.ofMillis(250)).build(),
                            HttpResponse.BodyHandlers.ofString(),
                        )
                    } catch (_: IOException) {
                        delay(50)
                    }
                }
                null
            }
            assertNotNull(
                response,
                "Standalone backend did not become healthy within ${SERVER_START_TIMEOUT_MILLIS}ms " +
                    "(alive=${process.isAlive}, exit=${if (process.isAlive) "running" else process.exitValue()}). " +
                    "Child output: ${Files.readString(output)}",
            )
            assertEquals(200, response.statusCode())
            assertEquals("{\"status\":\"live\"}", response.body())
            val rejected = client.send(
                HttpRequest.newBuilder(URI("http://127.0.0.1:$port/api/v1/$SENTINEL?value=$SENTINEL"))
                    .header("Cookie", "session=$SENTINEL")
                    .header("Authorization", "Bearer $SENTINEL")
                    .header("X-Request-ID", SENTINEL)
                    .POST(HttpRequest.BodyPublishers.ofString(SENTINEL))
                    .timeout(Duration.ofSeconds(5)).build(),
                HttpResponse.BodyHandlers.discarding(),
            )
            assertEquals(404, rejected.statusCode())
            val id = rejected.headers().allValues("X-Request-ID").single()
            process.destroy()
            assertTrue(process.waitFor(10, TimeUnit.SECONDS), "Entrypoint process did not terminate")
            val events = readEvents(output)
            assertTrue(events.any {
                it["route"] == JsonPrimitive("/health/live") && it["status"] == JsonPrimitive(200)
            })
            val missing = events.single { it["requestId"] == JsonPrimitive(id) }
            assertEquals(JsonPrimitive("http.response"), missing["event"])
            assertEquals(JsonPrimitive("unmatched"), missing["route"])
            assertEquals(JsonPrimitive("WARN"), missing["level"])
            assertEquals(JsonPrimitive(404), missing["status"])
            assertEquals(JsonPrimitive("NOT_FOUND"), missing["errorCode"])
        } finally {
            process.destroy()
            if (!process.waitFor(5, TimeUnit.SECONDS)) process.destroyForcibly()
            assertTrue(process.waitFor(5, TimeUnit.SECONDS), "Entrypoint process did not terminate")
            Files.deleteIfExists(output)
        }
    }

    @Test(timeout = 30_000)
    fun standaloneEntrypointFailsWhenItsPortIsAlreadyInUse() {
        val output = Files.createTempFile("setwise-backend-bind-failure-", ".log")
        ServerSocket().use { occupiedPort ->
            occupiedPort.bind(InetSocketAddress("127.0.0.1", 0))
            val process = startEntrypoint(validEnvironment(occupiedPort.localPort), output)
            try {
                assertTrue(
                    process.waitFor(15, TimeUnit.SECONDS),
                    "Backend did not report the bind failure. Child output: ${Files.readString(output)}",
                )
                assertTrue(process.exitValue() != 0, "Backend unexpectedly succeeded on an occupied port")
                val event = readEvents(output).single()
                assertEquals(setOf("timestamp", "level", "event"), event.keys)
                assertEquals(JsonPrimitive("ERROR"), event["level"])
                assertEquals(JsonPrimitive("server.startup_failed"), event["event"])
            } finally {
                process.destroyForcibly()
                assertTrue(process.waitFor(5, TimeUnit.SECONDS), "Backend process did not terminate")
                Files.deleteIfExists(output)
            }
        }
    }

    @Test(timeout = 30_000)
    fun configuredServerStartsWithoutUiAndShutdownReleasesThePort() = runBlocking {
        val configuration = ServerConfiguration.fromEnvironment(validEnvironment())
        val server = createServer(configuration)
        val started = AtomicInteger()
        val stopped = AtomicInteger()
        server.monitor.subscribe(ApplicationStarted) { started.incrementAndGet() }
        server.monitor.subscribe(ApplicationStopped) { stopped.incrementAndGet() }
        try {
            server.start(wait = false)
            val connector = withTimeout(10_000) { server.engine.resolvedConnectors().single() }
            assertEquals("127.0.0.1", connector.host)
            assertTrue(connector.port > 0)
            assertEquals(1, started.get())
            assertEquals(0, stopped.get())
            HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build().use { client ->
                val request = HttpRequest.newBuilder(URI("http://127.0.0.1:${connector.port}/health/ready"))
                    .timeout(Duration.ofSeconds(5)).build()
                assertEquals(200, client.send(request, HttpResponse.BodyHandlers.discarding()).statusCode())
            }
            server.stop(0, 5_000)
            assertEquals(1, stopped.get())
            ServerSocket().use {
                it.reuseAddress = true
                it.bind(InetSocketAddress("127.0.0.1", connector.port))
                assertTrue(it.isBound)
            }
        } finally {
            server.stop(0, 5_000)
        }
    }

    @Test(timeout = 30_000)
    fun standaloneRuntimeStartsAndShutdownReleasesTheListener() = runBlocking {
        val server = startServer(ServerConfiguration.fromEnvironment(validEnvironment()))
        try {
            val connector = withTimeout(10_000) { server.engine.resolvedConnectors().single() }
            HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build().use { client ->
                val request = HttpRequest.newBuilder(URI("http://127.0.0.1:${connector.port}/health/ready"))
                    .timeout(Duration.ofSeconds(5)).build()
                val response = client.send(request, HttpResponse.BodyHandlers.ofString())
                assertEquals(200, response.statusCode())
                assertEquals("{\"status\":\"ready\"}", response.body())
            }
            server.stop(0, 5_000)
            ServerSocket().use {
                it.reuseAddress = true
                it.bind(InetSocketAddress("127.0.0.1", connector.port))
                assertTrue(it.isBound)
            }
        } finally {
            server.stop(0, 5_000)
        }
    }

    @Test
    fun missingHostFailsBeforeStartup() {
        assertInvalidEnvironment(validEnvironment() - "SETWISE_BACKEND_HOST", "SETWISE_BACKEND_HOST")
    }

    @Test
    fun missingPortFailsBeforeStartup() {
        assertInvalidEnvironment(validEnvironment() - "SETWISE_BACKEND_PORT", "SETWISE_BACKEND_PORT")
    }

    @Test
    fun malformedConfigurationExitsWithoutDisclosingItsValue() {
        assertInvalidEnvironment(validEnvironment() + ("SETWISE_BACKEND_PORT" to SENTINEL), "SETWISE_BACKEND_PORT")
    }

    private fun assertInvalidEnvironment(environment: Map<String, String>, expectedKey: String) {
        val output = Files.createTempFile("setwise-backend-failure-", ".log")
        val process = startEntrypoint(environment, output)
        try {
            assertTrue(process.waitFor(15, TimeUnit.SECONDS), "Unconfigured backend did not exit")
            assertTrue(process.exitValue() != 0, "Unconfigured backend unexpectedly succeeded")
            val event = readEvents(output).single()
            assertEquals(setOf("timestamp", "level", "event", "setting", "requirement"), event.keys)
            assertEquals(JsonPrimitive("ERROR"), event["level"])
            assertEquals(JsonPrimitive("server.startup_failed"), event["event"])
            assertEquals(JsonPrimitive(expectedKey), event["setting"])
            assertTrue(event.getValue("requirement").jsonPrimitive.content.isNotBlank())
        } finally {
            process.destroyForcibly()
            assertTrue(process.waitFor(5, TimeUnit.SECONDS), "Backend process did not terminate")
            Files.deleteIfExists(output)
        }
    }

    private fun readEvents(output: Path) = Files.readAllLines(output).map { line ->
        assertFalse(line.contains(SENTINEL))
        Json.parseToJsonElement(line).jsonObject.also {
            Instant.parse(it.getValue("timestamp").jsonPrimitive.content)
        }
    }

    private fun startEntrypoint(settings: Map<String, String>, output: Path): Process = ProcessBuilder(
        "${System.getProperty("java.home")}/bin/java", javaAgentArgument(),
        "-Duser.language=${System.getProperty("user.language")}",
        "-Duser.country=${System.getProperty("user.country", "")}",
        "-Duser.timezone=${System.getProperty("user.timezone", "UTC")}", "-cp",
        System.getProperty("setwise.backend.testClasspath"), "ir.hfathi.setwise.backend.BackendEntrypoint",
    ).apply {
        // JVM launchers echo these settings to stderr before the application starts.
        environment().keys.removeAll(setOf("JAVA_TOOL_OPTIONS", "JDK_JAVA_OPTIONS", "_JAVA_OPTIONS"))
        environment().keys.removeAll { it.startsWith("SETWISE_BACKEND_") }
        environment().putAll(settings)
        environment()["SETWISE_TEST_SENTINEL"] = SENTINEL
        redirectErrorStream(true)
        redirectOutput(output.toFile())
    }.start()

    companion object {
        private const val SENTINEL = "synthetic-credential-must-not-be-logged"
        private const val SERVER_START_TIMEOUT_MILLIS = 30_000L

        internal fun validEnvironment(port: Int = 0) = mapOf(
            "SETWISE_BACKEND_HOST" to "127.0.0.1", "SETWISE_BACKEND_PORT" to port.toString(),
        )

        private fun javaAgentArgument(): String {
            val agent = ManagementFactory.getRuntimeMXBean().inputArguments.single {
                it.startsWith("-javaagent:") && it.contains("jacoco")
            }
            val output = System.getProperty("setwise.backend.childJacocoOutput")
                ?: error("JaCoCo child output was not configured")
            return agent
                .replace(Regex("destfile=[^,]+"), "destfile=$output")
                .replace("sessionid=backend-jvm", "sessionid=backend-child")
                .replace("append=false", "append=true")
        }
    }
}
