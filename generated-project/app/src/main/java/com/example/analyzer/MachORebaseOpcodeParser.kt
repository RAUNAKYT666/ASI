package com.example.analyzer

data class MachORebaseOperation(
    val opcode: Int,
    val type: Int,
    val segmentIndex: Int?,
    val segmentOffset: Long?,
    val count: Long,
    val skip: Long
)

data class MachORebaseResult(
    val valid: Boolean,
    val operations: List<MachORebaseOperation>,
    val error: String? = null
)

object MachORebaseOpcodeParser {

    private const val DONE = 0x00
    private const val SET_TYPE_IMM = 0x10
    private const val SET_SEGMENT_AND_OFFSET = 0x20
    private const val ADD_ADDR_ULEB = 0x30
    private const val ADD_ADDR_IMM_SCALED = 0x40
    private const val DO_REBASE_IMM_TIMES = 0x50
    private const val DO_REBASE_ULEB_TIMES = 0x60
    private const val DO_REBASE_ADD_ADDR_ULEB = 0x70
    private const val DO_REBASE_ULEB_TIMES_SKIPPING_ULEB = 0x80

    private const val POINTER_SIZE = 8L
    private const val MAX_OPERATIONS = 100_000
    private const val MAX_REBASE_ACTIONS = 10_000_000L
    private const val MAX_ULEB_BYTES = 10

    fun inspect(data: ByteArray): MachORebaseResult {
        val operations = mutableListOf<MachORebaseOperation>()

        var position = 0
        var type = 0
        var segmentIndex: Int? = null
        var segmentOffset: Long? = null
        var finished = false
        var totalActions = 0L

        fun readUleb(): Long? {
            var result = 0L
            var shift = 0
            var count = 0

            while (
                position < data.size &&
                count < MAX_ULEB_BYTES
            ) {
                val value = data[position].toInt() and 0xFF
                position++
                count++

                val payload = value and 0x7F

                if (shift == 63 && payload > 1) {
                    return null
                }

                result = result or (payload.toLong() shl shift)

                if ((value and 0x80) == 0) {
                    return result
                }

                shift += 7
            }

            return null
        }

        fun advanceAddress(amount: Long): Boolean {
            val current = segmentOffset ?: return false

            if (amount < 0 || current > Long.MAX_VALUE - amount) {
                return false
            }

            segmentOffset = current + amount
            return true
        }

        fun addOperation(
            opcode: Int,
            count: Long = 1,
            skip: Long = 0
        ): String? {
            if (operations.size >= MAX_OPERATIONS) {
                return "Rebase operation limit exceeded."
            }

            if (count < 0 || skip < 0) {
                return "Invalid rebase operation values."
            }

            if (count > MAX_REBASE_ACTIONS - totalActions) {
                return "Rebase action limit exceeded."
            }

            val currentOffset = segmentOffset
                ?: return "Rebase segment is not set."

            if (segmentIndex == null) {
                return "Rebase segment is not set."
            }

            operations.add(
                MachORebaseOperation(
                    opcode = opcode,
                    type = type,
                    segmentIndex = segmentIndex,
                    segmentOffset = currentOffset,
                    count = count,
                    skip = skip
                )
            )

            totalActions += count

            val stride = POINTER_SIZE + skip

            if (count > 0) {
                if (stride <= 0 ||
                    count > Long.MAX_VALUE / stride
                ) {
                    return "Rebase address calculation overflow."
                }

                val advance = count * stride

                if (!advanceAddress(advance)) {
                    return "Rebase address overflow."
                }
            }

            return null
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

                SET_TYPE_IMM -> {
                    if (immediate !in 1..3) {
                        return failure("Unsupported rebase type.")
                    }

                    type = immediate
                }

                SET_SEGMENT_AND_OFFSET -> {
                    val offset = readUleb()
                        ?: return failure("Invalid segment offset.")

                    segmentIndex = immediate
                    segmentOffset = offset
                }

                ADD_ADDR_ULEB -> {
                    val amount = readUleb()
                        ?: return failure("Invalid address increment.")

                    if (!advanceAddress(amount)) {
                        return failure("Address increment overflow.")
                    }
                }

                ADD_ADDR_IMM_SCALED -> {
                    val amount = immediate.toLong() * POINTER_SIZE

                    if (!advanceAddress(amount)) {
                        return failure("Scaled address overflow.")
                    }
                }

                DO_REBASE_IMM_TIMES -> {
                    val error = addOperation(
                        opcode = opcode,
                        count = immediate.toLong()
                    )

                    if (error != null) {
                        return failure(error)
                    }
                }

                DO_REBASE_ULEB_TIMES -> {
                    val count = readUleb()
                        ?: return failure("Invalid rebase count.")

                    val error = addOperation(
                        opcode = opcode,
                        count = count
                    )

                    if (error != null) {
                        return failure(error)
                    }
                }

                DO_REBASE_ADD_ADDR_ULEB -> {
                    val skip = readUleb()
                        ?: return failure("Invalid rebase skip.")

                    val error = addOperation(
                        opcode = opcode,
                        count = 1,
                        skip = skip
                    )

                    if (error != null) {
                        return failure(error)
                    }
                }

                DO_REBASE_ULEB_TIMES_SKIPPING_ULEB -> {
                    val count = readUleb()
                        ?: return failure("Invalid rebase count.")

                    val skip = readUleb()
                        ?: return failure("Invalid rebase skip.")

                    val error = addOperation(
                        opcode = opcode,
                        count = count,
                        skip = skip
                    )

                    if (error != null) {
                        return failure(error)
                    }
                }

                else -> {
                    return failure("Unknown rebase opcode.")
                }
            }
        }

        if (!finished) {
            return failure("Rebase stream has no DONE opcode.")
        }

        return MachORebaseResult(
            valid = true,
            operations = operations
        )
    }

    private fun failure(reason: String) =
        MachORebaseResult(
            valid = false,
            operations = emptyList(),
            error = reason
        )
}
