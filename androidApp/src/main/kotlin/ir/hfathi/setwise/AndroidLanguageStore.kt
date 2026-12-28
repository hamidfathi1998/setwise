package ir.hfathi.setwise

import android.app.Application
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import ir.hfathi.setwise.resources.AppLanguage
import ir.hfathi.setwise.resources.LanguageStore
import ir.hfathi.setwise.resources.UiLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class LanguageViewModel(application: Application) : AndroidViewModel(application) {
    val language = AppLanguage(viewModelScope, AndroidLanguageStore { application.noBackupFilesDir })
}

/** Device-local, outside Android backup. Use POSIX rename on the same volume (including API 24). */
internal class AndroidLanguageStore(private val directory: () -> File) : LanguageStore {
    override suspend fun read(): String? = withContext(Dispatchers.IO) {
        val file = File(directory(), "language")
        val descriptor = try {
            Os.open(file.path, OsConstants.O_RDONLY, 0)
        } catch (failure: ErrnoException) {
            if (failure.errno == OsConstants.ENOENT) return@withContext null
            throw failure
        }
        try {
            // A third byte invalidates the choice without reading an arbitrarily large file.
            val bytes = ByteArray(3)
            val count = Os.read(descriptor, bytes, 0, bytes.size)
            bytes.decodeToString(endIndex = count)
        } finally {
            Os.close(descriptor)
        }
    }

    override suspend fun write(language: UiLanguage) = withContext(Dispatchers.IO) {
        val root = directory()
        val pending = File.createTempFile("language-", ".tmp", root)
        try {
            pending.outputStream().use {
                it.write(language.tag.encodeToByteArray())
                it.fd.sync()
            }
            Os.rename(pending.path, File(root, "language").path)
        } finally {
            pending.delete()
        }
    }
}
