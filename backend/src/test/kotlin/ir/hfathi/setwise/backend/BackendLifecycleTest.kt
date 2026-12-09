package ir.hfathi.setwise.backend

import com.typesafe.config.ConfigException
import com.typesafe.config.ConfigFactory
import com.typesafe.config.ConfigResolveOptions
import io.ktor.server.application.ApplicationStarted
import io.ktor.server.application.ApplicationStopped
import io.ktor.server.application.pluginOrNull
import io.ktor.server.cio.EngineMain
import io.ktor.server.routing.RoutingRoot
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
import kotlinx.coroutines.withTimeout
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class BackendLifecycleTest {
    @Test(timeout = 30_000)
    fun configuredEntrypointStartsWithoutUiAndShutdownReleasesThePort() = runBlocking {
        // Resolve the production resource against synthetic external values only.
        val config = ConfigFactory.parseResources("application.conf").resolveWith(
            ConfigFactory.parseMap(mapOf("SETWISE_BACKEND_HOST" to "127.0.0.1", "SETWISE_BACKEND_PORT" to "0")),
            ConfigResolveOptions.noSystem(),
        )
        val configFile = Files.createTempFile("setwise-backend-", ".conf")
        try {
            Files.writeString(configFile, config.root().render())
            val server = EngineMain.createServer(arrayOf("-config=$configFile"))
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
                assertNotNull(server.application.pluginOrNull(RoutingRoot), "Configured backend module was not loaded")
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build().use { client ->
                    for (path in listOf("/", "/health")) {
                        val request = HttpRequest.newBuilder(URI("http://127.0.0.1:${connector.port}$path"))
                            .timeout(Duration.ofSeconds(5)).build()
                        assertEquals(404, client.send(request, HttpResponse.BodyHandlers.discarding()).statusCode())
                    }
                }
                server.stop(0, 5_000)
                assertEquals(1, stopped.get())
                // Rebinding proves that the listener was released, without a timed sleep.
                ServerSocket().use {
                    it.reuseAddress = true
                    it.bind(InetSocketAddress("127.0.0.1", connector.port))
                    assertTrue(it.isBound)
                }
            } finally {
                server.stop(0, 5_000)
            }
        } finally {
            Files.deleteIfExists(configFile)
        }
    }

    @Test
    fun missingHostFailsBeforeStartup() {
        assertMissingConfiguration("SETWISE_BACKEND_HOST")
    }

    @Test
    fun missingPortFailsBeforeStartup() {
        assertMissingConfiguration("SETWISE_BACKEND_PORT")
    }

    @Test
    fun productionConfigHasNoFallbackForRequiredEnvironment() {
        val failure = assertFailsWith<ConfigException.UnresolvedSubstitution> {
            ConfigFactory.parseResources("application.conf").resolve(ConfigResolveOptions.noSystem())
        }
        assertTrue(failure.message.orEmpty().contains("SETWISE_BACKEND_"))
    }

    private fun assertMissingConfiguration(missing: String) {
        val output = Files.createTempFile("setwise-backend-failure-", ".log")
        val process = ProcessBuilder(
            "${System.getProperty("java.home")}/bin/java", "-cp",
            System.getProperty("setwise.backend.testClasspath"), "io.ktor.server.cio.EngineMain",
        ).apply {
            environment()["SETWISE_BACKEND_HOST"] = "127.0.0.1"
            environment()["SETWISE_BACKEND_PORT"] = "0"
            environment().remove(missing)
            // The fixture is synthetic; a configuration error must not dump the environment.
            environment()["SETWISE_TEST_SENTINEL"] = "synthetic-value-must-not-be-logged"
            redirectErrorStream(true)
            redirectOutput(output.toFile())
        }.start()
        try {
            assertTrue(process.waitFor(15, TimeUnit.SECONDS), "Unconfigured backend did not exit")
            assertTrue(process.exitValue() != 0, "Unconfigured backend unexpectedly succeeded")
            val log = Files.readString(output)
            assertTrue(log.contains(missing), "Failure must identify the missing variable")
            assertFalse(log.contains("synthetic-value-must-not-be-logged"))
        } finally {
            process.destroyForcibly()
            assertTrue(process.waitFor(5, TimeUnit.SECONDS), "Backend process did not terminate")
            Files.deleteIfExists(output)
        }
    }
}
