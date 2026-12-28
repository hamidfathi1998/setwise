package ir.hfathi.setwise.resources

import kotlinx.coroutines.CancellationException
import org.jetbrains.compose.resources.ExperimentalResourceApi
import setwise.shared.generated.resources.Res

/** Small compiled-in failure surface, usable even when the packaged catalog cannot be read. */
object ResourceBootstrap {
    fun loading(language: UiLanguage): String = when (language) {
        UiLanguage.English -> "Loading…"
        UiLanguage.Persian -> "در حال بارگذاری…"
    }

    fun failure(language: UiLanguage): String = when (language) {
        UiLanguage.English -> "SetWise could not load its text. Reopen the app to try again."
        UiLanguage.Persian -> "بارگذاری متن‌های ست‌وایز ممکن نشد. برای تلاش دوباره برنامه را باز کنید."
    }

    fun fontFailure(language: UiLanguage): String = when (language) {
        UiLanguage.English -> "SetWise could not load its fonts. Reopen the app to try again."
        UiLanguage.Persian -> "بارگذاری قلم‌های ست‌وایز ممکن نشد. برای تلاش دوباره برنامه را باز کنید."
    }
}

/** Failed/invalid bundles never yield a partially usable catalog or expose exception details. */
@OptIn(ExperimentalResourceApi::class)
suspend fun loadBundledCatalog(read: suspend (String) -> ByteArray = { Res.readBytes(it) }): UiCatalog? = try {
    UiCatalog.parse(
        read("files/ui-strings.json").decodeToString(throwOnInvalidSequence = true),
        read("files/api-errors.json").decodeToString(throwOnInvalidSequence = true),
    )
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (_: Exception) {
    null
}
