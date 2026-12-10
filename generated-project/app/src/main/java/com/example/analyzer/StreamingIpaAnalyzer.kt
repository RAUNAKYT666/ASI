
package com.example.analyzer

import com.example.bridge.NativeRuntimeBridge
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream

/**
 * Streaming, bounded-memory IPA archive inspector.
 *
 * - Does not load the entire IPA archive into RAM.
 * - Validates ZIP signatures and protects against unsafe paths.
 * - Reads Info.plist, Mach-O executable information and app icons.
 * - Runs an additional native Mach-O check for supported ARM64 binaries.
 */
class StreamingIpaAnalyzer(
    private val iconOutputDir: File,
    private val strictZipValidation: Boolean = true,
    private val extractIcons: Boolean = true,
    private val maxBinaryReadBytes: Int = 32 * 1024 * 1024
) {
    companion object {
        private const val MAX_PLIST_BYTES = 4 * 1024 * 1024
        private const val MAX_ICON_BYTES = 4 * 1024 * 1024
        private const val MAX_ENTRIES = 50_000
        private const val IO_BUFFER_SIZE = 32 * 1024
    }

    fun analyze(
        fileName: String,
        fileSizeBytes: Long,
        openStream: () -> InputStream?,
        onProgress: (IpaAnalysisProgress) -> Unit = {}
    ): IpaAnalysisResult {
        val warnings = mutableListOf<String>()

        onProgress(
            IpaAnalysisProgress("Validating ZIP header…", 0, 0.05f)
        )

        val headerValid = try {
            openStream()?.use { stream ->
                val sig = ByteArray(4)
                val read = stream.read(sig)

                read == 4 &&
                    sig[0] == 0x50.toByte() &&
                    sig[1] == 0x4B.toByte() &&
                    (sig[2] == 0x03.toByte() ||
                        sig[2] == 0x05.toByte())
            } ?: false
        } catch (e: Exception) {
            return invalidArchiveResult(
                fileName,
                fileSizeBytes,
                "Unable to open archive stream: ${e.message ?: "I/O failure"}"
            )
        }

        if (!headerValid) {
            return invalidArchiveResult(
                fileName,
                fileSizeBytes,
                "Selected file is not a valid ZIP/IPA archive (missing PK signature)."
            )
        }

        onProgress(
            IpaAnalysisProgress("Streaming Payload structure…", 0, 0.2f)
        )

        var totalEntries = 0
        var hasPayload = false
        var appBundleDir: String? = null
        var infoPlistBytes: ByteArray? = null
        var hasCodeSignatureFolder = false
        var hasProvisioningProfile = false
        var candidateExecutableBytes: ByteArray? = null
        var capturedExecutablePath: String? = null

        val pngIconEntries = mutableListOf<String>()
        var traversalBlockedCount = 0

        try {
            openStream()?.use { raw ->
                ZipInputStream(
                    BufferedInputStream(raw, IO_BUFFER_SIZE)
                ).use { zis ->
                    var entry: ZipEntry? = zis.nextEntry

                    while (entry != null) {
                        totalEntries++

                        if (totalEntries > MAX_ENTRIES) {
                            warnings.add(
                                "Archive entry count exceeded $MAX_ENTRIES; scan truncated safely."
                            )
                            break
                        }

                        val rawName = entry.name

                        if (!isSafeZipEntryPath(rawName)) {
                            traversalBlockedCount++

                            if (strictZipValidation) {
                                return invalidArchiveResult(
                                    fileName,
                                    fileSizeBytes,
                                    "Security check failed: unsafe ZIP path traversal entry detected ($rawName)."
                                )
                            }

                            zis.closeEntry()
                            entry = zis.nextEntry
                            continue
                        }

                        val normalized = rawName.trimStart('/')

                        if (normalized.startsWith("Payload/")) {
                            hasPayload = true
                        }

                        if (appBundleDir == null &&
                            normalized.startsWith("Payload/")
                        ) {
                            val parts = normalized.split('/')

                            if (parts.size >= 2 &&
                                parts[1].endsWith(".app") &&
                                parts[1].length > 4
                            ) {
                                appBundleDir = "Payload/${parts[1]}"
                            }
                        }

                        val bundlePrefix = appBundleDir?.let {
                            "$it/"
                        }

                        if (bundlePrefix != null &&
                            normalized.startsWith(bundlePrefix)
                        ) {
                            val relative = normalized.removePrefix(
                                bundlePrefix
                            )

                            when {
                                relative == "Info.plist" &&
                                    !entry.isDirectory -> {
                                    infoPlistBytes = readBounded(
                                        zis,
                                        MAX_PLIST_BYTES
                                    )
                                }

                                relative == "_CodeSignature/CodeResources" -> {
                                    hasCodeSignatureFolder = true
                                }

                                relative == "embedded.mobileprovision" -> {
                                    hasProvisioningProfile = true
                                }

                                extractIcons &&
                                    !entry.isDirectory &&
                                    !relative.contains('/') &&
                                    relative.endsWith(
                                        ".png",
                                        ignoreCase = true
                                    ) -> {
                                    pngIconEntries.add(normalized)
                                }
                            }

                            val knownExecName = infoPlistBytes?.let {
                                parsePlistQuickExecName(it)
                            }

                            if (knownExecName != null &&
                                relative == knownExecName &&
                                !entry.isDirectory
                            ) {
                                capturedExecutablePath = normalized
                                candidateExecutableBytes = readBounded(
                                    zis,
                                    maxBinaryReadBytes
                                )
                            }
                        }

                        if (totalEntries % 150 == 0) {
                            onProgress(
                                IpaAnalysisProgress(
                                    stage = "Inspecting archive entries ($totalEntries)…",
                                    entriesScanned = totalEntries,
                                    fraction = 0.25f +
                                        (totalEntries.coerceAtMost(2000) /
                                            2000f) * 0.35f
                                )
                            )
                        }

                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
            } ?: return invalidArchiveResult(
                fileName,
                fileSizeBytes,
                "Archive stream closed unexpectedly."
            )
        } catch (e: Exception) {
            return invalidArchiveResult(
                fileName,
                fileSizeBytes,
                "Corrupted or unreadable ZIP/IPA archive: ${e.message ?: "stream error"}"
            )
        }

        if (traversalBlockedCount > 0) {
            warnings.add(
                "Skipped $traversalBlockedCount suspicious ZIP entry path(s)."
            )
        }

        if (!hasPayload || appBundleDir == null) {
            return IpaAnalysisResult(
                archiveFileName = fileName,
                archiveSizeBytes = fileSizeBytes,
                isValidZip = true,
                hasPayloadDirectory = hasPayload,
                appBundleDirectory = appBundleDir,
                hasInfoPlist = false,
                metadata = AppBundleMetadata(),
                machOInfo = null,
                signature = SignatureMetadata(
                    hasCodeSignatureFolder = false,
                    hasEmbeddedProvisioningProfile = false,
                    hasMachOCodeSignatureCmd = false,
                    hasEncryptedCryptId = false,
                    summary = "No valid .app bundle found"
                ),
                extractedIconPath = null,
                totalEntryCount = totalEntries,
                warnings = warnings,
                failureReason = "Archive is a valid ZIP but lacks a standard Payload/<App>.app bundle."
            )
        }

        onProgress(
            IpaAnalysisProgress(
                "Parsing Info.plist metadata…",
                totalEntries,
                0.65f
            )
        )

        val plistRaw = infoPlistBytes

        val metadata = if (plistRaw == null) {
            warnings.add(
                "Info.plist was not found inside $appBundleDir."
            )
            AppBundleMetadata(
                parseError = "Missing Info.plist in bundle."
            )
        } else {
            parsePlistBytes(plistRaw)
        }

        metadata.parseError?.let {
            warnings.add(it)
        }

        val expectedExecEntry = metadata.executableName
            ?.takeIf { it.isNotBlank() }
            ?.let { "$appBundleDir/$it" }

        val preferredIconEntry = selectPreferredIconEntry(
            pngIconEntries,
            metadata.iconCandidates,
            appBundleDir
        )

        var extractedIconPath: String? = null

        val needsSecondPassForExec =
            expectedExecEntry != null &&
                capturedExecutablePath == null

        val needsSecondPassForIcon =
            extractIcons && preferredIconEntry != null

        if (needsSecondPassForExec || needsSecondPassForIcon) {
            onProgress(
                IpaAnalysisProgress(
                    "Reading Mach-O binary & icon assets…",
                    totalEntries,
                    0.78f
                )
            )

            try {
                openStream()?.use { raw ->
                    ZipInputStream(
                        BufferedInputStream(raw, IO_BUFFER_SIZE)
                    ).use { zis ->
                        var entry: ZipEntry? = zis.nextEntry

                        while (entry != null) {
                            val name = entry.name.trimStart('/')

                            if (needsSecondPassForExec &&
                                name == expectedExecEntry &&
                                !entry.isDirectory
                            ) {
                                capturedExecutablePath = name
                                candidateExecutableBytes = readBounded(
                                    zis,
                                    maxBinaryReadBytes
                                )
                            } else if (
                                needsSecondPassForIcon &&
                                name == preferredIconEntry &&
                                !entry.isDirectory
                            ) {
                                val iconBytes = readBounded(
                                    zis,
                                    MAX_ICON_BYTES
                                )

                                extractedIconPath = saveSafeIcon(
                                    iconBytes,
                                    metadata.bundleIdentifier ?: fileName,
                                    warnings
                                )
                            }

                            zis.closeEntry()

                            if (
                                (!needsSecondPassForExec ||
                                    candidateExecutableBytes != null) &&
                                (!needsSecondPassForIcon ||
                                    extractedIconPath != null)
                            ) {
                                break
                            }

                            entry = zis.nextEntry
                        }
                    }
                }
            } catch (e: Exception) {
                warnings.add(
                    "Secondary binary/icon pass encountered an error: ${e.message}"
                )
            }
        }

        onProgress(
            IpaAnalysisProgress(
                "Inspecting Mach-O headers & dylibs…",
                totalEntries,
                0.9f
            )
        )

        val machOResult = when {
            expectedExecEntry == null -> {
                warnings.add(
                    "CFBundleExecutable key is missing; cannot locate main Mach-O binary."
                )
                null
            }

            candidateExecutableBytes == null -> {
                warnings.add(
                    "Declared executable '$expectedExecEntry' was not found in archive."
                )
                null
            }

            else -> MachOParser.inspect(
                candidateExecutableBytes!!
            )
        }

        machOResult?.parseError?.let {
            warnings.add(it)
        }

        // Additional native validation for a complete,
        // little-endian ARM64 Mach-O image.
        // Universal/Fat binaries remain handled by the Kotlin parser.
        val executableForNativeCheck = candidateExecutableBytes

        val arm64Slice = machOResult?.slices?.firstOrNull {
            it.architectureName == "arm64" ||
                it.architectureName == "arm64e"
        }

        val isLittleEndian64BitMachO =
            executableForNativeCheck != null &&
                executableForNativeCheck.size >= 32 &&
                executableForNativeCheck[0] == 0xCF.toByte() &&
                executableForNativeCheck[1] == 0xFA.toByte() &&
                executableForNativeCheck[2] == 0xED.toByte() &&
                executableForNativeCheck[3] == 0xFE.toByte()

        if (executableForNativeCheck != null &&
            executableForNativeCheck.size < maxBinaryReadBytes &&
            arm64Slice != null &&
            isLittleEndian64BitMachO
        ) {
            val nativeCount =
                NativeRuntimeBridge.inspectMachOLoadCommands(
                    executableForNativeCheck
                )

            when {
                nativeCount == null -> Unit

                nativeCount < 0 -> warnings.add(
                    "Native Mach-O validation rejected the executable (code $nativeCount)."
                )

                nativeCount != arm64Slice.loadCommandCount -> warnings.add(
                    "Native and Kotlin Mach-O inspectors reported different load-command counts."
                )
            }
        }

        val hasMachOSig = machOResult?.hasCodeSignature == true
        val hasEncrypted = machOResult?.hasEncryptionCryptId == true

        val sigSummary = buildSignatureSummary(
            hasFolder = hasCodeSignatureFolder,
            hasProvision = hasProvisioningProfile,
            hasMachOCmd = hasMachOSig,
            hasEncrypted = hasEncrypted
        )

        onProgress(
            IpaAnalysisProgress(
                "Finalizing compatibility report…",
                totalEntries,
                1.0f
            )
        )

        return IpaAnalysisResult(
            archiveFileName = fileName,
            archiveSizeBytes = fileSizeBytes,
            isValidZip = true,
            hasPayloadDirectory = true,
            appBundleDirectory = appBundleDir,
            hasInfoPlist = plistRaw != null,
            metadata = metadata,
            machOInfo = machOResult,
            signature = SignatureMetadata(
                hasCodeSignatureFolder = hasCodeSignatureFolder,
                hasEmbeddedProvisioningProfile = hasProvisioningProfile,
                hasMachOCodeSignatureCmd = hasMachOSig,
                hasEncryptedCryptId = hasEncrypted,
                summary = sigSummary
            ),
            extractedIconPath = extractedIconPath,
            totalEntryCount = totalEntries,
            warnings = warnings,
            failureReason = null
        )
    }

    private fun isSafeZipEntryPath(name: String): Boolean {
        if (name.isBlank() || '\u0000' in name) {
            return false
        }

        val normalized = name.replace('\\', '/')

        if (normalized.startsWith("/") ||
            Regex("^[A-Za-z]:").containsMatchIn(normalized)
        ) {
            return false
        }

        val parts = normalized.split('/')

        return parts.none {
            it == ".." || it == "."
        }
    }

    private fun parsePlistBytes(
        bytes: ByteArray
    ): AppBundleMetadata {
        return when {
            BinaryPlistParser.isBinaryPlist(bytes) ->
                BinaryPlistParser.parse(bytes)

            XmlPlistParser.isXmlPlist(bytes) ->
                XmlPlistParser.parse(bytes)

            else -> AppBundleMetadata(
                plistFormat = PlistFormat.UNKNOWN,
                parseError = "Unsupported Info.plist encoding (neither XML nor bplist00)."
            )
        }
    }

    private fun parsePlistQuickExecName(
        bytes: ByteArray
    ): String? {
        return runCatching {
            parsePlistBytes(bytes).executableName
        }.getOrNull()
    }

    private fun selectPreferredIconEntry(
        availablePngs: List<String>,
        plistCandidates: List<String>,
        bundleDir: String
    ): String? {
        if (availablePngs.isEmpty()) return null

        for (candidate in plistCandidates) {
            val match = availablePngs.firstOrNull { entry ->
                val base = entry.removePrefix("$bundleDir/")
                base.startsWith(candidate, ignoreCase = true)
            }

            if (match != null) return match
        }

        return availablePngs.firstOrNull {
            it.contains("AppIcon", ignoreCase = true)
        } ?: availablePngs.firstOrNull()
    }

    private fun saveSafeIcon(
        bytes: ByteArray,
        key: String,
        warnings: MutableList<String>
    ): String? {
        if (bytes.size < 16) return null

        val isPng =
            bytes[0] == 0x89.toByte() &&
                bytes[1] == 0x50.toByte() &&
                bytes[2] == 0x4E.toByte() &&
                bytes[3] == 0x47.toByte()

        if (!isPng) return null

        if (bytes.size > 16) {
            val chunkTag = String(
                bytes,
                12,
                4,
                Charsets.US_ASCII
            )

            if (chunkTag == "CgBI") {
                warnings.add(
                    "App icon uses Apple CgBI-crushed PNG format; skipped bitmap preview."
                )
                return null
            }
        }

        return runCatching {
            if (!iconOutputDir.exists()) {
                iconOutputDir.mkdirs()
            }

                        val safeName =
                key.replace(Regex("[^a-zA-Z0-9._-]"), "_") +
                    "_${System.currentTimeMillis()}.png"

            val outFile = File(iconOutputDir, safeName)
            outFile.writeBytes(bytes)
            outFile.absolutePath
        }.getOrNull()
    }

    private fun readBounded(
        zis: ZipInputStream,
        maxBytes: Int
    ): ByteArray {
        val baos = ByteArrayOutputStream()
        val buffer = ByteArray(IO_BUFFER_SIZE)
        var total = 0

        while (total < maxBytes) {
            val toRead = minOf(
                buffer.size,
                maxBytes - total
            )

            val count = zis.read(buffer, 0, toRead)
            if (count <= 0) break

            baos.write(buffer, 0, count)
            total += count
        }

        return baos.toByteArray()
    }

    private fun buildSignatureSummary(
        hasFolder: Boolean,
        hasProvision: Boolean,
        hasMachOCmd: Boolean,
        hasEncrypted: Boolean
    ): String {
        val parts = mutableListOf<String>()

        if (hasFolder) parts.add("_CodeSignature present")
        if (hasMachOCmd) parts.add("LC_CODE_SIGNATURE found")
        if (hasProvision) parts.add("embedded.mobileprovision present")
        if (hasEncrypted) {
            parts.add("FairPlay cryptid != 0 (encrypted binary)")
        }

        return if (parts.isEmpty()) {
            "No code signature metadata detected"
        } else {
            parts.joinToString(" • ")
        }
    }

    private fun invalidArchiveResult(
        fileName: String,
        fileSizeBytes: Long,
        reason: String
    ): IpaAnalysisResult {
        return IpaAnalysisResult(
            archiveFileName = fileName,
            archiveSizeBytes = fileSizeBytes,
            isValidZip = false,
            hasPayloadDirectory = false,
            appBundleDirectory = null,
            hasInfoPlist = false,
            metadata = AppBundleMetadata(parseError = reason),
            machOInfo = null,
            signature = SignatureMetadata(
                hasCodeSignatureFolder = false,
                hasEmbeddedProvisioningProfile = false,
                hasMachOCodeSignatureCmd = false,
                hasEncryptedCryptId = false,
                summary = "Archive could not be analyzed"
            ),
            extractedIconPath = null,
            totalEntryCount = 0,
            warnings = listOf(reason),
            failureReason = reason
        )
    }
}
          
