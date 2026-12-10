package com.example.analyzer

import java.nio.ByteBuffer
import java.nio.ByteOrder

data class MachODyldDataRange(
    val name: String,
    val fileOffset: Long,
    val size: Long
)

data class MachODyldInfoResult(
    val valid: Boolean,
    val hasDyldInfo: Boolean,
    val hasChainedFixups: Boolean,
    val hasExportsTrie: Boolean,
    val dataRanges: List<MachODyldDataRange>,
    val error: String? = null
)

object MachODyldInfoParser {

    private const val MH_MAGIC_64 = 0xFEEDFACF
    private const val HEADER_SIZE = 32

    private const val LC_DYLD_INFO = 0x22
    private const val LC_DYLD_INFO_ONLY = -2147483614
    private const val LC_DYLD_CHAINED_FIXUPS = -2147483596
    private const val LC_DYLD_EXPORTS_TRIE = -2147483597

    private const val DYLD_INFO_COMMAND_SIZE = 48
    private const val LINKEDIT_DATA_COMMAND_SIZE = 16
    private const val MAX_COMMANDS = 4096

    fun inspect(binary: ByteArray): MachODyldInfoResult {
        if (binary.size < HEADER_SIZE) {
            return failure("Binary is too small.")
        }

        val buffer = ByteBuffer.wrap(binary)
            .order(ByteOrder.LITTLE_ENDIAN)

        if (buffer.getInt(0).toLong() != MH_MAGIC_64) {
            return failure("Expected a little-endian 64-bit Mach-O image.")
        }

        val commandCount = buffer.getInt(16)
        val commandBytes = buffer.getInt(20)

        if (commandCount < 0 || commandCount > MAX_COMMANDS) {
            return failure("Invalid load-command count.")
        }

        if (commandBytes < 0 ||
            commandBytes > binary.size - HEADER_SIZE
        ) {
            return failure("Load-command area exceeds the binary.")
        }

        val commandsEnd = HEADER_SIZE + commandBytes
        var cursor = HEADER_SIZE

        var hasDyldInfo = false
        var hasChainedFixups = false
        var hasExportsTrie = false

        val ranges = mutableListOf<MachODyldDataRange>()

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

            when (command) {
                LC_DYLD_INFO, LC_DYLD_INFO_ONLY -> {
                    if (commandSize < DYLD_INFO_COMMAND_SIZE) {
                        return failure("Truncated dyld info command.")
                    }

                    if (hasDyldInfo) {
                        return failure("Duplicate dyld info command.")
                    }

                    hasDyldInfo = true

                    val names = listOf(
                        "rebase",
                        "bind",
                        "weak_bind",
                        "lazy_bind",
                        "export"
                    )

                    for (index in names.indices) {
                        val offset = buffer.getInt(
                            cursor + 8 + index * 8
                        )

                        val size = buffer.getInt(
                            cursor + 12 + index * 8
                        )

                        val checked = validateRange(
                            binary.size,
                            offset,
                            size,
                            names[index]
                        )

                        if (checked != null) {
                            return failure(checked)
                        }

                        if (size > 0) {
                            ranges.add(
                                MachODyldDataRange(
                                    names[index],
                                    offset.toLong(),
                                    size.toLong()
                                )
                            )
                        }
                    }
                }

                LC_DYLD_CHAINED_FIXUPS,
                LC_DYLD_EXPORTS_TRIE -> {
                    if (commandSize < LINKEDIT_DATA_COMMAND_SIZE) {
                        return failure("Truncated linkedit data command.")
                    }

                    val isFixups =
                        command == LC_DYLD_CHAINED_FIXUPS

                    if (isFixups && hasChainedFixups) {
                        return failure("Duplicate chained-fixups command.")
                    }

                    if (!isFixups && hasExportsTrie) {
                        return failure("Duplicate exports-trie command.")
                    }

                    val offset = buffer.getInt(cursor + 8)
                    val size = buffer.getInt(cursor + 12)

                    val name = if (isFixups) {
                        "chained_fixups"
                    } else {
                        "exports_trie"
                    }

                    val checked = validateRange(
                        binary.size,
                        offset,
                        size,
                        name
                    )

                    if (checked != null) {
                        return failure(checked)
                    }

                    if (isFixups) {
                        hasChainedFixups = true
                    } else {
                        hasExportsTrie = true
                    }

                    if (size > 0) {
                        ranges.add(
                            MachODyldDataRange(
                                name,
                                offset.toLong(),
                                size.toLong()
                            )
                        )
                    }
                }
            }

            cursor += commandSize
        }

        if (cursor != commandsEnd) {
            return failure("Load-command area size does not match.")
        }

        return MachODyldInfoResult(
            valid = true,
            hasDyldInfo = hasDyldInfo,
            hasChainedFixups = hasChainedFixups,
            hasExportsTrie = hasExportsTrie,
            dataRanges = ranges
        )
    }

    private fun validateRange(
        binarySize: Int,
        offset: Int,
        size: Int,
        name: String
    ): String? {
        if (offset < 0 || size < 0) {
            return "Invalid $name data range."
        }

        if (offset > binarySize ||
            size > binarySize - offset
        ) {
            return "$name data extends beyond the executable."
        }

        return null
    }

    private fun failure(reason: String) =
        MachODyldInfoResult(
            valid = false,
            hasDyldInfo = false,
            hasChainedFixups = false,
            hasExportsTrie = false,
            dataRanges = emptyList(),
            error = reason
        )
}
