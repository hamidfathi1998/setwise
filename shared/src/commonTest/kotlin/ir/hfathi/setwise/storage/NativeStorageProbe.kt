package ir.hfathi.setwise.storage

import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertTrue

/** SW-013 test boundary only. Platform types never enter common production/domain code. */
interface NativeProbeSql {
    fun execute(sql: String, values: List<String> = emptyList())
    fun query(sql: String, values: List<String> = emptyList()): List<List<String>>
    fun transaction(work: () -> Unit)
    fun close()
    fun classify(error: Throwable): NativeProbeError
}

enum class NativeProbeError { Constraint, ReadOnly, Closed, Other }

inline fun <T> NativeProbeSql.closing(work: (NativeProbeSql) -> T): T = try { work(this) } finally { close() }

object NativeProbeSchema {
    const val title = "برنامهٔ نمونه / O'Brien"
    const val timestamp = "2026-12-07T00:00:00Z"

    fun version(db: NativeProbeSql) = db.query("PRAGMA user_version").single().single().toInt()

    fun migrate(db: NativeProbeSql, target: Int = 2, abortUpgrade: Boolean = false) {
        val old = version(db)
        require(target in 1..2 && old <= target) { "Fixture schema cannot be downgraded" }
        if (old == target) return
        db.transaction {
            if (old < 1) {
                db.execute("CREATE TABLE program_metadata (account_id TEXT NOT NULL, program_version_id TEXT NOT NULL, title TEXT NOT NULL, PRIMARY KEY(account_id, program_version_id))")
                db.execute("CREATE TABLE session_log (account_id TEXT NOT NULL, session_id TEXT NOT NULL, client_set_id TEXT NOT NULL, program_version_id TEXT NOT NULL, reps INTEGER NOT NULL CHECK(typeof(reps) = 'integer' AND reps >= 0), weight_kg TEXT NOT NULL, recorded_at TEXT NOT NULL, PRIMARY KEY(account_id, session_id, client_set_id), FOREIGN KEY(account_id, program_version_id) REFERENCES program_metadata(account_id, program_version_id))")
            }
            if (old < 2 && target == 2) {
                db.execute("ALTER TABLE session_log ADD COLUMN revision INTEGER NOT NULL DEFAULT 0 CHECK(revision >= 0)")
                db.execute("CREATE TABLE preferences (account_id TEXT PRIMARY KEY NOT NULL, language TEXT NOT NULL CHECK(language IN ('en', 'fa')), appearance TEXT NOT NULL CHECK(appearance IN ('light', 'dark', 'system')))")
            }
            if (abortUpgrade) error("Deliberate fixture migration abort")
            db.execute("PRAGMA user_version = $target")
        }
    }

    fun seed(db: NativeProbeSql, account: String = "fixture-a") {
        db.transaction {
            db.execute("INSERT INTO program_metadata VALUES (?, ?, ?)", listOf(account, "program-v1", title))
            db.execute("INSERT INTO session_log (account_id, session_id, client_set_id, program_version_id, reps, weight_kg, recorded_at) VALUES (?, ?, ?, ?, ?, ?, ?)",
                listOf(account, "session-1", "set-001", "program-v1", "8", "12.5", timestamp))
        }
    }

    fun session(db: NativeProbeSql, account: String = "fixture-a") = db.query(
        "SELECT reps, weight_kg, recorded_at FROM session_log WHERE account_id = ? ORDER BY client_set_id", listOf(account))
}

/** Same assertions run against each real platform driver; no database double. */
object NativeProbeChecks {
    fun migrationAndReopen(open: (Boolean) -> NativeProbeSql) {
        open(false).closing { db -> NativeProbeSchema.migrate(db, 1); NativeProbeSchema.seed(db) }
        open(false).closing { db ->
            NativeProbeSchema.migrate(db)
            assertEquals(2, NativeProbeSchema.version(db))
            assertEquals(listOf(listOf("8", "12.5", NativeProbeSchema.timestamp)), NativeProbeSchema.session(db))
            assertEquals(NativeProbeSchema.title, db.query("SELECT title FROM program_metadata").single().single())
            assertEquals("0", db.query("SELECT revision FROM session_log").single().single())
            NativeProbeSchema.migrate(db) // Idempotent reopen, not duplicate records.
        }
        open(false).closing { db -> assertEquals(1, NativeProbeSchema.session(db).size) }
    }

