package com.example.analyzer

data class MaterializedMachOSegment(
    val name: String,
    val bytes: ByteArray,
    val initialProtection: Int
)

data class MachOSegmentImageResult(
    val valid: Boolean,
    val segments: List<MaterializedMachOSegment>,
    val totalBytes: Long,
    val error: String? = null
)

object MachOSegmentImageBuilder {

    private const val MAX_TOTAL_BYTES = 64L * 1024L * 1024L
    private const val MAX_SEGMENT_BYTES = 16L * 1024L * 1024L

    fun build(
        binary: ByteArray,
        layout: MachOMemoryLayoutResult,
        copyPlan: MachOSegmentCopyPlanResult
    ): MachOSegmentImageResult {

        if (!layout.valid || !copyPlan.valid) {
            return failure("A valid memory layout and copy plan are required.")
        }

        if (layout.regions.size != copyPlan.operations.size) {
            return failure("Memory regions and copy operations do not match.")
        }

        val result = mutableListOf<MaterializedMachOSegment>()
        var totalBytes = 0L

        for (index in layout.regions.indices) {

            val region = layout.regions[index]
            val operation = copyPlan.operations[index]

            if (region.segmentName != operation.segmentName) {
                return failure("Segment names do not match.")
            }

            val size = region.mappedSize

            if (size <= 0 || size > MAX_SEGMENT_BYTES) {
                return failure("Segment exceeds the 16 MB safety limit.")
            }

            if (totalBytes > MAX_TOTAL_BYTES - size) {
                return failure("Total memory exceeds the 64 MB safety limit.")
            }

            if (size > Int.MAX_VALUE) {
                return failure("Segment is too large for a safe byte array.")
            }

            if (
                operation.sourceFileOffset < 0 ||
                operation.bytesToCopy < 0 ||
                operation.sourceFileOffset > binary.size.toLong() ||
                operation.bytesToCopy >
                    binary.size.toLong() - operation.sourceFileOffset
            ) {
                return failure("Executable source range is invalid.")
            }

            if (
                operation.destinationOffset < 0 ||
                operation.destinationOffset > size ||
                operation.bytesToCopy > size - operation.destinationOffset
            ) {
                return failure("Destination range is invalid.")
            }

            val expectedZeroAfter =
                size - operation.destinationOffset - operation.bytesToCopy

            if (operation.zeroFillPrefixBytes != operation.destinationOffset ||
                operation.zeroFillAfterFileBytes != expectedZeroAfter
            ) {
                return failure("Zero-fill instructions are inconsistent.")
            }

            // New byte arrays are zero-initialized by Kotlin.
            val segmentBytes = ByteArray(size.toInt())

            if (operation.bytesToCopy > 0) {
                System.arraycopy(
                    binary,
                    operation.sourceFileOffset.toInt(),
                    segmentBytes,
                    operation.destinationOffset.toInt(),
                    operation.bytesToCopy.toInt()
                )
            }

            result.add(
                MaterializedMachOSegment(
                    name = region.segmentName,
                    bytes = segmentBytes,
                    initialProtection = region.initialProtection
                )
            )

            totalBytes += size
        }

        return MachOSegmentImageResult(
            valid = true,
            segments = result,
            totalBytes = totalBytes
        )
    }

    private fun failure(reason: String) =
        MachOSegmentImageResult(
            valid = false,
            segments = emptyList(),
            totalBytes = 0,
            error = reason
        )
}
