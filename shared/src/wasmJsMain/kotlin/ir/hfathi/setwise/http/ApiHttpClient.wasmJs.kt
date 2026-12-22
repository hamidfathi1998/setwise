@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package ir.hfathi.setwise.http

import io.ktor.client.HttpClient
import io.ktor.client.engine.js.Js
import kotlin.js.toJsString

internal actual fun platformApiHttpClient(config: ApiClientConfig): HttpClient = HttpClient(Js) {
    configureApiHttpClient(config)
    engine { configureRequest {
        credentials = "omit".toJsString()
        mode = "cors".toJsString()
        referrerPolicy = "no-referrer".toJsString()
        redirect = "error".toJsString()
    } }
}.apply { normalizeBrowserNetworkFailures() }
