package com.example.analyzer

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream

/**
 * Streaming, bounded-memory IPA archive inspector.
 *
 * - Never loads the entire `.ipa` archive into RAM.
 * - Validates ZIP local file signature before processing.
 * - Guards against ZIP path traversal (`..`, leading `/`, backslashes) and entry-flood attacks.
 * - Extracts Info.plist, Mach-O executable headers, signature presence, and safe PNG app icons.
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

        // Step 1: Validate ZIP magic header using a tiny 4-byte read
        onProgress(IpaAnalysisProgress("Validating ZIP header…", 0, 0.05f))
        val headerValid = try {
            openStream()?.use { stream ->
                val sig = ByteArray(4)
                val read = stream.read(sig)
                read == 4 && sig[0] == 0x50.toByte() && sig[1] == 0x4B.toByte() &&
                    (sig[2] == 0x03.toByte() || sig[2] == 0x05.toByte())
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

        // Step 2: Streaming Pass 1 — scan structure, Info.plist, signature files, and candidate executable/icons
        onProgress(IpaAnalysisProgress("Streaming Payload structure…", 0, 0.2f))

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
                ZipInputStream(BufferedInputStream(raw, IO_BUFFER_SIZE)).use { zis ->
                    var entry: ZipEntry? = zis.nextEntry
                    while (entry != null) {
                        totalEntries++
                        if (totalEntries > MAX_ENTRIES) {
                            warnings.add("Archive entry count exceeded $MAX_ENTRIES; scan truncated safely.")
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

                        // Detect top-level Payload/<AppName>.app/
                        if (appBundleDir == null && normalized.startsWith("Payload/")) {
                            val parts = normalized.split('/')
                            if (parts.size >= 2 && parts[1].endsWith(".app") && parts[1].length > 4) {
                                appBundleDir = "Payload/${parts[1]}"
                            }
                        }

                        val bundlePrefix = appBundleDir?.let { "$it/" }
                        if (bundlePrefix != null && normalized.startsWith(bundlePrefix)) {
                            val relative = normalized.removePrefix(bundlePrefix)
                            when {
                                relative == "Info.plist" && !entry.isDirectory -> {
                                    infoPlistBytes = readBounded(zis, MAX_PLIST_BYTES)
                                }
                                relative == "_CodeSignature/CodeResources" -> {
                                    hasCodeSignatureFolder = true
                                }
                                relative == "embedded.mobileprovision" -> {
                                    hasProvisioningProfile = true
                                }
                                extractIcons && !entry.isDirectory &&
                                    !relative.contains('/') &&
                                    relative.endsWith(".png", ignoreCase = true) -> {
                                    pngIconEntries.add(normalized)
                                }
                            }

                            // If we already parsed Info.plist earlier in stream and know CFBundleExecutable,
                            // capture it in this very first pass!
                            val knownExecName = infoPlistBytes?.let { parsePlistQuickExecName(it) }
                            if (knownExecName != null && relative == knownExecName && !entry.isDirectory) {
                                capturedExecutablePath = normalized
                                candidateExecutableBytes = readBounded(zis, maxBinaryReadBytes)
                            }
                        }

                        if (totalEntries % 150 == 0) {
                            onProgress(
                                IpaAnalysisProgress(
                                    stage = "Inspecting archive entries ($totalEntries)…",
                                    entriesScanned = totalEntries,
                                    fraction = 0.25f + (totalEntries.coerceAtMost(2000) / 2000f) * 0.35f
                                )
                            )
                        }

                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
            } ?: return invalidArchiveResult(fileName, fileSizeBytes, "Archive stream closed unexpectedly.")
        } catch (e: Exception) {
            return invalidArchiveResult(
                fileName,
                fileSizeBytes,
                "Corrupted or unreadable ZIP/IPA archive: ${e.message ?: "stream error"}"
            )
        }

        if (traversalBlockedCount > 0) {
            warnings.add("Skipped $traversalBlockedCount suspicious ZIP entry path(s).")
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

        // Step 3: Parse Info.plist (XML or binary bplist00)
        onProgress(IpaAnalysisProgress("Parsing Info.plist metadata…", totalEntries, 0.65f))
        val plistRaw = infoPlistBytes
        val metadata = if (plistRaw == null) {
            warnings.add("Info.plist was not found inside $appBundleDir.")
            AppBundleMetadata(parseError = "Missing Info.plist in bundle.")
        } else {
            parsePlistBytes(plistRaw)
        }

        if (metadata.parseError != null) {
            warnings.add(metadata.parseError)
        }

        // Step 4: Targeted second streaming pass if executable or preferred icon was passed before Info.plist
        val expectedExecEntry = metadata.executableName?.takeIf { it.isNotBlank() }?.let { "$appBundleDir/$it" }
        val preferredIconEntry = selectPreferredIconEntry(pngIconEntries, metadata.iconCandidates, appBundleDir)

        var extractedIconPath: String? = null
        val needsSecondPassForExec = expectedExecEntry != null && capturedExecutablePath == null
        val needsSecondPassForIcon = extractIcons && preferredIconEntry != null

        if (needsSecondPassForExec || needsSecondPassForIcon) {
            onProgress(IpaAnalysisProgress("Reading Mach-O binary & icon assets…", totalEntries, 0.78f))
            try {
                openStream()?.use { raw ->
                    ZipInputStream(BufferedInputStream(raw, IO_BUFFER_SIZE)).use { zis ->
                        var entry: ZipEntry? = zis.nextEntry
                        while (entry != null) {
                            val name = entry.name.trimStart('/')
                            if (needsSecondPassForExec && name == expectedExecEntry && !entry.isDirectory) {
                                capturedExecutablePath = name
                                candidateExecutableBytes = readBounded(zis, maxBinaryReadBytes)
                            } else if (needsSecondPassForIcon && name == preferredIconEntry && !entry.isDirectory) {
                                val iconBytes = readBounded(zis, MAX_ICON_BYTES)
                                extractedIconPath = saveSafeIcon(iconBytes, metadata.bundleIdentifier ?: fileName, warnings)
                            }
                            zis.closeEntry()
                            if ((!needsSecondPassForExec || candidateExecutableBytes != null) &&
                                (!needsSecondPassForIcon || extractedIconPath != null)
                            ) {
                                break
                            }
                            entry = zis.nextEntry
                        }
                    }
                }
            } catch (e: Exception) {
                warnings.add("Secondary binary/icon pass encountered an error: ${e.message}")
            }
        }

        // Step 5: Parse Mach-O headers
        onProgress(IpaAnalysisProgress("Inspecting Mach-O headers & dylibs…", totalEntries, 0.9f))
        val machOResult = when {
            expectedExecEntry == null -> {
                warnings.add("CFBundleExecutable key is missing; cannot locate main Mach-O binary.")
                null
            }
            candidateExecutableBytes == null -> {
                warnings.add("Declared executable '$expectedExecEntry' was not found in archive.")
                null
            }
            else -> MachOParser.inspect(candidateExecutableBytes!!)
        }

        if (machOResult?.parseError != null) {
            warnings.add(machOResult.parseError)
        }

        val hasMachOSig = machOResult?.hasCodeSignature == true
        val hasEncrypted = machOResult?.hasEncryptionCryptId == true
        val sigSummary = buildSignatureSummary(
            hasFolder = hasCodeSignatureFolder,
            hasProvision = hasProvisioningProfile,
            hasMachOCmd = hasMachOSig,
            hasEncrypted = hasEncrypted
        )

        onProgress(IpaAnalysisProgress("Finalizing compatibility report…", totalEntries, 1.0f))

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

    private fun parsePlistBytes(bytes: ByteArray): AppBundleMetadata {
        return when {
            BinaryPlistParser.isBinaryPlist(bytes) -> BinaryPlistParser.parse(bytes)
            XmlPlistParser.isXmlPlist(bytes) -> XmlPlistParser.parse(bytes)
            else -> AppBundleMetadata(
                plistFormat = PlistFormat.UNKNOWN,
                parseError = "Unsupported Info.plist encoding (neither XML nor bplist00)."
            )
        }
    }

    private fun parsePlistQuickExecName(bytes: ByteArray): String? {
        return runCatching { parsePlistBytes(bytes).executableName }.getOrNull()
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
        return availablePngs.firstOrNull { it.contains("AppIcon", ignoreCase = true) }
            ?: availablePngs.firstOrNull()
    }

    private fun saveSafeIcon(bytes: ByteArray, key: String, warnings: MutableList<String>): String? {
        if (bytes.size < 16) return null
        val isPng = bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte()
        if (!isPng) return null

        // Detect Apple's proprietary CgBI pre-multiplied PNG chunk (cannot be decoded directly by Android BitmapFactory)
        if (bytes.size > 16) {
            val chunkTag = String(bytes, 12, 4, Charsets.US_ASCII)
            if (chunkTag == "CgBI") {
                warnings.add("App icon uses Apple CgBI-crushed PNG format; skipped bitmap preview.")
                return null
            }
        }

        return runCatching {
            if (!iconOutputDir.exists()) iconOutputDir.mkdirs()
            val safeName = key.replace(Regex("[^a-zA-Z0-9._-]"), "_") + "_${System.currentTimeMillis()}.png"
            val outFile = File(iconOutputDir, safeName)
            outFile.writeBytes(bytes)
            outFile.absolutePath
        }.getOrNull()
    }

    private fun readBounded(zis: ZipInputStream, maxBytes: Int): ByteArray {
        val baos = ByteArrayOutputStream()
        val buffer = ByteArray(IO_BUFFER_SIZE)
        var total = 0
        while (total < maxBytes) {
            val toRead = minOf(buffer.size, maxBytes - total)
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
        if (hasEncrypted) parts.add("FairPlay cryptid != 0 (encrypted binary)")
        return if (parts.isEmpty()) "No code signature metadata detected" else parts.joinToString(" • ")
    }

    private fun invalidArchiveResult(
        fileName: String,
        fileSizeBytes: Long,
        reason: String
    ): IpaAnalysisResult = IpaAnalysisResult(
        archiveFileName = fileName,
        archiveSizeBytes = fileSizeBytes,
        isValidZip = false,
        hasPayloadDirectory = false,
        appBundleDirectory = null,
        hasInfoPlist = false,
        metadata = AppBundleMetadata(),
        machOInfo = null,
        signature = SignatureMetadata(false, false, false, false, "Unavailable"),
        extractedIconPath = null,
        totalEntryCount = 0,
        warnings = emptyList(),
        failureReason = reason
    )
}

fun isSafeZipEntryPath(entryName: String): Boolean {
    if (entryName.isBlank()) return false
    if (entryName.contains('\u0000')) return false
    if (entryName.startsWith("/") || entryName.startsWith("\\")) return false
    if (entryName.contains('\\')) return false
    val segments = entryName.split('/')
    return segments.none { it == ".." }
}
