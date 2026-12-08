package com.example.analyzer

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets

/**
 * Inspects Mach-O and Universal (Fat) binary headers, CPU architectures,
 * load commands (`LC_LOAD_DYLIB`, `LC_BUILD_VERSION`, `LC_VERSION_MIN_IPHONEOS`),
 * code signature commands, and encryption indicators.
 */
object MachOParser {

    // Mach-O magics
    private const val MH_MAGIC = 0xFEEDFACE.toInt()
    private const val MH_CIGAM = 0xCEFAEDFE.toInt()
    private const val MH_MAGIC_64 = 0xFEEDFACF.toInt()
    private const val MH_CIGAM_64 = 0xCFFAEDFE.toInt()

    // Fat magics (always big-endian)
    private const val FAT_MAGIC = 0xCAFEBABE.toInt()
    private const val FAT_CIGAM = 0xBEBAFECA.toInt()
    private const val FAT_MAGIC_64 = 0xCAFEBABF.toInt()
    private const val FAT_CIGAM_64 = 0xBFBAFECA.toInt()

    // CPU types
    private const val CPU_TYPE_I386 = 7
    private const val CPU_TYPE_X86_64 = 0x01000007
    private const val CPU_TYPE_ARM = 12
    private const val CPU_TYPE_ARM64 = 0x0100000C
    private const val CPU_SUBTYPE_ARM64E = 2

    // Load commands
    private const val LC_REQ_DYLD = 0x80000000.toInt()
    private const val LC_LOAD_DYLIB = 0x0C
    private const val LC_LOAD_WEAK_DYLIB = 0x18 or LC_REQ_DYLD
    private const val LC_REEXPORT_DYLIB = 0x1F or LC_REQ_DYLD
    private const val LC_LAZY_LOAD_DYLIB = 0x20
    private const val LC_LOAD_UPWARD_DYLIB = 0x23 or LC_REQ_DYLD
    private const val LC_CODE_SIGNATURE = 0x1D
    private const val LC_ENCRYPTION_INFO = 0x21
    private const val LC_ENCRYPTION_INFO_64 = 0x2C
    private const val LC_VERSION_MIN_IPHONEOS = 0x25
    private const val LC_BUILD_VERSION = 0x32

    private const val MAX_FAT_ARCHES = 16
    private const val MAX_LOAD_COMMANDS = 4096

    fun inspect(bytes: ByteArray): MachOInspectionResult {
        if (bytes.size < 28) {
            return invalidResult("Executable binary is too small (${bytes.size} bytes) to contain a Mach-O header.")
        }

        val magicBE = ByteBuffer.wrap(bytes, 0, 4).order(ByteOrder.BIG_ENDIAN).int

        return when (magicBE) {
            FAT_MAGIC, FAT_CIGAM -> parseFatBinary(bytes, is64 = false)
            FAT_MAGIC_64, FAT_CIGAM_64 -> parseFatBinary(bytes, is64 = true)
            MH_MAGIC, MH_CIGAM, MH_MAGIC_64, MH_CIGAM_64 -> {
                val slice = parseSingleMachO(bytes, offset = 0, availableLimit = bytes.size)
                if (slice == null) {
                    invalidResult("Invalid or truncated Mach-O header.")
                } else {
                    summarizeSlices(listOf(slice), isUniversal = false, parseError = null)
                }
            }
            else -> invalidResult("Unsupported binary magic 0x${magicBE.toUInt().toString(16)} (expected Mach-O or Fat header).")
        }
    }

