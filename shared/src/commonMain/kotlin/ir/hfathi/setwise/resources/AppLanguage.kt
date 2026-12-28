package ir.hfathi.setwise.resources

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Null means absent. Failures throw; write returns only after the platform commits. */
interface LanguageStore {
    suspend fun read(): String?
    suspend fun write(language: UiLanguage)
}

class LanguageChoice internal constructor(val explicit: UiLanguage?, val warning: UiText? = null) {
    fun resolve(systemTag: String?): UiLanguage = explicit ?: AppLanguage.fromSystem(systemTag)
}

/** Owned by the UI thread. Previews without a store keep only a session choice. */
class AppLanguage(
    private val scope: CoroutineScope,
    private val store: LanguageStore? = null,
    initial: UiLanguage? = null,
) {
    private val storage = Mutex()
    var choice by mutableStateOf(if (store == null) LanguageChoice(initial) else null)
        private set

    /** Keep first content gated until the read completes. Never repair a failed read by writing. */
    suspend fun restore() = storage.withLock {
        if (store == null || choice != null) return@withLock
        val fallback = LanguageChoice(null, UiText.LanguageReadFailure)
        choice = try {
            when (store.read()) {
                null -> LanguageChoice(null)
                UiLanguage.English.tag -> LanguageChoice(UiLanguage.English)
                UiLanguage.Persian.tag -> LanguageChoice(UiLanguage.Persian)
                else -> fallback
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            fallback
        }
    }

    fun select(language: UiLanguage) {
        checkNotNull(choice) // No input until restoration completes.
        val requested = LanguageChoice(language)
        choice = requested
        if (store == null) return
        // Join the queue in tap order, even with a dispatching UI scope. A slow, failed
        // write must never attach a warning to a newer choice (including en → fa → en).
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                storage.withLock { store.write(language) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (choice === requested) choice = LanguageChoice(language, UiText.LanguageSaveFailure)
            }
        }
    }

    companion object {
        // Anchor both ends inside the pattern: JS otherwise accepts a shorter match
        // (e.g. fa-Ara in fa-Arab-IR) before Kotlin checks the matched length.
        private val persianTag = Regex(
            "^[fF][aA](?:-[a-zA-Z]{3}){0,3}(?:-[a-zA-Z]{4})?(?:-[a-zA-Z]{2}|-[0-9]{3})?" +
                "((?:-(?:[a-zA-Z0-9]{5,8}|[0-9][a-zA-Z0-9]{3}))*)" +
                "((?:-[0-9a-wy-zA-WY-Z](?:-[a-zA-Z0-9]{2,8})+)*)(?:-[xX](?:-[a-zA-Z0-9]{1,8})+)?$",
        )

        fun fromSystem(tag: String?): UiLanguage {
            val match = persianTag.matchEntire(tag.orEmpty().replace('_', '-')) ?: return UiLanguage.English
            // BCP 47 disallows duplicate variants and duplicate extension singletons.
            val (variants, extensions) = match.destructured
            val names = variants.lowercase().split('-')
            val keys = extensions.lowercase().split('-').filter { it.length == 1 }
            if (names.distinct().size != names.size || keys.distinct().size != keys.size) return UiLanguage.English
            return UiLanguage.Persian
        }
    }
}
