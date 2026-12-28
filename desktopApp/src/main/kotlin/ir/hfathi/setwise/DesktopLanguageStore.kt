package ir.hfathi.setwise

import ir.hfathi.setwise.resources.LanguageStore
import ir.hfathi.setwise.resources.UiLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING

internal class DesktopLanguageStore(
    private val directory: () -> Path = { Path.of(System.getProperty("user.home"), ".setwise") },
) : LanguageStore {
    override suspend fun read(): String? = withContext(Dispatchers.IO) {
        try {
            // A third byte makes the value invalid, without reading an arbitrarily large file.
            Files.newInputStream(directory().resolve("language")).use { it.readNBytes(3).decodeToString() }
        } catch (_: NoSuchFileException) {
            null
        }
    }

    override suspend fun write(language: UiLanguage) = withContext(Dispatchers.IO) {
        val root = Files.createDirectories(directory())
        val pending = Files.createTempFile(root, "language-", ".tmp")
        try {
            Files.writeString(pending, language.tag)
            Files.move(pending, root.resolve("language"), ATOMIC_MOVE, REPLACE_EXISTING)
            Unit
        } finally {
            Files.deleteIfExists(pending)
        }
    }
}
