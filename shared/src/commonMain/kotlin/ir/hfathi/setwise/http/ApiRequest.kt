package ir.hfathi.setwise.http

import io.ktor.http.HttpMethod
import kotlinx.serialization.json.JsonElement

enum class ApiMethod(internal val http: HttpMethod) {
    Get(HttpMethod.Get), Post(HttpMethod.Post), Put(HttpMethod.Put), Patch(HttpMethod.Patch), Delete(HttpMethod.Delete),
}

/** A relative API route. Arbitrary URLs, headers and streaming/replayed bodies are not accepted. */
class ApiRequest(
    val method: ApiMethod,
    val path: String,
    parameters: Map<String, String> = emptyMap(),
    body: JsonElement? = null,
    internal val accessToken: String? = null,
) {
    internal val parameters = parameters.toMap()
    internal val jsonBody = body?.toString()

    init {
        require(Regex("[A-Za-z0-9_-]+(?:/[A-Za-z0-9_-]+)*").matches(path)) { "Invalid relative API route" }
        require(method != ApiMethod.Get || body == null) { "GET requests cannot carry a body" }
        if (accessToken != null) {
            require(accessToken.isNotEmpty() && accessToken.all { it.code in 33..126 }) { "Invalid access token format" }
        }
    }
}
