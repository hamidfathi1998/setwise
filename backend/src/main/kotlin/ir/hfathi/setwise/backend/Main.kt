package ir.hfathi.setwise.backend

import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer

internal fun createServer(
    configuration: ServerConfiguration,
    dependencies: List<DependencyCheck> = emptyList(),
) = embeddedServer(CIO, host = configuration.host, port = configuration.port) {
    module(configuration, dependencies)
}
