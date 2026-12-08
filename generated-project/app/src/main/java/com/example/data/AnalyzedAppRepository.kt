package com.example.data

import android.content.Context
import com.example.compatibility.CompatibilityReport
import com.example.compatibility.CompatibilityStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File

data class AnalyzedAppRecord(
    val id: Long,
    val fileName: String,
    val fileSizeBytes: Long,
    val analyzedAtEpochMs: Long,
    val bundleIdentifier: String?,
    val displayName: String,
    val bundleName: String?,
    val versionShort: String?,
    val buildVersion: String?,
    val minimumOsVersion: String?,
    val plistFormat: String,
    val executableName: String?,
    val architectures: List<String>,
    val linkedLibraries: List<String>,
    val signatureStatus: String,
    val compatibilityStatus: CompatibilityStatus,
    val summaryReason: String,
    val limitations: List<String>,
    val warnings: List<String>,
    val deviceArchCompatible: Boolean,
    val appDirectoryName: String?,
    val extractedIconPath: String?,
    val totalArchiveEntries: Int,
    val hasEncryptedBinaryHint: Boolean
)

class AnalyzedAppRepository(
    private val dao: AnalyzedAppDao,
    private val appContext: Context
) {
    val allRecords: Flow<List<AnalyzedAppRecord>> =
        dao.observeAll().map { list -> list.map { it.toRecord() } }

    val latestRecord: Flow<AnalyzedAppRecord?> =
        dao.observeLatest().map { it?.toRecord() }

    fun observeRecord(id: Long): Flow<AnalyzedAppRecord?> =
        dao.observeById(id).map { it?.toRecord() }

    suspend fun saveReport(report: CompatibilityReport): Long {
        val entity = AnalyzedAppEntity(
            fileName = report.analysis.archiveFileName,
            fileSizeBytes = report.analysis.archiveSizeBytes,
            analyzedAtEpochMs = report.analyzedAtEpochMs,
            bundleIdentifier = report.analysis.metadata.bundleIdentifier,
            displayName = report.analysis.metadata.bestDisplayName ?: report.analysis.archiveFileName.removeSuffix(".ipa"),
            bundleName = report.analysis.metadata.bundleName,
            versionShort = report.analysis.metadata.shortVersion,
            buildVersion = report.analysis.metadata.bundleVersion,
            minimumOsVersion = report.analysis.metadata.minimumOsVersion,
            plistFormat = report.analysis.metadata.plistFormat.label,
            executableName = report.analysis.metadata.executableName,
            architecturesJson = JSONArray(report.detectedArchitectures).toString(),
            linkedLibrariesJson = JSONArray(report.requiredDependencies).toString(),
            signatureStatus = report.signatureStatus,
            compatibilityStatus = report.status.name,
            summaryReason = report.headlineReason,
            limitationsJson = JSONArray(report.detectedLimitations).toString(),
            warningsJson = JSONArray(report.analysis.warnings).toString(),
            deviceArchCompatible = report.deviceArchCompatible,
            appDirectoryName = report.analysis.appBundleDirectory,
            extractedIconPath = report.analysis.extractedIconPath,
            totalArchiveEntries = report.analysis.totalEntryCount,
            hasEncryptedBinaryHint = report.analysis.machOInfo?.hasEncryptionCryptId == true
        )
        return dao.insert(entity)
    }

    suspend fun deleteRecord(id: Long) {
        val existing = dao.getById(id)
        if (existing?.extractedIconPath != null) {
            withContext(Dispatchers.IO) {
                runCatching { File(existing.extractedIconPath).delete() }
            }
        }
        dao.deleteById(id)
    }

    suspend fun clearAllRecords() {
        withContext(Dispatchers.IO) {
            val iconsDir = File(appContext.filesDir, "extracted_icons")
            if (iconsDir.exists()) {
                iconsDir.deleteRecursively()
            }
        }
        dao.deleteAll()
    }

    private fun AnalyzedAppEntity.toRecord(): AnalyzedAppRecord {
        val status = runCatching { CompatibilityStatus.valueOf(compatibilityStatus) }
            .getOrDefault(CompatibilityStatus.UNSUPPORTED_OR_INVALID)
        return AnalyzedAppRecord(
            id = id,
            fileName = fileName,
            fileSizeBytes = fileSizeBytes,
            analyzedAtEpochMs = analyzedAtEpochMs,
            bundleIdentifier = bundleIdentifier,
            displayName = displayName,
            bundleName = bundleName,
            versionShort = versionShort,
            buildVersion = buildVersion,
            minimumOsVersion = minimumOsVersion,
            plistFormat = plistFormat,
            executableName = executableName,
            architectures = parseStringArray(architecturesJson),
            linkedLibraries = parseStringArray(linkedLibrariesJson),
            signatureStatus = signatureStatus,
            compatibilityStatus = status,
            summaryReason = summaryReason,
            limitations = parseStringArray(limitationsJson),
            warnings = parseStringArray(warningsJson),
            deviceArchCompatible = deviceArchCompatible,
            appDirectoryName = appDirectoryName,
            extractedIconPath = extractedIconPath,
            totalArchiveEntries = totalArchiveEntries,
            hasEncryptedBinaryHint = hasEncryptedBinaryHint
        )
    }

    private fun parseStringArray(json: String): List<String> {
        return runCatching {
            val arr = JSONArray(json)
            List(arr.length()) { index -> arr.optString(index) }.filter { it.isNotEmpty() }
        }.getOrDefault(emptyList())
    }
}
