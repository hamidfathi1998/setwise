package ir.hfathi.setwise.backend

import ir.hfathi.setwise.contract.ApiErrorCode
import ir.hfathi.setwise.contract.ApiFailure
import ir.hfathi.setwise.contract.FieldCode
import ir.hfathi.setwise.contract.FieldError
import ir.hfathi.setwise.contract.FieldPath
import ir.hfathi.setwise.contract.PageRequest
import java.util.UUID
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

class PaginationTest {
    @Test
    fun firstPageUsesBoundedCanonicalLimitsWithoutLookingUpAPosition() {
        fun first(limits: List<String>?) = PageRequest.parse<Int>(limits, null) { fail("Unexpected lookup") }
        assertEquals(20, first(null).limit)
        assertNull(first(null).after)
        for (limit in 1..100) assertEquals(limit, first(listOf(limit.toString())).limit)
        for (limits in listOf(emptyList(), listOf("1", "2")) +
            listOf("", "01", "+1", "-1", " 1", "۱", "٢", "1.0", "1e2", "9".repeat(1024)).map(::listOf)) {
            val error = assertFailsWith<ApiFailure> { first(limits) }
            assertEquals(ApiErrorCode.VALIDATION_FAILED, error.code)
            assertEquals(FieldError(FieldPath.LIMIT, FieldCode.INVALID_VALUE), error.fields.single())
        }
        for (limit in listOf("0", "101", "999")) {
            val error = assertFailsWith<ApiFailure> { first(listOf(limit)) }
            assertEquals(FieldError(FieldPath.LIMIT, FieldCode.OUT_OF_RANGE), error.fields.single())
        }
    }

    @Test
    fun cursorSyntaxIsCheckedBeforeLookupAndUnknownHandlesFailClosed() {
        val token = "v1.12345678-1234-4000-8000-123456789abc"
        for (cursors in listOf(emptyList(), listOf(token, token)) + listOf(
            "", " ", "opaque", token.uppercase(), " $token", "$token/", token.replace("v1", "v2"),
            token.replace("4000", "1000"), token.replace("8000", "c000"), "۰۱", "x".repeat(4096),
        ).map(::listOf)) {
            val error = assertFailsWith<ApiFailure> {
                PageRequest.parse<Int>(null, cursors) { fail("Invalid syntax reached the resolver") }
            }
            assertEquals(ApiErrorCode.INVALID_CURSOR, error.code)
            assertEquals(FieldError(FieldPath.CURSOR, FieldCode.INVALID_VALUE), error.fields.single())
        }
        val lookup = mutableListOf<UUID>()
        val error = assertFailsWith<ApiFailure> {
            PageRequest.parse<Int>(null, listOf(token)) { id ->
                lookup.add(id)
                null
            }
        }
        assertEquals(listOf(UUID.fromString(token.drop(3))), lookup)
        assertEquals(ApiErrorCode.INVALID_CURSOR, error.code)
        assertEquals(FieldError(FieldPath.CURSOR, FieldCode.INVALID_VALUE), error.fields.single())
    }

    @Test
    fun continuationMustStillResolveWithinTheCurrentAccountAndFilter() {
        val positions = mutableMapOf<Triple<Int, String, UUID>, Int>()
        val first = PageRequest.parse<Int>(listOf("1"), null) { fail("Unexpected lookup") }
        val page = first.page(listOf(10, 20)) { id, row -> positions[Triple(1, "active", id)] = row }
        val token = assertNotNull(page.nextCursor)
        fun resume(account: Int, filter: String) = PageRequest.parse(null, listOf(token)) { id ->
            positions[Triple(account, filter, id)]
        }

        assertEquals(10, resume(1, "active").after)
        val otherAccount = assertFailsWith<ApiFailure> { resume(2, "active") }
        val otherFilter = assertFailsWith<ApiFailure> { resume(1, "all") }
        positions.clear()
        val expired = assertFailsWith<ApiFailure> { resume(1, "active") }
        for (error in listOf(otherAccount, otherFilter, expired)) {
            assertEquals(ApiErrorCode.INVALID_CURSOR, error.code)
            assertEquals(FieldError(FieldPath.CURSOR, FieldCode.INVALID_VALUE), error.fields.single())
        }
    }

    @Test
    fun continuationUsesLastVisibleRowAndNeverReturnsOrSkipsTheLookaheadRow() {
        val positions = mutableMapOf<UUID, Int>()
        val first = PageRequest.parse(listOf("2"), null, positions::get)
        val page = first.page(listOf(11, 13, 17)) { id, row -> positions[id] = row }
        assertEquals(listOf(11, 13), page.items)
        val token = assertNotNull(page.nextCursor)
        assertEquals("v1.${positions.keys.single()}", token)
        val next = PageRequest.parse(listOf("2"), listOf(token), positions::get)
        assertEquals(13, next.after)
        val end = next.page(listOf(17, 19)) { _, _ -> fail("Full final page issued a cursor") }
        assertEquals(listOf(11, 13, 17, 19), page.items + end.items)
        assertNull(end.nextCursor)
        val empty = next.page(emptyList<Int>()) { _, _ -> fail("Empty page issued a cursor") }
        assertTrue(empty.items.isEmpty())
        assertNull(empty.nextCursor)
        assertFailsWith<IllegalArgumentException> {
            first.page(listOf(1, 2, 3, 4)) { _, _ -> fail("Oversized fetch issued a cursor") }
        }
    }
}
