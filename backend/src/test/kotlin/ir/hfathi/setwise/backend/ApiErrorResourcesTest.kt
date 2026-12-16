package ir.hfathi.setwise.backend

import ir.hfathi.setwise.contract.ApiErrorCode
import ir.hfathi.setwise.contract.FieldCode
import ir.hfathi.setwise.contract.FieldPath
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ApiErrorResourcesTest {
    @Test
    fun clientTransportFailuresHaveBothTranslationsAndUnconfirmedOutcomeCopy() {
        val resources = Json.parseToJsonElement(requireNotNull(javaClass.getResource("/api-errors.json")).readText()).jsonObject
        val client = resources.getValue("clientErrors").jsonObject
        assertEquals(setOf("NETWORK", "TIMEOUT", "INVALID_RESPONSE", "UNKNOWN"), client.keys)
        for ((code, value) in client) {
            val pair = value.jsonObject
            assertEquals(setOf("en", "fa"), pair.keys, code)
            assertTrue(pair.getValue("en").jsonPrimitive.content.contains("Your action is not confirmed."), code)
            assertTrue(pair.getValue("fa").jsonPrimitive.content.contains("انجام کار شما تأیید نشده است."), code)
        }
    }

    @Test
    fun everyWireCodeAndPathHasBothClientTranslationsAndASafeFallback() {
        val text = requireNotNull(javaClass.getResource("/api-errors.json")).readText()
        val resources = Json.parseToJsonElement(text).jsonObject
        assertEquals("INTERNAL_ERROR", resources.getValue("fallback").jsonPrimitive.content)
        val expected = mapOf(
            "errors" to ApiErrorCode.entries.map { it.name },
            "fields" to FieldCode.entries.map { it.name },
            "paths" to FieldPath.entries.map { it.wire },
        )
        for ((group, keys) in expected) {
            val translations = resources.getValue(group).jsonObject
            assertEquals(keys.toSet(), translations.keys)
            for ((key, entry) in translations) {
                val pair = entry.jsonObject
                assertEquals(setOf("en", "fa"), pair.keys, key)
                assertTrue(pair.getValue("en").jsonPrimitive.content.any { it in 'a'..'z' }, key)
                assertTrue(pair.getValue("fa").jsonPrimitive.content.any { it in 'آ'..'ی' }, key)
            }
        }
    }
}
