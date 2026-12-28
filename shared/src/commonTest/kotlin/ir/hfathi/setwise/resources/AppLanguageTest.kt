package ir.hfathi.setwise.resources

import ir.hfathi.setwise.resources.UiLanguage.English
import ir.hfathi.setwise.resources.UiLanguage.Persian
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class AppLanguageTest {
    private class Store(var saved: String? = null) : LanguageStore {
        var reads = 0
        val attempts = mutableListOf<String>()
        var beforeRead: suspend () -> Unit = {}
        var beforeWrite: suspend () -> Unit = {}

        override suspend fun read(): String? {
            reads++
            beforeRead()
            return saved
        }

        override suspend fun write(language: UiLanguage) {
            attempts += language.tag
            beforeWrite()
            saved = language.tag
        }
    }

    @Test
    fun onlyWholePersianSystemTagsSelectPersian() {
        for (tag in listOf("fa", "fa-IR", "fa-AF", "FA_ir", "fa-Arab-IR", "fa-419", "fa-IR-u-nu-latn", "fa-x-test",
            "fa-IR-rozaj-biske-u-nu-latn-t-en-x-u-u", "fa-IR-1996")) {
            assertEquals(Persian, AppLanguage.fromSystem(tag), tag)
        }
        for (tag in listOf(null, "", "en-GB", "ar-IR", "de-DE", "not_fa_locale!", "farsi", "fa-!", "fa_", "fa--IR",
            "fa-A", "fa-1234x6789", "fa-u", "fa-IR-x", "fa-IR-US", "fa-۱۲۳", " fa", "fa\n",
            "fa-IR-u-nu-latn-U-ca-gregory", "fa-IR-rozaj-ROZAJ", "fa-Kr")) {
            assertEquals(English, AppLanguage.fromSystem(tag), tag)
        }
    }

    @Test
    fun firstLaunchFollowsTheCurrentSystemUntilExplicitSelectionAndRestart() = runTest {
        val store = Store()
        val app = AppLanguage(this, store)
        assertNull(app.choice)
        assertFailsWith<IllegalStateException> { app.select(English) }
        app.restore()
        val first = checkNotNull(app.choice)
        assertNull(first.warning)
        assertEquals(Persian, first.resolve("fa-IR"))
        assertEquals(English, first.resolve("de-DE"))
        assertTrue(store.attempts.isEmpty())
        for ((selected, system) in listOf(Persian to "en-US", English to "fa-AF")) {
            app.select(selected)
            assertEquals(selected.tag, store.saved)
            val restart = AppLanguage(this, store)
            restart.restore()
            restart.restore()
            val restored = checkNotNull(restart.choice)
            assertNull(restored.warning)
            assertEquals(selected, restored.resolve(system))
            assertEquals(selected, restored.resolve(null))
        }
        assertEquals(3, store.reads)
        assertEquals(listOf("fa", "en"), store.attempts)
    }

    @Test
    fun corruptOrDeniedReadsNeverWriteBackTheFallback() = runTest {
        for (value in listOf("fa-IR", "EN", "fa ", "ar", "", "فارسی", null)) {
            val store = Store(value)
            if (value == null) store.beforeRead = { error("denied") }
            val app = AppLanguage(this, store)
            app.restore()
            val choice = checkNotNull(app.choice)
            assertEquals(UiText.LanguageReadFailure, choice.warning)
            assertEquals(Persian, choice.resolve("fa-IR"))
            assertEquals(English, choice.resolve("fr"))
            assertEquals(value, store.saved)
            assertTrue(store.attempts.isEmpty())
        }
    }

    @Test
    fun deniedSaveIsSessionOnlyUntilTheUserRetries() = runTest {
        val store = Store("en")
        val app = AppLanguage(this, store)
        app.restore()
        store.beforeWrite = { error("read only") }
        app.select(Persian)
        assertEquals(Persian, app.choice?.resolve("en"))
        assertEquals(UiText.LanguageSaveFailure, app.choice?.warning)
        assertEquals("en", store.saved)
        store.beforeWrite = {}
        app.select(Persian)
        assertNull(app.choice?.warning)
        assertEquals("fa", store.saved)
        assertEquals(listOf("fa", "fa"), store.attempts)
    }

    @Test
    fun queuedTapsCommitInOrderAndStaleFailureCannotChangeTheLatestChoice() = runTest {
        val store = Store()
        val first = CompletableDeferred<Unit>()
        val second = CompletableDeferred<Unit>()
        store.beforeWrite = {
            when (store.attempts.size) {
                1 -> { first.await(); error("stale") }
                2 -> second.await()
            }
        }
        val app = AppLanguage(this, store)
        app.restore()
        app.select(Persian)
        app.select(English)
        app.select(Persian)
        assertEquals(listOf("fa"), store.attempts)
        first.complete(Unit)
        testScheduler.runCurrent()
        assertEquals(listOf("fa", "en"), store.attempts)
        assertNull(app.choice?.warning)
        assertEquals(Persian, app.choice?.explicit)
        second.complete(Unit)
        testScheduler.runCurrent()
        assertEquals(listOf("fa", "en", "fa"), store.attempts)
        assertEquals("fa", store.saved)
    }

    @Test
    fun cancellationNeverBecomesAStorageWarningOrAnotherWrite() = runTest {
        val cancelled = CancellationException("cancelled")
        val store = Store("fa")
        val scope = CoroutineScope(coroutineContext + Job())
        val app = AppLanguage(scope, store)
        store.beforeRead = { throw cancelled }
        assertSame(cancelled, assertFailsWith<CancellationException> { app.restore() })
        assertNull(app.choice)
        val pending = CompletableDeferred<Unit>()
        store.beforeRead = { pending.await() }
        val loading = launch { app.restore() }
        val secondOwner = launch { app.restore() }
        testScheduler.runCurrent()
        assertNull(app.choice)
        pending.complete(Unit)
        loading.join()
        secondOwner.join()
        assertEquals(2, store.reads) // One cancelled read, one shared successful read.
        assertEquals(Persian, app.choice?.explicit)
        store.beforeWrite = { CompletableDeferred<Unit>().await() }
        app.select(English)
        app.select(Persian)
        scope.cancel()
        testScheduler.runCurrent()
        assertEquals(listOf("en"), store.attempts)
        assertEquals("fa", store.saved)
        assertNull(app.choice?.warning)
    }
}
