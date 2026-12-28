@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package ir.hfathi.setwise

import ir.hfathi.setwise.resources.LanguageStore
import ir.hfathi.setwise.resources.UiLanguage
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.js.JsAny
import kotlin.js.JsException
import kotlin.js.js

/** One origin-local, versioned database for non-secret device preferences on JS and Wasm. */
internal object BrowserLanguageStore : LanguageStore {
    private const val STORE = "preferences"
    private const val KEY = "language"

    override suspend fun read(): String? {
        var tag: String? = null
        transact("readonly") { store ->
            val request = store.getAll(KEY, 1)
            request.onsuccess = { tag = readTag(request) }
        }
        return tag
    }

    override suspend fun write(language: UiLanguage) = transact("readwrite") { it.put(language.tag, KEY) }

    private suspend fun transact(mode: String, issue: (ObjectStore) -> Unit) {
        // An unresponsive backend must not hold first content or the save queue indefinitely.
        withTimeoutOrNull(3_000) {
            suspendCancellableCoroutine<Unit> { continuation ->
                fun fail() {
                    if (continuation.isActive) continuation.resumeWithException(IllegalStateException())
                }
                val open = try {
                    openPreferences()
                } catch (_: JsException) {
                    fail()
                    return@suspendCancellableCoroutine
                }
                var active: Transaction? = null
                continuation.invokeOnCancellation { active?.cancel() }
                open.onerror = ::fail
                open.onblocked = ::fail
                open.onupgradeneeded = {
                    active = open.transaction
                    try {
                        if (continuation.isActive) open.result.createObjectStore(STORE) else active?.cancel()
                    } catch (_: JsException) {
                        active?.cancel()
                        fail()
                    }
                }
                open.onsuccess = {
                    val db = open.result
                    try {
                        if (continuation.isActive) {
                            val transaction = db.transaction(STORE, mode)
                            active = transaction
                            transaction.onabort = ::fail
                            // A successful request can still be rolled back, for example at quota.
                            transaction.oncomplete = { if (continuation.isActive) continuation.resume(Unit) }
                            issue(transaction.objectStore(STORE))
                        }
                    } catch (_: JsException) {
                        active?.cancel()
                        fail()
                    } finally {
                        // IndexedDB finishes outstanding transactions before closing the connection.
                        db.close()
                    }
                }
            }
        } ?: throw IllegalStateException()
    }
}

// kotlinx-browser 0.5.0 has no IndexedDB declarations. Bind only the operations used above.
private fun openPreferences(): OpenRequest = js("window.indexedDB.open('setwise-preferences', 1)")

// Distinguish a missing row from a stored null, object or invalid string without coercing it.
private fun readTag(request: ReadRequest): String? = js(
    "request.result.length === 0 ? null : (typeof request.result[0] === 'string' && request.result[0].length === 2 ? request.result[0] : '')",
)

private external interface OpenRequest : JsAny {
    val result: Database
    val transaction: Transaction?
    var onupgradeneeded: () -> Unit
    var onsuccess: () -> Unit
    var onerror: () -> Unit
    var onblocked: () -> Unit
}

private external interface Database : JsAny {
    fun createObjectStore(name: String)
    fun transaction(name: String, mode: String): Transaction
    fun close()
}

private external interface Transaction : JsAny {
    var onabort: () -> Unit
    var oncomplete: () -> Unit
    fun objectStore(name: String): ObjectStore
    fun abort()
}

private fun Transaction.cancel() {
    try {
        abort()
    } catch (_: JsException) {
        // A transaction already committing or finished cannot be aborted.
    }
}

private external interface ObjectStore : JsAny {
    fun put(value: String, key: String)
    fun getAll(key: String, limit: Int): ReadRequest
}

private external interface ReadRequest : JsAny {
    var onsuccess: () -> Unit
}