    fun transactionRollback(open: (Boolean) -> NativeProbeSql) {
        open(false).closing { db ->
            NativeProbeSchema.migrate(db); NativeProbeSchema.seed(db)
            val failure = assertFails {
                db.transaction {
                    db.execute("UPDATE program_metadata SET title = ?", listOf("MUST ROLL BACK"))
                    db.execute("INSERT INTO session_log SELECT * FROM session_log") // Real duplicate key.
                }
            }
            assertEquals(NativeProbeError.Constraint, db.classify(failure))
            assertEquals(NativeProbeSchema.title, db.query("SELECT title FROM program_metadata").single().single())
            assertEquals(1, NativeProbeSchema.session(db).size)
        }
    }

    fun failedMigrationRollback(open: (Boolean) -> NativeProbeSql) {
        open(false).closing { db ->
            NativeProbeSchema.migrate(db, 1); NativeProbeSchema.seed(db)
            assertFails { NativeProbeSchema.migrate(db, abortUpgrade = true) }
            assertEquals(1, NativeProbeSchema.version(db))
            assertTrue(db.query("SELECT name FROM sqlite_master WHERE name = 'preferences'").isEmpty())
            assertTrue(db.query("PRAGMA table_info(session_log)").none { it[1] == "revision" })
            assertEquals(listOf(listOf("8", "12.5", NativeProbeSchema.timestamp)), NativeProbeSchema.session(db))
            NativeProbeSchema.migrate(db)
            assertEquals(2, NativeProbeSchema.version(db))
        }
    }

    fun invalidDataAndForeignAccount(open: (Boolean) -> NativeProbeSql) {
        open(false).closing { db ->
            NativeProbeSchema.migrate(db); NativeProbeSchema.seed(db)
            for ((column, value) in listOf("reps" to "-1", "reps" to "8.5", "program_version_id" to "foreign-version")) {
                val failure = assertFails { db.execute("UPDATE session_log SET $column = ?", listOf(value)) }
                assertEquals(NativeProbeError.Constraint, db.classify(failure))
            }
            assertEquals(listOf(listOf("8", "12.5", NativeProbeSchema.timestamp)), NativeProbeSchema.session(db))
        }
    }

    fun accountsAndPreferences(open: (Boolean) -> NativeProbeSql) {
        open(false).closing { db ->
            NativeProbeSchema.migrate(db); NativeProbeSchema.seed(db); NativeProbeSchema.seed(db, "fixture-b")
            for ((language, appearance) in listOf("en" to "light", "fa" to "dark", "fa" to "system")) {
                db.execute("INSERT OR REPLACE INTO preferences VALUES (?, ?, ?)", listOf("fixture-a", language, appearance))
            }
            assertEquals(1, NativeProbeSchema.session(db, "fixture-a").size)
            assertEquals(1, NativeProbeSchema.session(db, "fixture-b").size)
            assertEquals(listOf(listOf("fa", "system")), db.query("SELECT language, appearance FROM preferences WHERE account_id = ?", listOf("fixture-a")))
            val failure = assertFails { db.execute("INSERT OR REPLACE INTO preferences VALUES (?, ?, ?)", listOf("fixture-a", "unsupported", "dark")) }
            assertEquals(NativeProbeError.Constraint, db.classify(failure))
            assertEquals("fa", db.query("SELECT language FROM preferences").single().single())
            assertEquals("12.5", NativeProbeSchema.session(db, "fixture-b").single()[1])
        }
    }

    fun readonlyAndClosedDriver(open: (Boolean) -> NativeProbeSql) {
        open(false).closing { db -> NativeProbeSchema.migrate(db); NativeProbeSchema.seed(db) }
        open(true).closing { db ->
            assertEquals(1, NativeProbeSchema.session(db).size)
            val failure = assertFails { db.execute("DELETE FROM session_log") }
            assertEquals(NativeProbeError.ReadOnly, db.classify(failure))
        }
        val closed = open(false)
        closed.close()
        val failure = assertFails { closed.query("SELECT * FROM session_log") }
        assertEquals(NativeProbeError.Closed, closed.classify(failure))
        open(false).closing { db -> assertEquals(1, NativeProbeSchema.session(db).size) }
    }

    fun downgradeIsNotDestructive(open: (Boolean) -> NativeProbeSql) {
        open(false).closing { db ->
            NativeProbeSchema.migrate(db); NativeProbeSchema.seed(db)
            assertFails { NativeProbeSchema.migrate(db, 1) }
            assertEquals(2, NativeProbeSchema.version(db))
            assertEquals(1, NativeProbeSchema.session(db).size)
        }
    }
}
