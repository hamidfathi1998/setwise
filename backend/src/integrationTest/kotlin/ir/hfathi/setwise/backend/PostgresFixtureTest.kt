package ir.hfathi.setwise.backend

import com.github.dockerjava.api.exception.NotFoundException
import com.github.dockerjava.api.model.ExposedPort
import ir.hfathi.setwise.backend.fixtures.IsolatedPostgres
import ir.hfathi.setwise.backend.fixtures.TestInputs
import java.math.BigDecimal
import java.sql.Connection
import java.sql.SQLException
import java.time.Clock
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.junit.Test
import org.testcontainers.DockerClientFactory
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class PostgresFixtureTest {
    @Test(timeout = 180_000)
    fun realMigrationsAndRuntimePermissionsUseOnlyAnEphemeralLoopbackDatabase() {
        IsolatedPostgres.open().use { fixture ->
            fixture.connection().use { connection ->
                assertEquals("setwise_runtime", scalar(connection, "SELECT current_user"))
                assertEquals("UTC", scalar(connection, "SHOW timezone"))
                assertEquals("UTF8", scalar(connection, "SHOW server_encoding"))
                assertEquals(0, count(connection))
                assertFailsWith<SQLException> {
                    connection.createStatement().use { it.execute("CREATE TABLE setwise.denied(id integer)") }
                }
                assertFailsWith<SQLException> {
                    scalar(connection, "SELECT count(*) FROM setwise_migrations.flyway_schema_history")
                }
            }
            fixture.schemaConnection().use { connection ->
                assertEquals("setwise_migrator", scalar(connection, "SELECT current_user"))
                assertEquals("UTC", scalar(connection, "SHOW timezone"))
                assertEquals("1", scalar(connection, "SELECT version FROM setwise_migrations.flyway_schema_history WHERE success"))
            }
            val details = DockerClientFactory.instance().client().inspectContainerCmd(fixture.containerId).exec()
            val bindings = details.networkSettings.ports.bindings[ExposedPort(5432)]
            assertNotNull(bindings)
            assertTrue(bindings.isNotEmpty())
            assertTrue(bindings.all { it.hostIp == "127.0.0.1" })
            assertEquals("rw", details.hostConfig.tmpFs?.get("/var/lib/postgresql/data"))
            assertTrue(details.hostConfig.binds.orEmpty().isEmpty())
        }
    }

    @Test(timeout = 180_000)
    fun rollbackRemovesSuccessfulWritesAndAssertionFailures() {
        IsolatedPostgres.open().use { fixture ->
            val firstConnection = fixture.rollback { connection ->
                insert(connection, fixture.inputs, "successful transaction")
                assertEquals(1, count(connection))
                connection
            }
            assertTrue(firstConnection.isClosed)
            fixture.connection().use { assertEquals(0, count(it)) }
            assertFailsWith<AssertionError> {
                fixture.rollback { connection ->
                    insert(connection, fixture.inputs, "assertion failure")
                    assertEquals(1, count(connection))
                    throw AssertionError("Synthetic test failure")
                }
            }
            fixture.connection().use { assertEquals(0, count(it)) }
        }
    }

    @Test(timeout = 180_000)
    fun constraintFailureRollsBackTheWholeTransactionAndTheFixtureRecovers() {
        IsolatedPostgres.open().use { fixture ->
            val inputs = TestInputs(nextId = { UUID(0, 1) })
            val failure = assertFailsWith<SQLException> {
                fixture.rollback { connection ->
                    insert(connection, inputs, "first row")
                    insert(connection, inputs, "duplicate identifier")
                }
            }
            assertEquals("23505", failure.sqlState)
            fixture.connection().use { connection ->
                assertEquals(0, count(connection))
                insert(connection, inputs, "recovered")
                assertEquals(1, count(connection))
            }
        }
    }

    @Test(timeout = 180_000)
    fun injectedTimeIdsAndUnicodeRoundTripIndependentlyOfTheJvmLocale() {
        assertEquals("fa", Locale.getDefault().language)
        assertEquals(ZoneId.of("Asia/Tehran"), ZoneId.systemDefault())
        val instant = Instant.parse("2026-06-07T08:09:10Z")
        val id = UUID.fromString("12345678-1234-5678-9abc-123456789abc")
        val inputs = TestInputs(Clock.fixed(instant, ZoneId.of("Asia/Tehran"))) { id }
        IsolatedPostgres.open(inputs).use { fixture ->
            fixture.connection().use { connection ->
                insert(connection, fixture.inputs, UNICODE)
                connection.createStatement().use { statement ->
                    statement.executeQuery("SELECT id, occurred_at, amount, content FROM setwise.fixture_records").use { rows ->
                        assertTrue(rows.next())
                        assertEquals(id, rows.getObject("id", UUID::class.java))
                        assertEquals(instant, rows.getObject("occurred_at", OffsetDateTime::class.java).toInstant())
                        assertEquals(BigDecimal("12.50"), rows.getBigDecimal("amount"))
                        assertEquals(UNICODE, rows.getString("content"))
                        assertFalse(rows.next())
                    }
                }
            }
        }
    }

    @Test(timeout = 300_000)
    fun parallelFixturesCanCommitTheSameIdWithoutSeeingEachOthersData() {
        val ready = CountDownLatch(2)
        val release = CountDownLatch(1)
        Executors.newFixedThreadPool(2).use { executor ->
            val futures = listOf("coach A / مربی الف", "coach B / مربی ب").map { value ->
                executor.submit(Callable {
                    IsolatedPostgres.open().use { fixture ->
                        val id = fixture.containerId
                        fixture.connection().use { connection ->
                            insert(connection, fixture.inputs, value)
                            ready.countDown()
                            assertTrue(release.await(90, TimeUnit.SECONDS), "Parallel fixture was not released")
                            assertEquals(1, count(connection))
                            assertEquals(value, scalar(connection, "SELECT content FROM setwise.fixture_records"))
                        }
                        id
                    }
                })
            }
            try {
                assertTrue(ready.await(180, TimeUnit.SECONDS), "Both fixtures must be live at the same time")
            } finally {
                release.countDown()
            }
            val ids = futures.map { it.get(60, TimeUnit.SECONDS) }
            assertNotEquals(ids[0], ids[1])
            ids.forEach(::assertContainerRemoved)
        }
    }

    @Test(timeout = 300_000)
    fun closingAfterFailureRemovesCommittedDataAndARepeatStartsEmpty() {
        val fixture = IsolatedPostgres.open()
        val id = fixture.containerId
        assertFailsWith<IllegalStateException> {
            fixture.use {
                it.connection().use { connection ->
                    insert(connection, it.inputs, "committed before failure")
                    assertEquals(1, count(connection))
                }
                throw IllegalStateException("Synthetic test failure")
            }
        }
        assertContainerRemoved(id)
        fixture.close() // Repeated cleanup is safe.
        IsolatedPostgres.open().use { repeated ->
            assertNotEquals(id, repeated.containerId)
            repeated.connection().use { connection ->
                assertEquals(0, count(connection))
                insert(connection, repeated.inputs, UNICODE)
                assertEquals(UUID(0, 1).toString(), scalar(connection, "SELECT id::text FROM setwise.fixture_records"))
            }
        }
    }

    private fun assertContainerRemoved(id: String) {
        assertFailsWith<NotFoundException> {
            DockerClientFactory.instance().client().inspectContainerCmd(id).exec()
        }
    }

    private fun insert(connection: Connection, inputs: TestInputs, value: String) {
        connection.prepareStatement("INSERT INTO setwise.fixture_records(id, occurred_at, amount, content) VALUES (?, ?, ?, ?)").use { statement ->
            statement.setObject(1, inputs.nextId())
            statement.setObject(2, OffsetDateTime.ofInstant(inputs.clock.instant(), ZoneOffset.UTC))
            statement.setBigDecimal(3, BigDecimal("12.50"))
            statement.setString(4, value)
            assertEquals(1, statement.executeUpdate())
        }
    }

    private fun count(connection: Connection): Int = scalar(connection, "SELECT count(*) FROM setwise.fixture_records").toInt()

    private fun scalar(connection: Connection, query: String): String = connection.createStatement().use { statement ->
        statement.executeQuery(query).use { rows ->
            assertTrue(rows.next())
            val value = rows.getString(1)
            assertFalse(rows.next())
            value
        }
    }

    companion object {
        private const val UNICODE = "تمرین ۱۲ / Workout 12 — نام کاربر بدون ترجمه"
    }
}
