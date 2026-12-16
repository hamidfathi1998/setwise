package ir.hfathi.setwise.client

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

class ClientContractsTest {
    @Test
    fun everyApiCodeMapsToItsStableValueAndCategory() {
        val expected = mapOf(
            "INVALID_REQUEST" to ErrorCategory.Validation,
            "MALFORMED_JSON" to ErrorCategory.Validation,
            "INVALID_CURSOR" to ErrorCategory.Validation,
            "UNAUTHENTICATED" to ErrorCategory.Authentication,
            "FORBIDDEN" to ErrorCategory.Authorization,
            "NOT_FOUND" to ErrorCategory.Unavailable,
            "METHOD_NOT_ALLOWED" to ErrorCategory.Unavailable,
            "REVISION_CONFLICT" to ErrorCategory.Conflict,
            "PAYLOAD_TOO_LARGE" to ErrorCategory.Validation,
            "UNSUPPORTED_MEDIA_TYPE" to ErrorCategory.Validation,
            "VALIDATION_FAILED" to ErrorCategory.Validation,
            "RATE_LIMITED" to ErrorCategory.Unavailable,
            "INTERNAL_ERROR" to ErrorCategory.Unknown,
            "SERVICE_UNAVAILABLE" to ErrorCategory.Unavailable,
        )
        for ((wire, category) in expected) {
            val error = ClientError.fromApiCode(wire)
            assertEquals(wire, error.name)
            assertEquals(category, error.category)
            assertEquals("errors", error.resourceGroup)
        }
        assertEquals(expected.keys, ClientError.entries.filter { it.resourceGroup == "errors" }.map { it.name }.toSet())
    }

    @Test
    fun unknownMalformedAndClientOnlyCodesNeverBecomeServerMessages() {
        for (wire in listOf(null, "", "unauthenticated", " FORBIDDEN", "NETWORK", "UNKNOWN", "PRIVATE_SERVER_MESSAGE")) {
            assertSame(ClientError.UNKNOWN, ClientError.fromApiCode(wire))
        }
        assertEquals(ErrorCategory.Network, ClientError.NETWORK.category)
        assertEquals(ErrorCategory.Network, ClientError.TIMEOUT.category)
        assertEquals(ErrorCategory.Unknown, ClientError.INVALID_RESPONSE.category)
        assertEquals(ErrorCategory.Unknown, ClientError.UNKNOWN.category)
        for (error in listOf(ClientError.NETWORK, ClientError.TIMEOUT, ClientError.INVALID_RESPONSE, ClientError.UNKNOWN)) {
            assertEquals("clientErrors", error.resourceGroup)
        }
    }

    @Test
    fun successPreservesEmptyNullableAndAuthoredValuesWithOneInvocation() = runTest {
        var calls = 0
        val authored = listOf("برنامهٔ من / My plan", "id-۰۰۱۲")
        val success = clientResult { calls++; authored }
        assertEquals(1, calls)
        assertSame(authored, assertIs<ClientResult.Success<List<String>>>(success).value)
        assertEquals(ClientResult.Success(null), clientResult<String?> { null })
        assertEquals(ClientResult.Success(emptyList()), clientResult { emptyList<String>() })
    }

    @Test
    fun adaptersCanReturnEveryClassifiedFailureWithoutProseOrAutomaticRetries() = runTest {
        for (error in ClientError.entries) {
            var calls = 0
            val result = clientResult { calls++; throw ClientOperationException(error) }
            assertEquals(ClientResult.Failure(error), result)
            assertSame(error, assertIs<ClientResult.Failure>(result).error)
            assertEquals(error, ClientOperationException(error).error)
            assertEquals(error.name, ClientOperationException(error).message)
            assertEquals(1, calls)
        }
    }

    @Test
    fun unexpectedExceptionDetailsAndCausesDoNotEnterState() = runTest {
        val failure = clientResult { throw IllegalStateException("PRIVATE_BACKEND_BODY", IllegalArgumentException("PRIVATE_URL")) }
        assertEquals(ClientResult.Failure(ClientError.UNKNOWN), failure)
        assertFalse(failure.toString().contains("PRIVATE"))
    }

    @Test
    fun cancellationIdentityIsPreserved() = runTest {
        val cancellation = CancellationException("cancelled by caller")
        val thrown = assertFailsWith<CancellationException> { clientResult { throw cancellation } }
        assertSame(cancellation, thrown)
    }

    @Test
    fun cancellingPendingWorkRunsCleanupAndDoesNotReturnFailure() = runTest {
        val started = CompletableDeferred<Unit>()
        val cleaned = CompletableDeferred<Unit>()
        var returned = false
        val pending = async {
            clientResult {
                started.complete(Unit)
                try { awaitCancellation() } finally { cleaned.complete(Unit) }
            }
            returned = true
        }
        started.await()
        pending.cancelAndJoin()
        cleaned.await()
        assertTrue(pending.isCancelled)
        assertFalse(returned)
    }

    @Test
    fun cancelledContextCannotStartAnOperation() = runTest {
        var calls = 0
        val pending = async {
            currentCoroutineContext()[Job]!!.cancel()
            clientResult { calls++ }
        }
        assertFailsWith<CancellationException> { pending.await() }
        assertEquals(0, calls)
    }

    @Test
    fun cancellationWinsWhenAnAdapterReturnsOrThrowsAfterItsJobWasCancelled() = runTest {
        for (outcome in listOf("success", "expected", "unexpected")) {
            val pending = async {
                clientResult {
                    currentCoroutineContext()[Job]!!.cancel()
                    when (outcome) {
                        "expected" -> throw ClientOperationException(ClientError.NETWORK)
                        "unexpected" -> error("PRIVATE_ADAPTER_MESSAGE")
                        else -> "late response"
                    }
                }
            }
            assertFailsWith<CancellationException> { pending.await() }
        }
    }

    @Test
    fun fatalErrorsPropagateInsteadOfBeingPresentedAsOrdinaryFailures() = runTest {
        val fatal = object : Error("fatal sentinel") {}
        val thrown = assertFailsWith<Error> { clientResult<Unit> { throw fatal } }
        assertSame(fatal, thrown)
    }

    @Test
    fun loadingAndFailureRemainDistinctFromReadyEmptyData() {
        val idle: LoadState<List<String>> = LoadState.Idle
        val loading: LoadState<List<String>> = LoadState.Loading
        val empty: LoadState<List<String>> = LoadState.Ready(emptyList())
        val failed: LoadState<List<String>> = LoadState.Failed(ClientError.TIMEOUT)
        assertIs<LoadState.Idle>(idle)
        assertIs<LoadState.Loading>(loading)
        assertEquals(emptyList(), assertIs<LoadState.Ready<List<String>>>(empty).value)
        assertEquals(ClientError.TIMEOUT, assertIs<LoadState.Failed>(failed).error)
        assertEquals(4, listOf(idle, loading, empty, failed).toSet().size)
    }

    @Test
    fun repositoriesCanInjectAnInstantClockAndOpaqueIdsWithoutLocaleOrNormalization() {
        val now = Instant.parse("2026-01-02T00:00:00Z")
        val clock = object : Clock { override fun now() = now }
        val ids = IdGenerator { "id-۰۰۱۲" }
        fun record(clock: Clock, ids: IdGenerator) = clock.now() to ids.nextId()
        assertEquals(now to "id-۰۰۱۲", record(clock, ids))
    }

    @Test
    fun defaultIdGeneratorProducesCanonicalUuidV4() {
        val id = RandomIdGenerator.nextId()
        assertTrue(Regex("[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}").matches(id))
    }
}
