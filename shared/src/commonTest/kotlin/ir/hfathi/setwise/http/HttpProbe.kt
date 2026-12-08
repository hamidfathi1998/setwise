package ir.hfathi.setwise.http

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.accept
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.URLProtocol
import io.ktor.http.Url
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** SW-014 feasibility boundary only; it is not a production API/authentication client. */
enum class HttpProbeError { Configuration, Unauthorized, Forbidden, RateLimited, HttpFailure, InvalidResponse, Timeout, Network }

sealed interface HttpProbeResult {
    data class Ready(val marker: String) : HttpProbeResult
    data class Failed(val key: HttpProbeError) : HttpProbeResult
}

fun HttpClientConfig<*>.configureHttpProbe(deadlineMillis: Long = 10_000) {
    expectSuccess = false
    followRedirects = false // Do not redirect an approved request to another origin.
    install(HttpTimeout) { requestTimeoutMillis = deadlineMillis }
}

fun validProbeUrl(raw: String): Boolean = try {
    val url = Url(raw)
    raw.none { it.isWhitespace() || it.code < 32 } && url.protocol == URLProtocol.HTTPS &&
        url.host.isNotBlank() && url.user == null && url.password == null && url.fragment.isEmpty()
} catch (_: IllegalArgumentException) { false }

fun configuredProbeBase(raw: String): String {
    require(validProbeUrl(raw) && Url(raw).parameters.isEmpty() && raw.endsWith('/')) {
        "Configure a public HTTPS fixture base ending in /; credentials/query/fragment are forbidden"
    }
    return raw
}

class HttpProbe(private val client: HttpClient) {
    suspend fun request(url: String): HttpProbeResult {
        if (!validProbeUrl(url)) return HttpProbeResult.Failed(HttpProbeError.Configuration)
        return try {
            val response = client.get(url) { accept(ContentType.Application.Json) }
            val failure = when (response.status.value) {
                200 -> null
                401 -> HttpProbeError.Unauthorized
                403 -> HttpProbeError.Forbidden
                429 -> HttpProbeError.RateLimited
                else -> HttpProbeError.HttpFailure
            }
            if (failure != null) return HttpProbeResult.Failed(failure)
            val root = Json.parseToJsonElement(response.bodyAsText()) as? JsonObject
            val args = root?.get("args") as? JsonObject
            val values = args?.get("sw014") as? JsonArray
            val marker = values?.singleOrNull() as? JsonPrimitive
            if (marker?.isString == true && marker.content == "ok") HttpProbeResult.Ready(marker.content)
            else HttpProbeResult.Failed(HttpProbeError.InvalidResponse)
        } catch (_: HttpRequestTimeoutException) {
            HttpProbeResult.Failed(HttpProbeError.Timeout)
        } catch (cancelled: CancellationException) {
            throw cancelled // Navigation/caller cancellation is never a successful or retryable response.
        } catch (_: IllegalArgumentException) {
            HttpProbeResult.Failed(HttpProbeError.InvalidResponse)
        } catch (_: Throwable) {
            // Ktor 3.6.2 wraps rejected JS/Wasm Fetch promises in Error, not Exception.
            // Browsers hide DNS/TLS/CORS details; never expose exception text/URLs/payloads.
            HttpProbeResult.Failed(HttpProbeError.Network)
        }
    }
}

/** Reviewed test resource table; no raw backend English is used as Persian UI copy. */
object HttpProbeCopy {
    fun message(key: HttpProbeError, persian: Boolean): String = when (key) {
        HttpProbeError.Configuration -> if (persian) "پیکربندی اتصال معتبر نیست." else "The connection configuration is invalid."
        HttpProbeError.Unauthorized -> if (persian) "برای ادامه وارد حساب شوید." else "Sign in to continue."
        HttpProbeError.Forbidden -> if (persian) "اجازهٔ دسترسی ندارید." else "You do not have permission to access this resource."
        HttpProbeError.RateLimited -> if (persian) "درخواست‌ها بیش از حد مجاز است؛ کمی بعد تلاش کنید." else "Too many requests. Try again later."
        HttpProbeError.HttpFailure -> if (persian) "درخواست انجام نشد؛ دوباره تلاش کنید." else "The request could not be completed. Try again."
        HttpProbeError.InvalidResponse -> if (persian) "پاسخ سرویس قابل پردازش نیست." else "The service response could not be read."
        HttpProbeError.Timeout -> if (persian) "مهلت اتصال پایان یافت؛ دوباره تلاش کنید." else "The request timed out. Try again."
        HttpProbeError.Network -> if (persian) "اتصال برقرار نشد؛ شبکه را بررسی کنید." else "Unable to connect. Check your network."
    }
}