    private fun parseFatBinary(bytes: ByteArray, is64: Boolean): MachOInspectionResult {
        if (bytes.size < 8) return invalidResult("Truncated Universal Fat header.")
        val headerBuf = ByteBuffer.wrap(bytes, 0, 8).order(ByteOrder.BIG_ENDIAN)
        headerBuf.int // magic
        val nFatArch = headerBuf.int
        if (nFatArch <= 0 || nFatArch > MAX_FAT_ARCHES) {
            return invalidResult("Suspicious or invalid Universal Fat slice count: $nFatArch.")
        }

        val entrySize = if (is64) 32 else 20
        val tableEnd = 8 + nFatArch * entrySize
        if (tableEnd > bytes.size) {
            return invalidResult("Universal Fat architecture table exceeds available bytes.")
        }

        val slices = ArrayList<MachOSliceInfo>(nFatArch)
        val warnings = ArrayList<String>()

        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.BIG_ENDIAN)
        for (i in 0 until nFatArch) {
            val entryOffset = 8 + i * entrySize
            buf.position(entryOffset)
            val cpuType = buf.int
            val cpuSubType = buf.int
            val sliceOffset: Long
            val sliceSize: Long
            if (is64) {
                sliceOffset = buf.long
                sliceSize = buf.long
                buf.int // align
                buf.int // reserved
            } else {
                sliceOffset = buf.int.toLong() and 0xFFFFFFFFL
                sliceSize = buf.int.toLong() and 0xFFFFFFFFL
                buf.int // align
            }

            if (sliceOffset >= 0 && sliceOffset < bytes.size) {
                val limit = minOf(bytes.size.toLong(), sliceOffset + sliceSize).toInt()
                val parsed = parseSingleMachO(bytes, sliceOffset.toInt(), limit)
                if (parsed != null) {
                    slices.add(parsed)
                } else {
                    slices.add(
                        MachOSliceInfo(
                            cpuTypeCode = cpuType,
                            cpuSubTypeCode = cpuSubType,
                            architectureName = mapCpuName(cpuType, cpuSubType),
                            is64Bit = (cpuType and 0x01000000) != 0,
                            fileTypeName = "UNKNOWN",
                            loadCommandCount = 0,
                            minIosVersionFromLoadCmd = null,
                            platformLabel = null,
                            linkedLibraries = emptyList(),
                            hasCodeSignatureCommand = false,
                            hasEncryptionInfo = false,
                            cryptId = 0
                        )
                    )
                    warnings.add("Slice ${mapCpuName(cpuType, cpuSubType)} truncated in inspection buffer.")
                }
            } else {
                slices.add(
                    MachOSliceInfo(
                        cpuTypeCode = cpuType,
                        cpuSubTypeCode = cpuSubType,
                        architectureName = mapCpuName(cpuType, cpuSubType),
                        is64Bit = (cpuType and 0x01000000) != 0,
                        fileTypeName = "UNMAPPED_SLICE",
                        loadCommandCount = 0,
                        minIosVersionFromLoadCmd = null,
                        platformLabel = null,
                        linkedLibraries = emptyList(),
                        hasCodeSignatureCommand = false,
                        hasEncryptionInfo = false,
                        cryptId = 0
                    )
                )
                warnings.add("Universal slice ${mapCpuName(cpuType, cpuSubType)} resides beyond bounded inspection buffer.")
            }
        }

