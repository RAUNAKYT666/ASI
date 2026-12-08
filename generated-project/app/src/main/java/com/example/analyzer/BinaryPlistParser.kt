package com.example.analyzer

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets

/**
 * Pure Kotlin parser for Apple binary property list files (`bplist00`).
 * Enforces strict offset, object-count, and recursion bounds to safely handle malformed inputs.
 */
object BinaryPlistParser {

    private val MAGIC_HEADER = "bplist00".toByteArray(StandardCharsets.US_ASCII)
    private const val TRAILER_SIZE = 32
    private const val MAX_OBJECTS = 65_536
    private const val MAX_DEPTH = 24

    fun isBinaryPlist(bytes: ByteArray): Boolean {
        if (bytes.size < MAGIC_HEADER.size + TRAILER_SIZE) return false
        for (i in MAGIC_HEADER.indices) {
            if (bytes[i] != MAGIC_HEADER[i]) return false
        }
        return true
    }

    fun parse(bytes: ByteArray): AppBundleMetadata {
        if (!isBinaryPlist(bytes)) {
            return AppBundleMetadata(
                plistFormat = PlistFormat.UNKNOWN,
                parseError = "File does not match Apple bplist00 header."
            )
        }

        return try {
            val trailerStart = bytes.size - TRAILER_SIZE
            val offsetIntSize = bytes[trailerStart + 6].toInt() and 0xFF
            val objectRefSize = bytes[trailerStart + 7].toInt() and 0xFF
            val numObjects = readLongBE(bytes, trailerStart + 8, 8)
            val topObject = readLongBE(bytes, trailerStart + 16, 8)
            val offsetTableOffset = readLongBE(bytes, trailerStart + 24, 8)

            if (offsetIntSize !in 1..8 || objectRefSize !in 1..8) {
                return errorMetadata("Invalid bplist integer/ref sizes ($offsetIntSize, $objectRefSize).")
            }
            if (numObjects <= 0 || numObjects > MAX_OBJECTS) {
                return errorMetadata("Unsupported bplist object count: $numObjects.")
            }
            if (topObject < 0 || topObject >= numObjects) {
                return errorMetadata("Invalid bplist topObject index: $topObject.")
            }

            val offsetTableEnd = offsetTableOffset + numObjects * offsetIntSize
            if (offsetTableOffset < MAGIC_HEADER.size || offsetTableEnd > trailerStart) {
                return errorMetadata("Corrupted bplist offset table bounds.")
            }

            val offsets = LongArray(numObjects.toInt())
            for (i in 0 until numObjects.toInt()) {
                val off = readLongBE(bytes, (offsetTableOffset + i * offsetIntSize).toInt(), offsetIntSize)
                if (off < MAGIC_HEADER.size || off >= offsetTableOffset) {
                    return errorMetadata("Out-of-bounds bplist object offset at index $i.")
                }
                offsets[i] = off
            }

            val reader = Reader(bytes, offsets, objectRefSize, offsetTableOffset.toInt())
            val root = reader.readObject(topObject.toInt(), depth = 0)
            @Suppress("UNCHECKED_CAST")
            val dict = root as? Map<String, Any?>
                ?: return errorMetadata("Binary Info.plist root object is not a dictionary.")

            PlistMetadataMapper.fromDictionary(dict, PlistFormat.BINARY)
        } catch (e: Exception) {
            errorMetadata("Failed to decode bplist00: ${e.message ?: "corrupt structure"}")
        }
    }

    private fun errorMetadata(message: String): AppBundleMetadata =
        AppBundleMetadata(plistFormat = PlistFormat.BINARY, parseError = message)

