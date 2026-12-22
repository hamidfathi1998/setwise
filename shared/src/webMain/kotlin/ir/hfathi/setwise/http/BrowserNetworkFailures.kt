package ir.hfathi.setwise.http

import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpSend
import io.ktor.client.plugins.plugin
import kotlinx.io.IOException

/** Ktor 3.6.2 wraps rejected Fetch promises in this specific Error on JS and Wasm. */
internal fun HttpClient.normalizeBrowserNetworkFailures() {
    plugin(HttpSend).intercept { request ->
        try {
            execute(request)
        } catch (failure: Error) {
            if (failure.message != "Fail to fetch" || failure.cause == null) throw failure
            throw IOException("Browser network request failed")
        }
    }
}
