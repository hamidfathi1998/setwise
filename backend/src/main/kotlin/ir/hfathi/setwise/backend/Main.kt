package ir.hfathi.setwise.backend

import io.ktor.server.cio.CIO
import io.ktor.server.application.ApplicationStopped
import io.ktor.server.engine.embeddedServer
import java.util.concurrent.CountDownLatch

internal fun createServer(
    configuration: ServerConfiguration,
    dependencies: List<DependencyCheck> = emptyList(),
) = embeddedServer(CIO, host = configuration.host, port = configuration.port) {
    module(configuration, dependencies)
}

internal fun startServer(configuration: ServerConfiguration) = createServer(configuration).also { server ->
    val stopped = CountDownLatch(1)
    server.monitor.subscribe(ApplicationStopped) { stopped.countDown() }
    server.start(wait = false)
    // CIO workers are daemon threads. Keep the process alive only after startup succeeds.
    Thread({ stopped.await() }, "setwise-backend-server").start()
}
