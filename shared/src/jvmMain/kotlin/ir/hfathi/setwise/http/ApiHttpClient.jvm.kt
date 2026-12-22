package ir.hfathi.setwise.http

import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.engine.cio.endpoint

internal actual fun platformApiHttpClient(config: ApiClientConfig): HttpClient = HttpClient(CIO) {
    configureApiHttpClient(config)
    engine { endpoint { connectAttempts = 1 } }
}
