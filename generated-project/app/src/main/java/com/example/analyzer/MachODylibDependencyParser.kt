package com.example.analyzer

import java.nio.ByteBuffer
import java.nio.ByteOrder

data class MachODylibDependency(
    val name: String,
    val commandType: String,
    val timestamp: Long,
    val currentVersion: Long,
    val compatibilityVersion: Long
)

data class MachODylibDependencyResult(
    val valid: Boolean,
    val dependencies: List<MachODylibDependency>,
    val installName: String?,
    val error: String? = null
)

object MachODylibDependencyParser {

    private const val HEADER_SIZE = 32
    private const val MH_MAGIC_64 = 0xFEEDFACF
    private const val MAX_COMMANDS = 4096

    private const val LC_LOAD_DYLIB = 0x0C
    private const val LC_ID_DYLIB = 0x0D
    private const val LC_LOAD_WEAK_DYLIB = -2147483624
    private const val LC_REEXPORT_DYLIB = -2147483617
    private const val LC_LOAD_UPWARD_DYLIB = -2147483609
    private const val LC_LAZY_LOAD_DYLIB = 0x20

    private const val DYLIB_COMMAND_SIZE = 24
    private const val MAX_NAME_LENGTH = 4096

    fun inspect(binary: ByteArray): MachODylibDependencyResult {
        if (binary.size < HEADER_SIZE) {
            return failure("Binary is too small.")
        }

        val buffer = ByteBuffer.wrap(binary)
            .order(ByteOrder.LITTLE_ENDIAN)

        if (buffer.getInt(0).toLong() != MH_MAGIC_64) {
            return failure("Unsupported Mach-O header.")
        }

        val commandCount = buffer.getInt(16)
        val commandBytes = buffer.getInt(20)

        if (commandCount < 0 || commandCount > MAX_COMMANDS) {
            return failure("Invalid load-command count.")
        }

        if (commandBytes < 0 ||
            commandBytes > binary.size - HEADER_SIZE
        ) {
            return failure("Invalid load-command area.")
        }

        val commandsEnd = HEADER_SIZE + commandBytes
        var cursor = HEADER_SIZE

        val dependencies = mutableListOf<MachODylibDependency>()
        var installName: String? = null

        repeat(commandCount) {
            if (cursor > commandsEnd - 8) {
                return failure("Truncated load command.")
            }

            val command = buffer.getInt(cursor)
            val commandSize = buffer.getInt(cursor + 4)

            if (commandSize < 8 ||
                commandSize > commandsEnd - cursor
            ) {
                return failure("Invalid load-command size.")
            }

            val type = when (command) {
                LC_LOAD_DYLIB -> "load"
                LC_LOAD_WEAK_DYLIB -> "weak"
                LC_REEXPORT_DYLIB -> "reexport"
                LC_LOAD_UPWARD_DYLIB -> "upward"
                LC_LAZY_LOAD_DYLIB -> "lazy"
                LC_ID_DYLIB -> "install_name"
                else -> null
            }

            if (type != null) {
                if (commandSize < DYLIB_COMMAND_SIZE) {
                    return failure("Truncated dylib command.")
                }

                val nameOffset = buffer.getInt(cursor + 8)
                val timestamp = buffer.getInt(cursor + 12)
                    .toLong() and 0xFFFFFFFFL
                val currentVersion = buffer.getInt(cursor + 16)
                    .toLong() and 0xFFFFFFFFL
                val compatibilityVersion = buffer.getInt(cursor + 20)
                    .toLong() and 0xFFFFFFFFL

                if (nameOffset < DYLIB_COMMAND_SIZE ||
                    nameOffset >= commandSize
                ) {
                    return failure("Invalid library-name offset.")
                }

                val nameStart = cursor + nameOffset
                val nameEnd = cursor + commandSize

                val name = readCString(
                    binary,
                    nameStart,
                    nameEnd
                ) ?: return failure("Invalid library name.")

                if (name.isBlank()) {
                    return failure("Empty library name.")
                }

                if (type == "install_name") {
                    if (installName != null) {
                        return failure("Duplicate install-name command.")
                    }

                    installName = name
                } else {
                    dependencies.add(
                        MachODylibDependency(
                            name = name,
                            commandType = type,
                            timestamp = timestamp,
                            currentVersion = currentVersion,
                            compatibilityVersion = compatibilityVersion
                        )
                    )
                }
            }

            cursor += commandSize
        }

        if (cursor != commandsEnd) {
            return failure("Load-command size mismatch.")
        }

        return MachODylibDependencyResult(
            valid = true,
            dependencies = dependencies,
            installName = installName
        )
    }

    private fun readCString(
        binary: ByteArray,
        start: Int,
        end: Int
    ): String? {
        if (start < 0 || end > binary.size ||
            start >= end || end - start > MAX_NAME_LENGTH
        ) {
            return null
        }

        var position = start

        while (position < end && binary[position] != 0.toByte()) {
            position++
        }

        if (position == end) {
            return null
        }

        return try {
            String(
                binary,
                start,
                position - start,
                Charsets.UTF_8
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun failure(reason: String) =
        MachODylibDependencyResult(
            valid = false,
            dependencies = emptyList(),
            installName = null,
            error = reason
        )
}
