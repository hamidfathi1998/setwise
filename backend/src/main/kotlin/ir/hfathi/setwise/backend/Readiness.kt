package ir.hfathi.setwise.backend

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

/** Each adapter checks its actual required resource; no exception details enter HTTP or logs. */
fun interface DependencyCheck {
    suspend fun isAvailable(): Boolean
}

internal class Readiness(
    private val dependencies: List<DependencyCheck>,
    private val timeoutMillis: Long,
) {
    @Volatile
    private var acceptingTraffic = false

    fun started() {
        acceptingTraffic = true
    }

    fun stopping() {
        acceptingTraffic = false
    }

    suspend fun isReady(): Boolean {
        if (!acceptingTraffic) return false
        val available = withTimeoutOrNull(timeoutMillis) {
            for (dependency in dependencies) {
                val healthy = try {
                    dependency.isAvailable()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    false
                }
                if (!healthy) return@withTimeoutOrNull false
            }
            true
        } ?: false
        return acceptingTraffic && available
    }
}
