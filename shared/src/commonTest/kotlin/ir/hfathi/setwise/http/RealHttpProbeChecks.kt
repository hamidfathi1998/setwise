package ir.hfathi.setwise.http

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

object RealHttpProbeChecks {
    suspend fun successAndFailure(client: HttpClient, configuredBase: String) {
        val base = configuredProbeBase(configuredBase)
        val probe = HttpProbe(client)
        assertEquals(HttpProbeResult.Ready("ok"), probe.request(base + "get?sw014=ok"))
        assertEquals(HttpProbeResult.Failed(HttpProbeError.Unauthorized), probe.request(base + "status/401"))
        assertEquals(HttpProbeResult.Failed(HttpProbeError.Forbidden), probe.request(base + "status/403"))
        assertEquals(HttpProbeResult.Failed(HttpProbeError.RateLimited), probe.request(base + "status/429"))
        assertEquals(HttpProbeResult.Failed(HttpProbeError.InvalidResponse), probe.request(base + "html"))
        assertEquals(HttpProbeResult.Failed(HttpProbeError.HttpFailure), probe.request(base + "redirect/1"))
    }

    suspend fun timeout(client: HttpClient, configuredBase: String) {
        val base = configuredProbeBase(configuredBase)
        assertEquals(HttpProbeResult.Failed(HttpProbeError.Timeout), HttpProbe(client).request(base + "delay/3?sw014=ok"))
    }

    suspend fun browserCorsDenied(client: HttpClient, deniedUrl: String) {
        assertTrue(validProbeUrl(deniedUrl), "Configure a trusted-HTTPS URL that omits CORS permission")
        assertEquals(HttpProbeResult.Failed(HttpProbeError.Network), HttpProbe(client).request(deniedUrl))
    }

    suspend fun browserCredentials(include: HttpClient, omit: HttpClient, configuredBase: String) {
        val base = configuredProbeBase(configuredBase)
        // Synthetic session cookie only. Partitioned avoids weakening third-party cookie protections.
        val cookie = "sw014_session=fixture; Path=/; Secure; HttpOnly; SameSite=None; Partitioned"
        suspend fun set(value: String) = include.get(base + "response-headers") { parameter("Set-Cookie", value) }
        try {
            val response = set(cookie)
            assertEquals(200, response.status.value)
            assertNull(response.headers[HttpHeaders.SetCookie], "Fetch must not expose HttpOnly Set-Cookie to application code")
            val sent = (Json.parseToJsonElement(include.get(base + "cookies").bodyAsText()) as JsonObject)["cookies"] as JsonObject
            val absent = (Json.parseToJsonElement(omit.get(base + "cookies").bodyAsText()) as JsonObject)["cookies"] as JsonObject
            assertEquals(JsonPrimitive("fixture"), sent["sw014_session"])
            assertNull(absent["sw014_session"], "Public/omit client must not send the session cookie")
        } finally { set("sw014_session=; Path=/; Secure; HttpOnly; SameSite=None; Partitioned; Max-Age=0") }
    }
}