    private class Reader(
        private val data: ByteArray,
        private val offsets: LongArray,
        private val objectRefSize: Int,
        private val limitOffset: Int
    ) {
        fun readObject(objIndex: Int, depth: Int): Any? {
            if (depth > MAX_DEPTH) throw IllegalStateException("Max bplist recursion depth exceeded")
            if (objIndex < 0 || objIndex >= offsets.size) {
                throw IllegalArgumentException("Invalid object ref $objIndex")
            }

            val pos = offsets[objIndex].toInt()
            if (pos >= limitOffset) throw IllegalStateException("Object offset past payload")

            val marker = data[pos].toInt() and 0xFF
            val typeNibble = (marker ushr 4) and 0x0F
            val infoNibble = marker and 0x0F

            return when (typeNibble) {
                0x0 -> when (infoNibble) {
                    0x0 -> null
                    0x8 -> false
                    0x9 -> true
                    0xF -> null // fill
                    else -> null
                }
                0x1 -> {
                    val byteCount = 1 shl infoNibble
                    if (byteCount > 16 || pos + 1 + byteCount > limitOffset) {
                        throw IllegalStateException("Invalid bplist integer width")
                    }
                    readSignedIntBE(data, pos + 1, minOf(byteCount, 8))
                }
                0x2 -> {
                    val byteCount = 1 shl infoNibble
                    if (pos + 1 + byteCount > limitOffset) {
                        throw IllegalStateException("Truncated bplist real")
                    }
                    when (byteCount) {
                        4 -> ByteBuffer.wrap(data, pos + 1, 4).order(ByteOrder.BIG_ENDIAN).float.toDouble()
                        8 -> ByteBuffer.wrap(data, pos + 1, 8).order(ByteOrder.BIG_ENDIAN).double
                        else -> null
                    }
                }
                0x3 -> {
                    if (pos + 9 > limitOffset) throw IllegalStateException("Truncated bplist date")
                    ByteBuffer.wrap(data, pos + 1, 8).order(ByteOrder.BIG_ENDIAN).double
                }
                0x4 -> {
                    val (count, contentStart) = readLength(pos, infoNibble)
                    if (contentStart + count > limitOffset) throw IllegalStateException("Truncated bplist data")
                    data.copyOfRange(contentStart, contentStart + count)
                }
                0x5 -> {
                    val (count, contentStart) = readLength(pos, infoNibble)
                    if (contentStart + count > limitOffset) throw IllegalStateException("Truncated ASCII string")
                    String(data, contentStart, count, StandardCharsets.US_ASCII)
                }
                0x6 -> {
                    val (charCount, contentStart) = readLength(pos, infoNibble)
                    val byteCount = charCount * 2
                    if (contentStart + byteCount > limitOffset) throw IllegalStateException("Truncated UTF-16 string")
                    String(data, contentStart, byteCount, StandardCharsets.UTF_16BE)
                }
                0x8 -> {
                    val byteCount = infoNibble + 1
                    if (pos + 1 + byteCount > limitOffset) throw IllegalStateException("Truncated UID")
                    readLongBE(data, pos + 1, minOf(byteCount, 8))
                }
                0xA -> {
                    val (count, contentStart) = readLength(pos, infoNibble)
                    if (count > MAX_OBJECTS || contentStart + count * objectRefSize > limitOffset) {
                        throw IllegalStateException("Invalid bplist array bounds")
                    }
                    val result = ArrayList<Any?>(count)
                    for (i in 0 until count) {
                        val ref = readLongBE(data, contentStart + i * objectRefSize, objectRefSize).toInt()
                        result.add(readObject(ref, depth + 1))
                    }
                    result
                }
                0xD -> {
                    val (count, contentStart) = readLength(pos, infoNibble)
                    if (count > MAX_OBJECTS || contentStart + count * 2 * objectRefSize > limitOffset) {
                        throw IllegalStateException("Invalid bplist dict bounds")
                    }
                    val map = LinkedHashMap<String, Any?>(count)
                    val valuesStart = contentStart + count * objectRefSize
                    for (i in 0 until count) {
                        val keyRef = readLongBE(data, contentStart + i * objectRefSize, objectRefSize).toInt()
                        val valRef = readLongBE(data, valuesStart + i * objectRefSize, objectRefSize).toInt()
                        val keyObj = readObject(keyRef, depth + 1)
                        val valueObj = readObject(valRef, depth + 1)
                        if (keyObj is String) {
                            map[keyObj] = valueObj
                        }
                    }
                    map
                }
                else -> throw IllegalStateException("Unsupported bplist marker type 0x${typeNibble.toString(16)}")
            }
        }

        private fun readLength(pos: Int, infoNibble: Int): Pair<Int, Int> {
            if (infoNibble != 0xF) {
                return infoNibble to (pos + 1)
            }
            if (pos + 1 >= limitOffset) throw IllegalStateException("Truncated extended length")
            val intMarker = data[pos + 1].toInt() and 0xFF
            if ((intMarker ushr 4) != 0x1) {
                throw IllegalStateException("Expected integer marker for extended length")
            }
            val lenBytes = 1 shl (intMarker and 0x0F)
            if (lenBytes > 8 || pos + 2 + lenBytes > limitOffset) {
                throw IllegalStateException("Invalid extended length byte width")
            }
            val length = readLongBE(data, pos + 2, lenBytes)
            if (length < 0 || length > limitOffset) throw IllegalStateException("Length out of bounds")
            return length.toInt() to (pos + 2 + lenBytes)
        }
    }

    private fun readLongBE(bytes: ByteArray, offset: Int, length: Int): Long {
        var value = 0L
        for (i in 0 until length) {
            value = (value shl 8) or (bytes[offset + i].toLong() and 0xFFL)
        }
        return value
    }

    private fun readSignedIntBE(bytes: ByteArray, offset: Int, length: Int): Long {
        if (length == 0) return 0L
        var value = bytes[offset].toLong() // sign-extend if 8 bytes? For bplist unsigned big-endian except 8-byte signed
        value = if (length == 8) bytes[offset].toLong() else (bytes[offset].toLong() and 0xFFL)
        for (i in 1 until length) {
            value = (value shl 8) or (bytes[offset + i].toLong() and 0xFFL)
        }
        return value
    }
}
