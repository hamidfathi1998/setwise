package ir.hfathi.setwise.storage

import java.io.File
import java.nio.file.Files
import java.sql.DriverManager
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import org.sqlite.SQLiteConfig
import org.sqlite.SQLiteException

internal class JdbcProbeSql(file: File, readOnly: Boolean = false) : NativeProbeSql {
    private val config = SQLiteConfig().apply { setReadOnly(readOnly); enforceForeignKeys(true); setBusyTimeout(200) }
    private val connection = DriverManager.getConnection("jdbc:sqlite:${file.absolutePath}", config.toProperties())

    override fun execute(sql: String, values: List<String>) {
        connection.prepareStatement(sql).use { statement ->
            values.forEachIndexed { index, value -> statement.setString(index + 1, value) }
            // SQLite DDL with CHECK validation may expose result columns; execute handles both.
            statement.execute()
        }
    }

    override fun query(sql: String, values: List<String>): List<List<String>> = connection.prepareStatement(sql).use { statement ->
        values.forEachIndexed { index, value -> statement.setString(index + 1, value) }
        statement.executeQuery().use { result ->
            buildList { while (result.next()) add((1..result.metaData.columnCount).map { result.getString(it) ?: "" }) }
        }
    }

    override fun transaction(work: () -> Unit) {
        connection.autoCommit = false
        try { work(); connection.commit() }
        catch (error: Throwable) { connection.rollback(); throw error }
        finally { connection.autoCommit = true }
    }
    override fun close() = connection.close()
    override fun classify(error: Throwable): NativeProbeError = when {
        connection.isClosed -> NativeProbeError.Closed
        error is SQLiteException && (error.resultCode.code and 255) == 19 -> NativeProbeError.Constraint
        error is SQLiteException && (error.resultCode.code and 255) == 8 -> NativeProbeError.ReadOnly
        else -> NativeProbeError.Other
    }
}

class JdbcStorageProbeTest {
    private fun fixture(): (Boolean) -> NativeProbeSql {
        val file = Files.createTempDirectory("setwise-sw013-").resolve("probe.sqlite").toFile()
        return { readOnly -> JdbcProbeSql(file, readOnly) }
    }

    @Test fun migrationAndReopen() = NativeProbeChecks.migrationAndReopen(fixture())
    @Test fun transactionRollback() = NativeProbeChecks.transactionRollback(fixture())
    @Test fun failedMigrationRollback() = NativeProbeChecks.failedMigrationRollback(fixture())
    @Test fun invalidDataAndForeignAccount() = NativeProbeChecks.invalidDataAndForeignAccount(fixture())
    @Test fun accountsAndPreferences() = NativeProbeChecks.accountsAndPreferences(fixture())
    @Test fun readonlyAndClosedDriver() = NativeProbeChecks.readonlyAndClosedDriver(fixture())
    @Test fun downgradeIsNotDestructive() = NativeProbeChecks.downgradeIsNotDestructive(fixture())

    @Test fun missingReadonlyDatabaseIsARealDriverError() {
        val path = Files.createTempDirectory("setwise-sw013-missing-").resolve("absent.sqlite").toFile()
        val failure = assertFails { JdbcProbeSql(path, true) }
        assertTrue(failure is SQLiteException && (failure.resultCode.code and 255) == 14)
        assertTrue(!path.exists())
    }

    @Test fun separateJvmProcessesPreserveCommittedState() {
        val file = Files.createTempDirectory("setwise-sw013-process-").resolve("probe.sqlite").toFile()
        val classpath = System.getProperty("setwise.storageProbe.classpath") ?: error("Missing actual test classpath")
        fun run(phase: String): String {
            val process = ProcessBuilder(File(System.getProperty("java.home"), "bin/java").absolutePath,
                "-cp", classpath, NativeStorageProcessProbe::class.java.name, phase, file.absolutePath).redirectErrorStream(true).start()
            val exited = process.waitFor(20, TimeUnit.SECONDS)
            if (!exited) process.destroyForcibly()
            assertTrue(exited, "Fixture child JVM deadline")
            val output = process.inputStream.bufferedReader().readText()
            assertEquals(0, process.exitValue(), output)
            return output
        }
        val writer = run("write")
        val reader = run("read")
        val writerPid = writer.substringAfter("SW013_PID=").substringBefore('\n').trim()
        val readerPid = reader.substringAfter("SW013_PID=").substringBefore('\n').trim()
        assertNotEquals(writerPid, readerPid)
        println("SW013_JVM_PROCESS writer=$writerPid reader=$readerPid")
        JdbcProbeSql(file).closing { db -> println("SW013_JVM_SQLITE=${db.query("SELECT sqlite_version()").single().single()}") }
    }
}

object NativeStorageProcessProbe {
    @JvmStatic fun main(args: Array<String>) {
        JdbcProbeSql(File(args[1])).closing { db ->
            if (args[0] == "write") { NativeProbeSchema.migrate(db); NativeProbeSchema.seed(db) }
            else {
                check(args[0] == "read")
                check(NativeProbeSchema.version(db) == 2)
                check(NativeProbeSchema.session(db) == listOf(listOf("8", "12.5", NativeProbeSchema.timestamp)))
                check(db.query("SELECT title FROM program_metadata").single().single() == NativeProbeSchema.title)
            }
        }
        println("SW013_PID=${ProcessHandle.current().pid()}")
    }
}
