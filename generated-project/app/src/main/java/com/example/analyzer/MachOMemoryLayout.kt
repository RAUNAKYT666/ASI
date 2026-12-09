package com.example.analyzer

data class MachOMemoryRegion(
    val segmentName: String,
    val virtualAddress: Long,
    val mappedAddress: Long,
    val mappedSize: Long,
    val fileOffset: Long,
    val fileSize: Long,
    val pageCount: Long,
    val initialProtection: Int
)

data class MachOMemoryLayoutResult(
    val valid: Boolean,
    val pageSize: Int,
    val totalMappedBytes: Long,
    val regions: List<MachOMemoryRegion>,
    val error: String? = null
)

object MachOMemoryLayout {

    private const val MAX_MAPPED_BYTES = 1024L * 1024L * 1024L

    fun create(
        plan: MachOLoadPlanResult,
        pageSize: Int = 4096
    ): MachOMemoryLayoutResult {

        if (!plan.valid || plan.segments.isEmpty()) {
            return failure(pageSize, "A valid Mach-O load plan is required.")
        }

        if (pageSize <= 0 || pageSize and (pageSize - 1) != 0) {
            return failure(pageSize, "Page size must be a positive power of two.")
        }

        val page = pageSize.toLong()
        val regions = mutableListOf<MachOMemoryRegion>()

        var totalMappedBytes = 0L

        for (segment in plan.segments) {

            if (segment.virtualSize == 0L) continue

            val start = segment.virtualAddress
            val size = segment.virtualSize

            if (start < 0 || size < 0 || start > Long.MAX_VALUE - size) {
                return failure(pageSize, "Invalid segment address range.")
            }

            val alignedStart = start / page * page
            val end = start + size

            if (end > Long.MAX_VALUE - (page - 1)) {
                return failure(pageSize, "Page alignment overflow.")
            }

            val alignedEnd = ((end + page - 1) / page) * page
            val mappedSize = alignedEnd - alignedStart

            if (mappedSize <= 0 || mappedSize > MAX_MAPPED_BYTES) {
                return failure(pageSize, "Segment mapping exceeds the safety limit.")
            }

            if (totalMappedBytes > MAX_MAPPED_BYTES - mappedSize) {
                return failure(pageSize, "Total mapped memory exceeds the safety limit.")
            }

            val pageCount = mappedSize / page

            regions.add(
                MachOMemoryRegion(
                    segmentName = segment.name,
                    virtualAddress = start,
                    mappedAddress = alignedStart,
                    mappedSize = mappedSize,
                    fileOffset = segment.fileOffset,
                    fileSize = segment.fileSize,
                    pageCount = pageCount,
                    initialProtection = segment.initialProtection
                )
            )

            totalMappedBytes += mappedSize
        }

        if (regions.isEmpty()) {
            return failure(pageSize, "No non-empty segments can be mapped.")
        }

        return MachOMemoryLayoutResult(
            valid = true,
            pageSize = pageSize,
            totalMappedBytes = totalMappedBytes,
            regions = regions
        )
    }

    private fun failure(
        pageSize: Int,
        reason: String
    ) = MachOMemoryLayoutResult(
        valid = false,
        pageSize = pageSize,
        totalMappedBytes = 0,
        regions = emptyList(),
        error = reason
    )
}

