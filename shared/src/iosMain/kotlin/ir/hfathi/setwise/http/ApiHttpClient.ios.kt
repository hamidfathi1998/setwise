package ir.hfathi.setwise.http

import io.ktor.client.HttpClient
import io.ktor.client.engine.darwin.Darwin

internal actual fun platformApiHttpClient(config: ApiClientConfig): HttpClient = HttpClient(Darwin) {
    configureApiHttpClient(config)
}
