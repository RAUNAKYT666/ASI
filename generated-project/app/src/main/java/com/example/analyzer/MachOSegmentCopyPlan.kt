package com.example.analyzer

data class MachOSegmentCopyOperation(
    val segmentName: String,
    val sourceFileOffset: Long,
    val destinationOffset: Long,
    val bytesToCopy: Long,
    val zeroFillPrefixBytes: Long,
    val zeroFillAfterFileBytes: Long
)

data class MachOSegmentCopyPlanResult(
    val valid: Boolean,
    val operations: List<MachOSegmentCopyOperation>,
    val totalBytesToCopy: Long,
    val totalBytesToZeroFill: Long,
    val error: String? = null
)

object MachOSegmentCopyPlan {

    fun create(
        binary: ByteArray,
        plan: MachOLoadPlanResult,
        layout: MachOMemoryLayoutResult
    ): MachOSegmentCopyPlanResult {

        if (!plan.valid || !layout.valid) {
            return failure("A valid load plan and memory layout are required.")
        }

        if (binary.isEmpty()) {
            return failure("Executable binary is empty.")
        }

        if (plan.segments.size != layout.regions.size) {
            val nonEmptyCount = plan.segments.count {
                it.virtualSize > 0
            }

            if (nonEmptyCount != layout.regions.size) {
                return failure("Segment and memory region counts do not match.")
            }
        }

        val operations = mutableListOf<MachOSegmentCopyOperation>()
        var totalCopy = 0L
        var totalZeroFill = 0L
        var regionIndex = 0

        for (segment in plan.segments) {

            if (segment.virtualSize == 0L) continue

            if (regionIndex >= layout.regions.size) {
                return failure("A memory region is missing.")
            }

            val region = layout.regions[regionIndex]
            regionIndex++

            if (region.segmentName != segment.name ||
                region.virtualAddress != segment.virtualAddress
            ) {
                return failure("Memory region does not match its Mach-O segment.")
            }

            if (segment.fileOffset < 0 || segment.fileSize < 0) {
                return failure("Invalid source file range.")
            }

            if (
                segment.fileOffset > binary.size.toLong() ||
                segment.fileSize > binary.size.toLong() - segment.fileOffset
            ) {
                return failure("Segment data extends beyond the executable.")
            }

            val destinationOffset =
                segment.virtualAddress - region.mappedAddress

            if (destinationOffset < 0 ||
                destinationOffset > region.mappedSize
            ) {
                return failure("Invalid destination memory offset.")
            }

            if (segment.fileSize > region.mappedSize - destinationOffset) {
                return failure("Segment data does not fit its memory region.")
            }

            if (segment.virtualSize < segment.fileSize) {
                return failure("File data is larger than the virtual segment.")
            }

            val zeroPrefix = destinationOffset

            val zeroAfterFile =
                region.mappedSize - destinationOffset - segment.fileSize

            if (totalCopy > Long.MAX_VALUE - segment.fileSize) {
                return failure("Total copy size overflow.")
            }

            if (totalZeroFill > Long.MAX_VALUE - zeroPrefix - zeroAfterFile) {
                return failure("Total zero-fill size overflow.")
            }

            totalCopy += segment.fileSize
            totalZeroFill += zeroPrefix + zeroAfterFile

            operations.add(
                MachOSegmentCopyOperation(
                    segmentName = segment.name,
                    sourceFileOffset = segment.fileOffset,
                    destinationOffset = destinationOffset,
                    bytesToCopy = segment.fileSize,
                    zeroFillPrefixBytes = zeroPrefix,
                    zeroFillAfterFileBytes = zeroAfterFile
                )
            )
        }

        return MachOSegmentCopyPlanResult(
            valid = true,
            operations = operations,
            totalBytesToCopy = totalCopy,
            totalBytesToZeroFill = totalZeroFill
        )
    }

    private fun failure(reason: String) =
        MachOSegmentCopyPlanResult(
            valid = false,
            operations = emptyList(),
            totalBytesToCopy = 0,
            totalBytesToZeroFill = 0,
            error = reason
        )
}
