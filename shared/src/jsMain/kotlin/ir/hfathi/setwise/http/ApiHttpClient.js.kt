package ir.hfathi.setwise.http

import io.ktor.client.HttpClient
import io.ktor.client.engine.js.Js

internal actual fun platformApiHttpClient(config: ApiClientConfig): HttpClient = HttpClient(Js) {
    configureApiHttpClient(config)
    engine { configureRequest {
        credentials = "omit"
        mode = "cors"
        referrerPolicy = "no-referrer"
        redirect = "error"
    } }
}.apply { normalizeBrowserNetworkFailures() }
