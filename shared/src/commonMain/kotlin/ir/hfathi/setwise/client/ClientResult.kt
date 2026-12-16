package ir.hfathi.setwise.client

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

sealed interface ClientResult<out T> {
    data class Success<T>(val value: T) : ClientResult<T>
    data class Failure(val error: ClientError) : ClientResult<Nothing>
}

/** Adapters classify expected failures without retaining response bodies or exception causes. */
class ClientOperationException(val error: ClientError) : Exception(error.name)

/** One invocation, no automatic retry. Cancellation and fatal errors propagate. */
suspend fun <T> clientResult(operation: suspend () -> T): ClientResult<T> = try {
    currentCoroutineContext().ensureActive()
    val value = operation()
    currentCoroutineContext().ensureActive()
    ClientResult.Success(value)
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (expected: ClientOperationException) {
    currentCoroutineContext().ensureActive()
    ClientResult.Failure(expected.error)
} catch (_: Exception) {
    currentCoroutineContext().ensureActive()
    ClientResult.Failure(ClientError.UNKNOWN)
}
