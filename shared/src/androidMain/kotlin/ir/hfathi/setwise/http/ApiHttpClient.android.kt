package ir.hfathi.setwise.http

import io.ktor.client.HttpClient
import io.ktor.client.engine.android.Android

internal actual fun platformApiHttpClient(config: ApiClientConfig): HttpClient = HttpClient(Android) {
    configureApiHttpClient(config)
}
