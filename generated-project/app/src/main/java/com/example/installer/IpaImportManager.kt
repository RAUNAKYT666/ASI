package com.example.installer

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.analyzer.IpaAnalysisProgress
import com.example.analyzer.StreamingIpaAnalyzer
import com.example.compatibility.CompatibilityEngine
import com.example.compatibility.CompatibilityReport
import com.example.data.DeviceTelemetryProvider
import com.example.data.SettingsPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File

class IpaImportManager(
    private val context: Context,
    private val telemetryProvider: DeviceTelemetryProvider,
    private val settingsPreferences: SettingsPreferences
) {
    private val archiveBrowser = IpaArchiveBrowser(context)

    data class SelectedDocumentInfo(
        val uri: Uri,
        val displayName: String,
        val sizeBytes: Long
    )

    suspend fun queryDocumentMetadata(uri: Uri): SelectedDocumentInfo =
        withContext(Dispatchers.IO) {
            var name = uri.lastPathSegment
                ?.substringAfterLast('/')
                ?: "selected_package.ipa"
            var size = -1L

            runCatching {
                context.contentResolver.query(
                    uri,
                    arrayOf(
                        OpenableColumns.DISPLAY_NAME,
                        OpenableColumns.SIZE
                    ),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(
                            OpenableColumns.DISPLAY_NAME
                        )
                        val sizeIdx = cursor.getColumnIndex(
                            OpenableColumns.SIZE
                        )

                        if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                            name = cursor.getString(nameIdx)
                        }

                        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                            size = cursor.getLong(sizeIdx)
                        }
                    }
                }
            }

            SelectedDocumentInfo(
                uri = uri,
                displayName = name,
                sizeBytes = maxOf(0L, size)
            )
        }

    suspend fun browseArchive(uri: Uri): List<IpaArchiveEntry> {
        return archiveBrowser.listEntries(uri)
    }

    suspend fun inspectDocument(
        docInfo: SelectedDocumentInfo,
        onProgress: (IpaAnalysisProgress) -> Unit
    ): CompatibilityReport = withContext(Dispatchers.IO) {
        val settings = settingsPreferences.settingsFlow.first()
        val iconDir = File(context.filesDir, "extracted_icons")

        val analyzer = StreamingIpaAnalyzer(
            iconOutputDir = iconDir,
            strictZipValidation = settings.strictZipValidation,
            extractIcons = settings.extractAppIcons,
            maxBinaryReadBytes = settings.maxBinaryReadMb * 1024 * 1024
        )

        val analysisResult = analyzer.analyze(
            fileName = docInfo.displayName,
            fileSizeBytes = docInfo.sizeBytes,
            openStream = {
                context.contentResolver.openInputStream(docInfo.uri)
            },
            onProgress = onProgress
        )

        val telemetry = telemetryProvider.capture()
        CompatibilityEngine.evaluate(analysisResult, telemetry)
    }
}
