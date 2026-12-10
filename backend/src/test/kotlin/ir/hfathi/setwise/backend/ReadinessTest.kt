package ir.hfathi.setwise.backend

import java.sql.SQLException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.runTest
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class ReadinessTest {
    @Test
    fun readinessStartsFalseAndStopsAcceptingTraffic() = runTest {
        val readiness = Readiness(emptyList(), 1000)
        assertFalse(readiness.isReady())
        readiness.started()
        assertTrue(readiness.isReady())
        readiness.stopping()
        assertFalse(readiness.isReady())
    }

    @Test
    fun requiredChecksMustAllPassAndRecoverWithoutRestarting() = runTest {
        var databaseAvailable = false
        var secondCalls = 0
        val readiness = Readiness(listOf(
            DependencyCheck { databaseAvailable },
            DependencyCheck { secondCalls++; true },
        ), 1000)
        readiness.started()
        assertFalse(readiness.isReady())
        assertEquals(0, secondCalls)
        databaseAvailable = true
        assertTrue(readiness.isReady())
        assertEquals(1, secondCalls)
    }

    @Test
    fun unavailableDatabaseExceptionsFailClosed() = runTest {
        val readiness = Readiness(listOf(DependencyCheck { throw SQLException("synthetic-private-connection") }), 1000)
        readiness.started()
        assertFalse(readiness.isReady())
    }

    @Test
    fun slowDependenciesTimeOutWithinTheTotalBudget() = runTest {
        val readiness = Readiness(listOf(DependencyCheck { awaitCancellation() }), 25)
        readiness.started()
        val before = testScheduler.currentTime
        assertFalse(readiness.isReady())
        assertEquals(25, testScheduler.currentTime - before)
    }

    @Test
    fun callerCancellationPropagates() = runTest {
        val cancellation = CancellationException("request cancelled")
        val readiness = Readiness(listOf(DependencyCheck { throw cancellation }), 1000)
        readiness.started()
        val thrown = assertFailsWith<CancellationException> { readiness.isReady() }
        assertEquals("request cancelled", thrown.message)
    }

    @Test
    fun shutdownDuringACheckCannotReturnReady() = runTest {
        val entered = CompletableDeferred<Unit>()
        val complete = CompletableDeferred<Boolean>()
        val readiness = Readiness(listOf(DependencyCheck { entered.complete(Unit); complete.await() }), 1000)
        readiness.started()
        val result = async { readiness.isReady() }
        entered.await()
        readiness.stopping()
        complete.complete(true)
        assertFalse(result.await())
    }
}
