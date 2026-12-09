
package com.example.installer

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.zip.ZipInputStream

data class IpaArchiveEntry(
    val name: String,
    val sizeBytes: Long,
    val isDirectory: Boolean
)

class IpaArchiveBrowser(
    private val context: Context
) {
    companion object {
        private const val MAX_ENTRIES = 50_000
        private const val MAX_ENTRY_BYTES = 512L * 1024L * 1024L
        private const val MAX_TOTAL_BYTES = 2L * 1024L * 1024L * 1024L
    }

    suspend fun listEntries(uri: Uri): List<IpaArchiveEntry> =
        withContext(Dispatchers.IO) {
            val input = context.contentResolver.openInputStream(uri)
                ?: throw IllegalStateException("Cannot open selected IPA file.")

            val results = mutableListOf<IpaArchiveEntry>()
            var totalBytes = 0L
            var entryCount = 0

            ZipInputStream(input.buffered()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    entryCount++

                    if (entryCount > MAX_ENTRIES) {
                        throw IllegalStateException(
                            "Archive contains too many entries."
                        )
                    }

                    val safeName = entry.name
                    val safePath = isSafePath(safeName)

                    var entryBytes = 0L
                    val buffer = ByteArray(32 * 1024)

                    while (true) {
                        val count = zip.read(buffer)
                        if (count == -1) break

                        entryBytes += count
                        totalBytes += count

                        if (entryBytes > MAX_ENTRY_BYTES) {
                            throw IllegalStateException(
                                "An archive entry exceeds the safety limit."
                            )
                        }

                        if (totalBytes > MAX_TOTAL_BYTES) {
                            throw IllegalStateException(
                                "Archive exceeds the total inspection limit."
                            )
                        }
                    }

                    if (safePath) {
                        results.add(
                            IpaArchiveEntry(
                                name = safeName,
                                sizeBytes = entryBytes,
                                isDirectory = entry.isDirectory
                            )
                        )
                    }

                    zip.closeEntry()
                }
            }

            results
        }

    private fun isSafePath(path: String): Boolean {
        if (path.isBlank()) return false
        if (path.contains('\u0000')) return false
        if (path.startsWith("/") || path.startsWith("\\")) return false
        if (path.contains("\\")) return false

        val parts = path.split("/")
        if (parts.any { it == ".." }) return false

        return true
    }
}
