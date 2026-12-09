
package com.example.analyzer

data class MachOExportSymbol(
    val name: String,
    val flags: Long,
    val address: Long?,
    val reexportOrdinal: Long?,
    val importedName: String?
)

data class MachOExportTrieResult(
    val valid: Boolean,
    val symbols: List<MachOExportSymbol>,
    val error: String? = null
)

object MachOExportTrieParser {

    private const val MAX_SYMBOLS = 100_000
    private const val MAX_DEPTH = 256
    private const val MAX_NAME_LENGTH = 4096

    private const val FLAG_REEXPORT = 0x08L
    private const val FLAG_STUB_AND_RESOLVER = 0x10L

    fun inspect(data: ByteArray): MachOExportTrieResult {
        if (data.isEmpty()) {
            return failure("Export trie is empty.")
        }

        val symbols = mutableListOf<MachOExportSymbol>()
        val activeOffsets = mutableSetOf<Int>()
        var visitedNodes = 0

        fun readUleb(
            bytes: ByteArray,
            start: Int,
            limit: Int
        ): Pair<Long, Int>? {
            var value = 0L
            var shift = 0
            var position = start

            while (position < limit && shift < 64) {
                val current = bytes[position].toInt() and 0xFF
                position++

                val payload = current and 0x7F

                if (shift == 63 && payload > 1) {
                    return null
                }

                value = value or (payload.toLong() shl shift)

                if ((current and 0x80) == 0) {
                    return Pair(value, position)
                }

                shift += 7
            }

            return null
        }

        fun readCString(
            bytes: ByteArray,
            start: Int,
            limit: Int
        ): Pair<String, Int>? {
            if (start < 0 || start >= limit ||
                limit > bytes.size
            ) {
                return null
            }

            var end = start

            while (end < limit &&
                bytes[end] != 0.toByte()
            ) {
                if (end - start >= MAX_NAME_LENGTH) {
                    return null
                }
                end++
            }

            if (end >= limit) {
                return null
            }

            val name = String(
                bytes,
                start,
                end - start,
                Charsets.UTF_8
            )

            return Pair(name, end + 1)
        }

        fun visit(
            offset: Int,
            prefix: String,
            depth: Int
        ): String? {
            if (depth > MAX_DEPTH) {
                return "Export trie is too deeply nested."
            }

            if (offset < 0 || offset >= data.size) {
                return "Export trie node offset is invalid."
            }

            if (!activeOffsets.add(offset)) {
                return "Export trie contains a cycle."
            }

            visitedNodes++

            if (visitedNodes > MAX_SYMBOLS) {
                activeOffsets.remove(offset)
                return "Export trie exceeds the node limit."
            }

            val terminalResult = readUleb(
                data,
                offset,
                data.size
            )

            if (terminalResult == null) {
                activeOffsets.remove(offset)
                return "Invalid terminal-size encoding."
            }

            val terminalSize = terminalResult.first
            val terminalStart = terminalResult.second

            if (terminalSize < 0 ||
                terminalSize > data.size - terminalStart
            ) {
                activeOffsets.remove(offset)
                return "Terminal data exceeds the trie."
            }

            val terminalEnd =
                terminalStart + terminalSize.toInt()

            if (terminalSize > 0) {
                val flagsResult = readUleb(
                    data,
                    terminalStart,
                    terminalEnd
                )

                if (flagsResult == null) {
                    activeOffsets.remove(offset)
                    return "Invalid export flags."
                }

                val flags = flagsResult.first
                var position = flagsResult.second

                var address: Long? = null
                var ordinal: Long? = null
                var importedName: String? = null

                if ((flags and FLAG_REEXPORT) != 0L) {
                    val ordinalResult = readUleb(
                        data,
                        position,
                        terminalEnd
                    )

                    if (ordinalResult == null) {
                        activeOffsets.remove(offset)
                        return "Invalid reexport ordinal."
                    }

                    ordinal = ordinalResult.first
                    position = ordinalResult.second

                    val importedResult = readCString(
                        data,
                        position,
                        terminalEnd
                    )

                    if (importedResult == null) {
                        activeOffsets.remove(offset)
                        return "Invalid reexport name."
                    }

                    importedName = importedResult.first
                } else {
                    val addressResult = readUleb(
                        data,
                        position,
                        terminalEnd
                    )

                    if (addressResult == null) {
                        activeOffsets.remove(offset)
                        return "Invalid export address."
                    }

                    address = addressResult.first
                    position = addressResult.second

                    if ((flags and FLAG_STUB_AND_RESOLVER) != 0L) {
                        val resolverResult = readUleb(
                            data,
                            position,
                            terminalEnd
                        )

                        if (resolverResult == null) {
                            activeOffsets.remove(offset)
                            return "Invalid resolver address."
                        }

                        position = resolverResult.second
                    }
                }

                if (position > terminalEnd) {
                    activeOffsets.remove(offset)
                    return "Invalid terminal data."
                }

                if (symbols.size >= MAX_SYMBOLS) {
                    activeOffsets.remove(offset)
                    return "Export symbol limit exceeded."
                }

                symbols.add(
                    MachOExportSymbol(
                        name = prefix,
                        flags = flags,
                        address = address,
                        reexportOrdinal = ordinal,
                        importedName = importedName
                    )
                )
            }

            var position = terminalEnd

            if (position >= data.size) {
                activeOffsets.remove(offset)
                return "Missing child count."
            }

            val childCount =
                data[position].toInt() and 0xFF
            position++

            repeat(childCount) {
                val edge = readCString(
                    data,
                    position,
                    data.size
                )

                if (edge == null) {
                    activeOffsets.remove(offset)
                    return "Invalid child edge name."
                }

                val edgeName = edge.first
                position = edge.second

                val childOffset = readUleb(
                    data,
                    position,
                    data.size
                )

                if (childOffset == null ||
                    childOffset.first > Int.MAX_VALUE
                ) {
                    activeOffsets.remove(offset)
                    return "Invalid child node offset."
                }

                position = childOffset.second

                val error = visit(
                    childOffset.first.toInt(),
                    prefix + edgeName,
                    depth + 1
                )

                if (error != null) {
                    activeOffsets.remove(offset)
                    return error
                }
            }

            activeOffsets.remove(offset)
            return null
        }

        val error = visit(0, "", 0)

        if (error != null) {
            return failure(error)
        }

        return MachOExportTrieResult(
            valid = true,
            symbols = symbols
        )
    }

    private fun failure(reason: String) =
        MachOExportTrieResult(
            valid = false,
            symbols = emptyList(),
            error = reason
        )
}
