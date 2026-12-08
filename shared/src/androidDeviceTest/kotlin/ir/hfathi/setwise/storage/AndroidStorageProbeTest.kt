package ir.hfathi.setwise.storage

import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteConstraintException
import android.database.sqlite.SQLiteReadOnlyDatabaseException
import android.database.sqlite.SQLiteCantOpenDatabaseException
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import org.junit.Test

internal class AndroidProbeSql(file: File, readOnly: Boolean = false) : NativeProbeSql {
    private val database = if (readOnly) SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
        else SQLiteDatabase.openOrCreateDatabase(file, null)
    init {
        database.execSQL("PRAGMA foreign_keys = ON")
        database.rawQuery("PRAGMA busy_timeout = 200", null).use { it.moveToFirst() }
    }
    override fun execute(sql: String, values: List<String>) = database.execSQL(sql, values.toTypedArray())
    override fun query(sql: String, values: List<String>): List<List<String>> = database.rawQuery(sql, values.toTypedArray()).use { cursor ->
        buildList { while (cursor.moveToNext()) add((0 until cursor.columnCount).map { cursor.getString(it) ?: "" }) }
    }
    override fun transaction(work: () -> Unit) {
        database.beginTransaction()
        try { work(); database.setTransactionSuccessful() }
        finally { database.endTransaction() }
    }
    override fun close() = database.close()
    override fun classify(error: Throwable): NativeProbeError = when {
        !database.isOpen -> NativeProbeError.Closed
        error is SQLiteConstraintException -> NativeProbeError.Constraint
        error is SQLiteReadOnlyDatabaseException -> NativeProbeError.ReadOnly
        else -> NativeProbeError.Other
    }
}

class AndroidStorageProbeTest {
    private fun fixture(): (Boolean) -> NativeProbeSql {
        val context = InstrumentationRegistry.getInstrumentation().context
        val file = File(context.cacheDir, "sw013-${UUID.randomUUID()}.sqlite")
        return { readOnly -> AndroidProbeSql(file, readOnly) }
    }
    @Test fun migrationAndReopen() = NativeProbeChecks.migrationAndReopen(fixture())
    @Test fun transactionRollback() = NativeProbeChecks.transactionRollback(fixture())
    @Test fun failedMigrationRollback() = NativeProbeChecks.failedMigrationRollback(fixture())
    @Test fun invalidDataAndForeignAccount() = NativeProbeChecks.invalidDataAndForeignAccount(fixture())
    @Test fun accountsAndPreferences() = NativeProbeChecks.accountsAndPreferences(fixture())
    @Test fun readonlyAndClosedDriver() = NativeProbeChecks.readonlyAndClosedDriver(fixture())
    @Test fun downgradeIsNotDestructive() = NativeProbeChecks.downgradeIsNotDestructive(fixture())
    @Test fun missingReadonlyDatabaseIsARealDriverError() {
        val path = File(InstrumentationRegistry.getInstrumentation().context.cacheDir, "sw013-absent-${UUID.randomUUID()}.sqlite")
        val failure = assertFails { AndroidProbeSql(path, true) }
        assertTrue(failure is SQLiteCantOpenDatabaseException)
        assertTrue(!path.exists())
    }
}

/** External evidence runs write/read as separate instrumentation processes. */
class AndroidStorageProcessProbe {
    @Test fun processBoundary() {
        val args = InstrumentationRegistry.getArguments()
        val phase = args.getString("sw013Phase") ?: "roundtrip"
        val runId = args.getString("sw013RunId") ?: UUID.randomUUID().toString()
        require(runId.matches(Regex("[a-zA-Z0-9-]{1,80}")))
        val file = File(InstrumentationRegistry.getInstrumentation().context.filesDir, "sw013-process-$runId.sqlite")
        val pid = android.os.Process.myPid().toString()
        if (phase in listOf("write", "roundtrip")) {
            check(!file.exists())
            AndroidProbeSql(file).closing { db ->
                NativeProbeSchema.migrate(db); NativeProbeSchema.seed(db)
                db.execute("CREATE TABLE process_marker (writer_pid TEXT NOT NULL)")
                db.execute("INSERT INTO process_marker VALUES (?)", listOf(pid))
            }
        }
        if (phase in listOf("read", "roundtrip")) {
            check(file.exists())
            AndroidProbeSql(file).closing { db ->
                assertEquals(2, NativeProbeSchema.version(db))
                assertEquals(listOf(listOf("8", "12.5", NativeProbeSchema.timestamp)), NativeProbeSchema.session(db))
                assertEquals(NativeProbeSchema.title, db.query("SELECT title FROM program_metadata").single().single())
                val writer = db.query("SELECT writer_pid FROM process_marker").single().single()
                if (phase == "read") assertNotEquals(writer, pid)
                println("SW013_ANDROID_PROCESS phase=$phase writer=$writer reader=$pid sqlite=${db.query("SELECT sqlite_version()").single().single()}")
                android.util.Log.i("SetWiseStorageProbe", "phase=$phase writer=$writer reader=$pid sqlite=${db.query("SELECT sqlite_version()").single().single()}")
            }
        }
        require(phase in listOf("write", "read", "roundtrip"))
        println("SW013_ANDROID_PID=$pid")
        android.util.Log.i("SetWiseStorageProbe", "phase=$phase pid=$pid run=$runId")
    }
}
