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
import java.time.Duration
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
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
        val process = startEntrypoint(port, output)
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
            val process = startEntrypoint(occupiedPort.localPort, output)
            try {
                assertTrue(
                    process.waitFor(15, TimeUnit.SECONDS),
                    "Backend did not report the bind failure. Child output: ${Files.readString(output)}",
                )
                assertTrue(process.exitValue() != 0, "Backend unexpectedly succeeded on an occupied port")
                assertTrue(Files.readString(output).isNotBlank(), "Backend did not report the startup failure")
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
        // Instrument child entrypoint execution into the same run, with JaCoCo's append mode.
        val process = ProcessBuilder(
            "${System.getProperty("java.home")}/bin/java", javaAgentArgument(), "-cp",
            System.getProperty("setwise.backend.testClasspath"), "ir.hfathi.setwise.backend.BackendEntrypoint",
        ).apply {
            environment().keys.removeAll { it.startsWith("SETWISE_BACKEND_") }
            environment().putAll(environment)
            environment()["SETWISE_TEST_SENTINEL"] = SENTINEL
            redirectErrorStream(true)
            redirectOutput(output.toFile())
        }.start()
        try {
            assertTrue(process.waitFor(15, TimeUnit.SECONDS), "Unconfigured backend did not exit")
            assertTrue(process.exitValue() != 0, "Unconfigured backend unexpectedly succeeded")
            val log = Files.readString(output)
            assertTrue(log.contains(expectedKey), "Failure must identify the invalid variable")
            assertFalse(log.contains(SENTINEL))
        } finally {
            process.destroyForcibly()
            assertTrue(process.waitFor(5, TimeUnit.SECONDS), "Backend process did not terminate")
            Files.deleteIfExists(output)
        }
    }

    private fun startEntrypoint(port: Int, output: java.nio.file.Path): Process = ProcessBuilder(
        "${System.getProperty("java.home")}/bin/java", javaAgentArgument(), "-cp",
        System.getProperty("setwise.backend.testClasspath"), "ir.hfathi.setwise.backend.BackendEntrypoint",
    ).apply {
        environment().keys.removeAll { it.startsWith("SETWISE_BACKEND_") }
        environment()["SETWISE_BACKEND_HOST"] = "127.0.0.1"
        environment()["SETWISE_BACKEND_PORT"] = port.toString()
        redirectErrorStream(true)
        redirectOutput(output.toFile())
    }.start()

    companion object {
        private const val SENTINEL = "synthetic-credential-must-not-be-logged"
        private const val SERVER_START_TIMEOUT_MILLIS = 30_000L

        internal fun validEnvironment() = mapOf("SETWISE_BACKEND_HOST" to "127.0.0.1", "SETWISE_BACKEND_PORT" to "0")

        private fun javaAgentArgument(): String {
            val agent = ManagementFactory.getRuntimeMXBean().inputArguments.single {
            it.startsWith("-javaagent:") && it.contains("jacoco")
            }
            val output = System.getProperty("setwise.backend.childJacocoOutput")
                ?: error("JaCoCo child output was not configured")
            return agent
                .replace(Regex("destfile=[^,]+"), "destfile=$output")
                .replace("append=false", "append=true")
        }
    }
}
