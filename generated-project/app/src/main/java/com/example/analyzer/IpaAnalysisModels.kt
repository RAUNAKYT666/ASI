
package com.example.analyzer

enum class PlistFormat(val label: String) {
    XML("XML Property List"),
    BINARY("Binary Property List (bplist00)"),
    UNKNOWN("Unsupported / Unknown Format")
}

data class AppBundleMetadata(
    val bundleIdentifier: String? = null,
    val displayName: String? = null,
    val bundleName: String? = null,
    val executableName: String? = null,
    val shortVersion: String? = null,
    val bundleVersion: String? = null,
    val minimumOsVersion: String? = null,
    val supportedPlatforms: List<String> = emptyList(),
    val deviceFamilies: List<Int> = emptyList(),
    val iconCandidates: List<String> = emptyList(),
    val plistFormat: PlistFormat = PlistFormat.UNKNOWN,
    val rawKeyCount: Int = 0,
    val parseError: String? = null
) {
    val bestDisplayName: String?
        get() = displayName?.takeIf { it.isNotBlank() }
            ?: bundleName?.takeIf { it.isNotBlank() }
            ?: executableName?.takeIf { it.isNotBlank() }

    val formattedVersion: String?
        get() = when {
            !shortVersion.isNullOrBlank() &&
                !bundleVersion.isNullOrBlank() &&
                shortVersion != bundleVersion ->
                "$shortVersion ($bundleVersion)"

            !shortVersion.isNullOrBlank() -> shortVersion
            !bundleVersion.isNullOrBlank() -> bundleVersion
            else -> null
        }
}

data class MachOSliceInfo(
    val cpuTypeCode: Int,
    val cpuSubTypeCode: Int,
    val architectureName: String,
    val is64Bit: Boolean,
    val fileTypeName: String,
    val loadCommandCount: Int,
    val minIosVersionFromLoadCmd: String?,
    val platformLabel: String?,
    val linkedLibraries: List<String>,
    val hasCodeSignatureCommand: Boolean,
    val hasEncryptionInfo: Boolean,
    val cryptId: Int
)

data class MachOInspectionResult(
    val isValidMachO: Boolean,
    val isUniversalFatBinary: Boolean,
    val slices: List<MachOSliceInfo>,
    val architectures: List<String>,
    val linkedLibraries: List<String>,
    val hasCodeSignature: Boolean,
    val hasEncryptionCryptId: Boolean,
    val minOsFromMachO: String?,
    val parseError: String? = null
)

data class SignatureMetadata(
    val hasCodeSignatureFolder: Boolean,
    val hasEmbeddedProvisioningProfile: Boolean,
    val hasMachOCodeSignatureCmd: Boolean,
    val hasEncryptedCryptId: Boolean,
    val summary: String
)

data class IpaAnalysisProgress(
    val stage: String,
    val entriesScanned: Int,
    val fraction: Float
)

data class IpaAnalysisResult(
    val archiveFileName: String,
    val archiveSizeBytes: Long,
    val isValidZip: Boolean,
    val hasPayloadDirectory: Boolean,
    val appBundleDirectory: String?,
    val hasInfoPlist: Boolean,
    val metadata: AppBundleMetadata,
    val machOInfo: MachOInspectionResult?,
    val signature: SignatureMetadata,
    val extractedIconPath: String?,
    val totalEntryCount: Int,
    val warnings: List<String>,
    val failureReason: String? = null,
    val linkingInfo: MachOLinkingInspectionResult? = null
)
