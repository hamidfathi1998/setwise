package ir.hfathi.setwise

import ir.hfathi.setwise.resources.AppLanguage
import ir.hfathi.setwise.resources.UiLanguage
import ir.hfathi.setwise.resources.UiText
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException
import java.nio.file.Files

class DesktopLanguageStoreTest {
    @get:Rule val temporary = TemporaryFolder()

    @Test
    fun onlyAnExplicitChoiceIsPersistedAndOtherSettingsRemainIntact() = runBlocking {
        val directory = temporary.root.toPath().resolve("settings")
        val store = DesktopLanguageStore { directory }
        assertNull(store.read())
        Files.createDirectories(directory)
        val theme = Files.writeString(directory.resolve("appearance"), "dark")
        for (language in UiLanguage.entries) {
            store.write(language)
            val reopened = DesktopLanguageStore { directory }
            assertEquals(language.tag, reopened.read())
            assertEquals("dark", Files.readString(theme))
        }
        val corrupt = Files.writeString(directory.resolve("language"), "fa-IR")
        val app = AppLanguage(this, store)
        app.restore()
        assertEquals(UiText.LanguageReadFailure, app.choice?.warning)
        assertEquals(UiLanguage.English, app.choice?.resolve("ar"))
        assertEquals("fa-IR", Files.readString(corrupt))
    }

    @Test
    fun failedAtomicReplacementCleansTheTemporaryFileAndAllowsRetry() = runBlocking {
        val directory = temporary.root.toPath()
        val store = DesktopLanguageStore { directory }
        val conflict = Files.createDirectory(directory.resolve("language"))
        try {
            store.write(UiLanguage.Persian)
            error("Must not replace a directory")
        } catch (_: IOException) {
            assertEquals(listOf("language"), temporary.root.list()!!.toList())
        }
        val app = AppLanguage(this, store)
        app.restore()
        assertEquals(UiText.LanguageReadFailure, app.choice?.warning)
        Files.delete(conflict)
        store.write(UiLanguage.Persian)
        assertEquals("fa", store.read())
    }
}
