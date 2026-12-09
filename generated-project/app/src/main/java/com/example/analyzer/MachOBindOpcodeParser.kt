package com.example.analyzer

data class MachOBindOperation(
    val opcode: Int,
    val symbolName: String?,
    val libraryOrdinal: Long?,
    val bindType: Int,
    val addend: Long,
    val segmentIndex: Int?,
    val segmentOffset: Long?,
    val flags: Int
)

data class MachOBindResult(
    val valid: Boolean,
    val operations: List<MachOBindOperation>,
    val error: String? = null
)

object MachOBindOpcodeParser {

    private const val DONE = 0x00
    private const val SET_DYLIB_ORDINAL_IMM = 0x10
    private const val SET_DYLIB_ORDINAL_ULEB = 0x20
    private const val SET_DYLIB_SPECIAL_IMM = 0x30
    private const val SET_SYMBOL_TRAILING_FLAGS_IMM = 0x40
    private const val SET_TYPE_IMM = 0x50
    private const val SET_ADDEND_SLEB = 0x60
    private const val SET_SEGMENT_AND_OFFSET_ULEB = 0x70
    private const val ADD_ADDR_ULEB = 0x80
    private const val DO_BIND = 0x90
    private const val DO_BIND_ADD_ADDR_ULEB = 0xA0
    private const val DO_BIND_ADD_ADDR_IMM_SCALED = 0xB0
    private const val DO_BIND_ULEB_TIMES_SKIPPING_ULEB = 0xC0

    private const val MAX_OPERATIONS = 100_000
    private const val MAX_NAME_LENGTH = 4096
    private const val POINTER_SIZE = 8L

