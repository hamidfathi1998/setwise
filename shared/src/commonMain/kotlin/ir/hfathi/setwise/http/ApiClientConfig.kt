package ir.hfathi.setwise.http

import io.ktor.http.URLProtocol
import io.ktor.http.URLBuilder
import io.ktor.http.Url
import io.ktor.http.encodedPath
import io.ktor.http.takeFrom

enum class ApiEnvironment { Staging, Production }

/** Public deployment configuration only. Neither environment has an implicit default. */
class ApiEndpoints(staging: String, production: String) {
    private val stagingUrl = checkedBase(staging)
    private val productionUrl = checkedBase(production)

    init {
        require(!stagingUrl.host.trimEnd('.').equals(productionUrl.host.trimEnd('.'), ignoreCase = true) || stagingUrl.port != productionUrl.port) {
            "Staging and production must have separate HTTPS origins"
        }
    }

    internal fun base(environment: ApiEnvironment): Url = when (environment) {
        ApiEnvironment.Staging -> stagingUrl
        ApiEnvironment.Production -> productionUrl
    }
}

private fun checkedBase(raw: String): Url {
    // Validate before build(): Ktor otherwise fills a missing host from the current origin.
    val url = try { URLBuilder().takeFrom(raw) } catch (_: Exception) {
        throw IllegalArgumentException("Invalid API base configuration")
    }
    require(raw.none { it.isWhitespace() || it.code < 32 || it == '\\' || it == '?' || it == '#' }) {
        "Invalid API base configuration"
    }
    require(url.protocol == URLProtocol.HTTPS && Regex("[A-Za-z0-9.-]+").matches(url.host)) { "API origins require an HTTPS hostname" }
    require(url.encodedUser == null) { "API configuration cannot contain credentials" }
    require(url.encodedPath == "/api/v1/") {
        "API bases must end in /api/v1/ without a query or fragment"
    }
    return url.build()
}

class ApiClientConfig(
    val environment: ApiEnvironment,
    val endpoints: ApiEndpoints,
    val requestTimeoutMillis: Long = 10_000,
    val connectTimeoutMillis: Long = 5_000,
    val socketTimeoutMillis: Long = 10_000,
    val maxGetRetries: Int = 2,
    val retryDelayMillis: Long = 250,
) {
    init {
        require(requestTimeoutMillis in 1..120_000) { "Invalid request timeout" }
        require(connectTimeoutMillis in 1..120_000) { "Invalid connect timeout" }
        require(socketTimeoutMillis in 1..120_000) { "Invalid socket timeout" }
        require(maxGetRetries in 0..2) { "GET retries must be bounded to zero through two" }
        require(retryDelayMillis in 1..5_000) { "Invalid retry delay" }
    }
}
