package com.example.analyzer

import java.nio.ByteBuffer
import java.nio.ByteOrder

data class MachOSegmentPlan(
    val name: String,
    val virtualAddress: Long,
    val virtualSize: Long,
    val fileOffset: Long,
    val fileSize: Long,
    val maximumProtection: Int,
    val initialProtection: Int,
    val sectionCount: Int
)

data class MachOLoadPlanResult(
    val valid: Boolean,
    val architecture: String?,
    val fileType: String?,
    val segments: List<MachOSegmentPlan>,
    val totalVirtualBytes: Long,
    val lowestVirtualAddress: Long?,
    val highestVirtualAddress: Long?,
    val error: String? = null
)

object MachOLoadPlan {

    private const val MH_MAGIC_64 = 0xFEEDFACF
    private const val CPU_TYPE_ARM64 = 0x0100000C
    private const val LC_SEGMENT_64 = 0x19

    private const val HEADER_SIZE = 32
    private const val SEGMENT_COMMAND_SIZE = 72
    private const val SECTION_64_SIZE = 80

    private const val MAX_LOAD_COMMANDS = 4096
    private const val MAX_SEGMENTS = 256
    private const val MAX_TOTAL_VIRTUAL_BYTES =
        1024L * 1024L * 1024L

    fun inspect(binary: ByteArray): MachOLoadPlanResult {
        if (binary.size < HEADER_SIZE) {
            return failure("Binary is too small for a 64-bit Mach-O header.")
        }

        val buffer = ByteBuffer.wrap(binary)
            .order(ByteOrder.LITTLE_ENDIAN)

        if (buffer.getInt(0) != MH_MAGIC_64) {
            return failure(
                "Only little-endian 64-bit Mach-O images are supported."
            )
        }

        if (buffer.getInt(4) != CPU_TYPE_ARM64) {
            return failure(
                "This loading-plan milestone currently requires ARM64."
            )
        }

        val fileType = buffer.getInt(12)
        val commandCount = buffer.getInt(16)
        val commandBytes = buffer.getInt(20)

        if (commandCount < 0 || commandCount > MAX_LOAD_COMMANDS) {
            return failure("Invalid Mach-O load-command count.")
        }

        if (commandBytes < 0 ||
            commandBytes > binary.size - HEADER_SIZE
        ) {
            return failure("Load-command area exceeds the available binary.")
        }

        val commandsEnd = HEADER_SIZE + commandBytes
        var cursor = HEADER_SIZE

        // IMPORTANT:
        // Keep segments in their original LC_SEGMENT_64 order.
        // Dyld rebase and bind instructions use these original indices.
        val segments = mutableListOf<MachOSegmentPlan>()

        var totalVirtualBytes = 0L

        repeat(commandCount) {
            if (cursor > commandsEnd - 8) {
                return failure("Truncated load-command header.")
            }

            val command = buffer.getInt(cursor)
            val commandSize = buffer.getInt(cursor + 4)

            if (commandSize < 8 ||
                commandSize > commandsEnd - cursor
            ) {
                return failure("Invalid load-command size.")
            }

            if (command == LC_SEGMENT_64) {
                if (commandSize < SEGMENT_COMMAND_SIZE) {
                    return failure("Truncated LC_SEGMENT_64 command.")
                }

                val sectionCount = buffer.getInt(cursor + 64)

                if (sectionCount < 0) {
                    return failure("Invalid segment section count.")
                }

                val expectedSize =
                    SEGMENT_COMMAND_SIZE.toLong() +
                    sectionCount.toLong() * SECTION_64_SIZE

                if (expectedSize != commandSize.toLong()) {
                    return failure(
                        "Segment section table has an invalid size."
                    )
                }

                if (segments.size >= MAX_SEGMENTS) {
                    return failure("Too many Mach-O segments.")
                }

                val nameBytes = ByteArray(16)

                for (i in nameBytes.indices) {
                    nameBytes[i] = binary[cursor + 8 + i]
                }

                val name = nameBytes
                    .takeWhile { it != 0.toByte() }
                    .toByteArray()
                    .toString(Charsets.US_ASCII)

                val vmAddress = buffer.getLong(cursor + 24)
                val vmSize = buffer.getLong(cursor + 32)
                val fileOffset = buffer.getLong(cursor + 40)
                val fileSize = buffer.getLong(cursor + 48)

                val maxProtection = buffer.getInt(cursor + 56)
                val initialProtection = buffer.getInt(cursor + 60)

                if (vmAddress < 0 ||
                    vmSize < 0 ||
                    fileOffset < 0 ||
                    fileSize < 0
                ) {
                    return failure(
                        "Segment contains an unsupported address or size."
                    )
                }

                if (vmSize < fileSize) {
                    return failure(
                        "Segment virtual size is smaller than its file size."
                    )
                }

                if (fileOffset > binary.size.toLong() ||
                    fileSize > binary.size.toLong() - fileOffset
                ) {
                    return failure(
                        "Segment file range exceeds the binary."
                    )
                }

                if (vmAddress > Long.MAX_VALUE - vmSize) {
                    return failure("Segment virtual address overflows.")
                }

                if (maxProtection and 7 != maxProtection ||
                    initialProtection and 7 != initialProtection
                ) {
                    return failure(
                        "Segment contains unsupported memory permissions."
                    )
                }

                if ((initialProtection and maxProtection) != initialProtection) {
                    return failure(
                        "Initial permissions exceed maximum permissions."
                    )
                }

                if (totalVirtualBytes >
                    MAX_TOTAL_VIRTUAL_BYTES - vmSize
                ) {
                    return failure(
                        "Total virtual segment size exceeds the safety limit."
                    )
                }

                totalVirtualBytes += vmSize

                segments.add(
                    MachOSegmentPlan(
                        name = name,
                        virtualAddress = vmAddress,
                        virtualSize = vmSize,
                        fileOffset = fileOffset,
                        fileSize = fileSize,
                        maximumProtection = maxProtection,
                        initialProtection = initialProtection,
                        sectionCount = sectionCount
                    )
                )
            }

            cursor += commandSize
        }

        if (cursor != commandsEnd) {
            return failure(
                "Load commands do not match the declared command area."
            )
        }

        if (segments.isEmpty()) {
            return failure("No LC_SEGMENT_64 commands were found.")
        }

        // Sort a separate copy only for address-overlap validation.
        // Never change the original segment-index order.
        val addressSortedSegments = segments.sortedBy {
            it.virtualAddress
        }

        for (i in 1 until addressSortedSegments.size) {
            val previous = addressSortedSegments[i - 1]
            val current = addressSortedSegments[i]

            val previousEnd =
                previous.virtualAddress + previous.virtualSize

            if (previous.virtualSize > 0 &&
                current.virtualSize > 0 &&
                current.virtualAddress < previousEnd
            ) {
                return failure(
                    "Overlapping virtual-memory segments detected."
                )
            }
        }

        val nonEmptySegments = addressSortedSegments.filter {
            it.virtualSize > 0
        }

        val lowestAddress = nonEmptySegments.minOfOrNull {
            it.virtualAddress
        }

        val highestAddress = nonEmptySegments.maxOfOrNull {
            it.virtualAddress + it.virtualSize
        }

        return MachOLoadPlanResult(
            valid = true,
            architecture = "arm64",
            fileType = when (fileType) {
                2 -> "MH_EXECUTE"
                6 -> "MH_DYLIB"
                8 -> "MH_BUNDLE"
                else -> "UNKNOWN ($fileType)"
            },
            // Original load-command order is intentionally preserved.
            segments = segments.toList(),
            totalVirtualBytes = totalVirtualBytes,
            lowestVirtualAddress = lowestAddress,
            highestVirtualAddress = highestAddress
        )
    }

    private fun failure(reason: String): MachOLoadPlanResult {
        return MachOLoadPlanResult(
            valid = false,
            architecture = null,
            fileType = null,
            segments = emptyList(),
            totalVirtualBytes = 0,
            lowestVirtualAddress = null,
            highestVirtualAddress = null,
            error = reason
        )
    }
}