    fun inspect(data: ByteArray): MachOBindResult {
        val operations = mutableListOf<MachOBindOperation>()

        var position = 0
        var symbolName: String? = null
        var libraryOrdinal: Long? = null
        var bindType = 0
        var addend = 0L
        var segmentIndex: Int? = null
        var segmentOffset: Long? = null
        var symbolFlags = 0
        var finished = false

        fun readUleb(): Long? {
            var result = 0L
            var shift = 0
            var count = 0

            while (position < data.size && count < 10) {
                val value = data[position].toInt() and 0xFF
                position++
                count++

                val payload = value and 0x7F

                if (shift == 63 && payload > 1) return null

                result = result or (payload.toLong() shl shift)

                if ((value and 0x80) == 0) return result

                shift += 7
            }

            return null
        }

        fun readSleb(): Long? {
            var result = 0L
            var shift = 0
            var count = 0
            var byte: Int

            do {
                if (position >= data.size || count >= 10) {
                    return null
                }

                byte = data[position].toInt() and 0xFF
                position++
                count++

                val payload = byte and 0x7F

                if (shift == 63 && payload != 0 && payload != 0x7F) {
                    return null
                }

                result = result or (payload.toLong() shl shift)
                shift += 7
            } while ((byte and 0x80) != 0)

            if (shift < 64 && (byte and 0x40) != 0) {
                result = result or (-1L shl shift)
            }

            return result
        }

        fun readCString(): String? {
            val start = position

            while (position < data.size &&
                data[position] != 0.toByte()
            ) {
                if (position - start >= MAX_NAME_LENGTH) {
                    return null
                }
                position++
            }

            if (position >= data.size) return null

            val name = String(
                data,
                start,
                position - start,
                Charsets.UTF_8
            )

            position++
            return name
        }

        fun addOperation(opcode: Int): String? {
            if (operations.size >= MAX_OPERATIONS) {
                return "Bind operation limit exceeded."
            }

            if (symbolName == null ||
                libraryOrdinal == null ||
                segmentIndex == null ||
                segmentOffset == null
            ) {
                return "Bind information is incomplete."
            }

            operations.add(
                MachOBindOperation(
                    opcode = opcode,
                    symbolName = symbolName,
                    libraryOrdinal = libraryOrdinal,
                    bindType = bindType,
                    addend = addend,
                    segmentIndex = segmentIndex,
                    segmentOffset = segmentOffset,
                    flags = symbolFlags
                )
            )

            return null
        }

        fun advance(amount: Long): Boolean {
            val current = segmentOffset ?: return false

            if (amount < 0 || current > Long.MAX_VALUE - amount) {
                return false
            }

            segmentOffset = current + amount
            return true
        }

        while (position < data.size && !finished) {
            val byte = data[position].toInt() and 0xFF
            position++

            val opcode = byte and 0xF0
            val immediate = byte and 0x0F

            when (opcode) {
                DONE -> {
                    if (immediate != 0) {
                        return failure("Invalid DONE opcode.")
                    }
                    finished = true
                }

                SET_DYLIB_ORDINAL_IMM -> {
                    libraryOrdinal = immediate.toLong()
                }

                SET_DYLIB_ORDINAL_ULEB -> {
                    libraryOrdinal = readUleb()
                        ?: return failure("Invalid library ordinal.")
                }

                SET_DYLIB_SPECIAL_IMM -> {
                    libraryOrdinal = if (immediate == 0) {
                        0L
                    } else {
                        (immediate - 16).toLong()
                    }
                }

                SET_SYMBOL_TRAILING_FLAGS_IMM -> {
                    symbolName = readCString()
                        ?: return failure("Invalid symbol name.")
                    symbolFlags = immediate
                }

                SET_TYPE_IMM -> {
                    if (immediate !in 1..3) {
                        return failure("Unsupported bind type.")
                    }
                    bindType = immediate
                }

                SET_ADDEND_SLEB -> {
                    addend = readSleb()
                        ?: return failure("Invalid bind addend.")
                }

                SET_SEGMENT_AND_OFFSET_ULEB -> {
                    val offset = readUleb()
                        ?: return failure("Invalid segment offset.")

                    segmentIndex = immediate
                    segmentOffset = offset
                }

                ADD_ADDR_ULEB -> {
                    val amount = readUleb()
                        ?: return failure("Invalid address increment.")

                    if (!advance(amount)) {
                        return failure("Address increment overflow.")
                    }
                }

                DO_BIND -> {
                    val error = addOperation(opcode)
                    if (error != null) return failure(error)

                    if (!advance(POINTER_SIZE)) {
                        return failure("Bind address overflow.")
                    }
                }

                DO_BIND_ADD_ADDR_ULEB -> {
                    val skip = readUleb()
                        ?: return failure("Invalid bind skip.")

                    val error = addOperation(opcode)
                    if (error != null) return failure(error)

                    if (skip > Long.MAX_VALUE - POINTER_SIZE ||
                        !advance(POINTER_SIZE + skip)
                    ) {
                        return failure("Bind address overflow.")
                    }
                }

                DO_BIND_ADD_ADDR_IMM_SCALED -> {
                    val skip = immediate.toLong() * POINTER_SIZE

                    val error = addOperation(opcode)
                    if (error != null) return failure(error)

                    if (!advance(POINTER_SIZE + skip)) {
                        return failure("Bind address overflow.")
                    }
                }

                DO_BIND_ULEB_TIMES_SKIPPING_ULEB -> {
                    val count = readUleb()
                        ?: return failure("Invalid bind count.")

                    val skip = readUleb()
                        ?: return failure("Invalid bind skip.")

                    if (count > MAX_OPERATIONS.toLong() ||
                        count > MAX_OPERATIONS - operations.size
                    ) {
                        return failure("Bind operation limit exceeded.")
                    }

                    repeat(count.toInt()) {
                        val error = addOperation(opcode)
                        if (error != null) return failure(error)

                        if (skip > Long.MAX_VALUE - POINTER_SIZE ||
                            !advance(POINTER_SIZE + skip)
                        ) {
                            return failure("Bind address overflow.")
                        }
                    }
                }

                else -> {
                    return failure("Unknown or unsupported bind opcode.")
                }
            }
        }

        if (!finished) {
            return failure("Bind stream has no DONE opcode.")
        }

        return MachOBindResult(
            valid = true,
            operations = operations
        )
    }

    private fun failure(reason: String) =
        MachOBindResult(
            valid = false,
            operations = emptyList(),
            error = reason
        )
}
