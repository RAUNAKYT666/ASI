package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "analyzed_apps")
data class AnalyzedAppEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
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
    val architecturesJson: String,
    val linkedLibrariesJson: String,
    val signatureStatus: String,
    val compatibilityStatus: String,
    val summaryReason: String,
    val limitationsJson: String,
    val warningsJson: String,
    val deviceArchCompatible: Boolean,
    val appDirectoryName: String?,
    val extractedIconPath: String?,
    val totalArchiveEntries: Int,
    val hasEncryptedBinaryHint: Boolean
)