        return summarizeSlices(
            slices = slices,
            isUniversal = true,
            parseError = warnings.takeIf { it.isNotEmpty() }?.joinToString("; ")
        )
    }

    private fun parseSingleMachO(bytes: ByteArray, offset: Int, availableLimit: Int): MachOSliceInfo? {
        if (offset < 0 || offset + 28 > availableLimit) return null

        val magicBE = ByteBuffer.wrap(bytes, offset, 4).order(ByteOrder.BIG_ENDIAN).int
        val (order, is64) = when (magicBE) {
            MH_MAGIC -> ByteOrder.BIG_ENDIAN to false
            MH_CIGAM -> ByteOrder.LITTLE_ENDIAN to false
            MH_MAGIC_64 -> ByteOrder.BIG_ENDIAN to true
            MH_CIGAM_64 -> ByteOrder.LITTLE_ENDIAN to true
            else -> return null
        }

        val headerSize = if (is64) 32 else 28
        if (offset + headerSize > availableLimit) return null

        val buf = ByteBuffer.wrap(bytes, offset, availableLimit - offset).order(order)
        buf.int // magic
        val cpuType = buf.int
        val cpuSubType = buf.int
        val fileType = buf.int
        val nCmds = buf.int
        val sizeOfCmds = buf.int
        buf.int // flags
        if (is64) buf.int // reserved

        val safeCmdCount = nCmds.coerceIn(0, MAX_LOAD_COMMANDS)
        val cmdTableLimit = minOf(availableLimit, offset + headerSize + maxOf(0, sizeOfCmds))

        var cursor = offset + headerSize
        val dylibs = LinkedHashSet<String>()
        var minIosVersion: String? = null
        var platformLabel: String? = null
        var hasCodeSig = false
        var hasEncInfo = false
        var cryptId = 0

        for (i in 0 until safeCmdCount) {
            if (cursor + 8 > cmdTableLimit) break
            val cmdBuf = ByteBuffer.wrap(bytes, cursor, cmdTableLimit - cursor).order(order)
            val cmd = cmdBuf.int
            val cmdSize = cmdBuf.int
            if (cmdSize < 8 || cursor + cmdSize > cmdTableLimit) break

            when (cmd) {
                LC_LOAD_DYLIB,
                LC_LOAD_WEAK_DYLIB,
                LC_REEXPORT_DYLIB,
                LC_LAZY_LOAD_DYLIB,
                LC_LOAD_UPWARD_DYLIB -> {
                    if (cmdSize >= 24) {
                        val nameOffset = cmdBuf.int
                        if (nameOffset in 24 until cmdSize) {
                            val dylibPath = readCString(bytes, cursor + nameOffset, cursor + cmdSize)
                            if (dylibPath.isNotBlank()) dylibs.add(dylibPath)
                        }
                    }
                }
                LC_CODE_SIGNATURE -> {
                    hasCodeSig = true
                }
                LC_ENCRYPTION_INFO, LC_ENCRYPTION_INFO_64 -> {
                    if (cmdSize >= 20) {
                        cmdBuf.int // cryptoff
                        cmdBuf.int // cryptsize
                        cryptId = cmdBuf.int
                        hasEncInfo = true
                    }
                }
                LC_VERSION_MIN_IPHONEOS -> {
                    if (cmdSize >= 16) {
                        val version = cmdBuf.int
                        minIosVersion = decodePackedVersion(version)
                        platformLabel = "iOS"
                    }
                }
                LC_BUILD_VERSION -> {
                    if (cmdSize >= 24) {
                        val platform = cmdBuf.int
                        val minOs = cmdBuf.int
                        minIosVersion = decodePackedVersion(minOs)
                        platformLabel = mapPlatform(platform)
                    }
                }
            }

            cursor += cmdSize
        }

        return MachOSliceInfo(
            cpuTypeCode = cpuType,
            cpuSubTypeCode = cpuSubType,
            architectureName = mapCpuName(cpuType, cpuSubType),
            is64Bit = is64,
            fileTypeName = mapFileType(fileType),
            loadCommandCount = nCmds,
            minIosVersionFromLoadCmd = minIosVersion,
            platformLabel = platformLabel,
            linkedLibraries = dylibs.toList(),
            hasCodeSignatureCommand = hasCodeSig,
            hasEncryptionInfo = hasEncInfo,
            cryptId = cryptId
        )
    }

    private fun summarizeSlices(
        slices: List<MachOSliceInfo>,
        isUniversal: Boolean,
        parseError: String?
    ): MachOInspectionResult {
        val archs = slices.map { it.architectureName }.distinct()
        val libs = slices.flatMap { it.linkedLibraries }.distinct()
        val hasSig = slices.any { it.hasCodeSignatureCommand }
        val hasEncrypted = slices.any { it.hasEncryptionInfo && it.cryptId != 0 }
        val minOs = slices.firstNotNullOfOrNull { it.minIosVersionFromLoadCmd }

        return MachOInspectionResult(
            isValidMachO = true,
            isUniversalFatBinary = isUniversal,
            slices = slices,
            architectures = archs,
            linkedLibraries = libs,
            hasCodeSignature = hasSig,
            hasEncryptionCryptId = hasEncrypted,
            minOsFromMachO = minOs,
            parseError = parseError
        )
    }

    private fun readCString(bytes: ByteArray, start: Int, end: Int): String {
        var idx = start
        while (idx < end && bytes[idx] != 0.toByte()) {
            idx++
        }
        return String(bytes, start, idx - start, StandardCharsets.UTF_8)
    }

    private fun decodePackedVersion(raw: Int): String {
        val major = (raw ushr 16) and 0xFFFF
        val minor = (raw ushr 8) and 0xFF
        val patch = raw and 0xFF
        return if (patch == 0) "$major.$minor" else "$major.$minor.$patch"
    }

    private fun mapCpuName(cpuType: Int, cpuSubType: Int): String {
        val maskedSub = cpuSubType and 0x00FFFFFF
        return when (cpuType) {
            CPU_TYPE_ARM64 -> if (maskedSub == CPU_SUBTYPE_ARM64E) "arm64e" else "arm64"
            CPU_TYPE_ARM -> "armv7"
            CPU_TYPE_X86_64 -> "x86_64"
            CPU_TYPE_I386 -> "i386"
            else -> "arch(0x${cpuType.toUInt().toString(16)})"
        }
    }

    private fun mapFileType(fileType: Int): String = when (fileType) {
        0x1 -> "MH_OBJECT"
        0x2 -> "MH_EXECUTE"
        0x6 -> "MH_DYLIB"
        0x7 -> "MH_DYLINKER"
        0x8 -> "MH_BUNDLE"
        else -> "TYPE_$fileType"
    }

    private fun mapPlatform(platform: Int): String = when (platform) {
        1 -> "macOS"
        2 -> "iOS"
        3 -> "tvOS"
        4 -> "watchOS"
        7 -> "iOS Simulator"
        11 -> "visionOS"
        else -> "Platform($platform)"
    }

    private fun invalidResult(reason: String): MachOInspectionResult = MachOInspectionResult(
        isValidMachO = false,
        isUniversalFatBinary = false,
        slices = emptyList(),
        architectures = emptyList(),
        linkedLibraries = emptyList(),
        hasCodeSignature = false,
        hasEncryptionCryptId = false,
        minOsFromMachO = null,
        parseError = reason
    )
}
