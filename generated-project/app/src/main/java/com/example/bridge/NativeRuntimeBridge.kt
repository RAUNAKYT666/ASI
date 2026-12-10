package com.example.bridge

import android.os.Build
import com.example.analyzer.MachOMemoryLayoutResult
import com.example.analyzer.MachOSegmentCopyPlanResult

/**
 * JNI boundary between the Android app and the ASI native runtime.
 *
 * Native segment mapping stages validated bytes in temporary memory.
 * It does NOT execute iOS code or provide a complete Mach-O loader.
 */
object NativeRuntimeBridge {

    private const val NATIVE_LIB_NAME = "asi_runtime"
    private const val MAX_SEGMENTS = 256
    private const val MAX_SEGMENT_BYTES = 16L * 1024L * 1024L
    private const val MAX_TOTAL_BYTES = 64L * 1024L * 1024L

    @Volatile
    private var loadAttempted = false

    @Volatile
    private var libraryLoaded = false

    @Volatile
    private var loadErrorReason: String? = null

    private fun ensureLibraryLoadAttempted() {
        if (loadAttempted) return

        synchronized(this) {
            if (loadAttempted) return

            try {
                System.loadLibrary(NATIVE_LIB_NAME)
                libraryLoaded = true
                loadErrorReason = null
            } catch (e: UnsatisfiedLinkError) {
                libraryLoaded = false
                loadErrorReason = e.message
                    ?: "Native library could not be loaded."
            } catch (e: SecurityException) {
                libraryLoaded = false
                loadErrorReason = e.message
                    ?: "Native library loading was blocked."
            } finally {
                loadAttempted = true
            }
        }
    }

    fun isNativeLibraryAvailable(): Boolean {
        ensureLibraryLoadAttempted()
        return libraryLoaded
    }

    /**
     * Safely stages validated Mach-O segments in temporary native memory.
     *
     * Returns null if validation, limits, or native mapping fail.
     * The returned object never exposes the native pointer.
     *
     * This is NOT an executable iOS runtime.
     */
    fun mapMachOSegments(
        binaryBytes: ByteArray,
        layout: MachOMemoryLayoutResult,
        copyPlan: MachOSegmentCopyPlanResult
    ): NativeMappedSegments? {

        ensureLibraryLoadAttempted()

        if (!libraryLoaded) return null
        if (binaryBytes.isEmpty()) return null
        if (!layout.valid || !copyPlan.valid) return null

        val regions = layout.regions
        val operations = copyPlan.operations

        if (regions.isEmpty() || regions.size != operations.size) {
            return null
        }

        if (regions.size > MAX_SEGMENTS) return null
        if (layout.totalMappedBytes <= 0L ||
            layout.totalMappedBytes > MAX_TOTAL_BYTES
        ) {
            return null
        }

        val sourceOffsets = LongArray(regions.size)
        val copySizes = LongArray(regions.size)
        val mappedSizes = LongArray(regions.size)
        val destinationOffsets = LongArray(regions.size)
        val protections = IntArray(regions.size)

        var totalMapped = 0L

        for (index in regions.indices) {
            val region = regions[index]
            val operation = operations[index]

            if (region.segmentName != operation.segmentName) {
                return null
            }

            val source = operation.sourceFileOffset
            val copySize = operation.bytesToCopy
            val mappedSize = region.mappedSize
            val destination = operation.destinationOffset
            val protection = region.initialProtection

            if (source < 0L || copySize < 0L ||
                mappedSize <= 0L || destination < 0L
            ) {
                return null
            }

            if (mappedSize > MAX_SEGMENT_BYTES) return null

            if (source > binaryBytes.size.toLong() ||
                copySize > binaryBytes.size.toLong() - source
            ) {
                return null
            }

            if (destination > mappedSize ||
                copySize > mappedSize - destination
            ) {
                return null
            }

            if (protection < 0 || (protection and 7.inv()) != 0) {
                return null
            }

            // Reject writable + executable permissions.
            if ((protection and 2) != 0 &&
                (protection and 4) != 0
            ) {
                return null
            }

            if (totalMapped > MAX_TOTAL_BYTES - mappedSize) {
                return null
            }

            totalMapped += mappedSize

            sourceOffsets[index] = source
            copySizes[index] = copySize
            mappedSizes[index] = mappedSize
            destinationOffsets[index] = destination
            protections[index] = protection
        }

        if (totalMapped != layout.totalMappedBytes) return null

        val nativeHandle = runCatching {
            nativeMapSegments(
                binaryBytes,
                sourceOffsets,
                copySizes,
                mappedSizes,
                destinationOffsets,
                protections
            )
        }.getOrDefault(0L)

        if (nativeHandle == 0L) return null

        return NativeMappedSegments(
            nativeHandle,
            regions.size,
            totalMapped
        )
    }

    /**
     * Opaque owner of temporary native segment mappings.
     * release() can release the handle only once.
     */
    class NativeMappedSegments internal constructor(
        handle: Long,
        val segmentCount: Int,
        val totalMappedBytes: Long
    ) {
        private var nativeHandle: Long = handle

        val isReleased: Boolean
            @Synchronized get() = nativeHandle == 0L

        @Synchronized
        fun release(): Boolean {
            val handle = nativeHandle

            if (handle == 0L) return false

            // Clear the handle before calling native code so that
            // repeated calls cannot release the same mapping twice.
            nativeHandle = 0L

            return runCatching {
                nativeReleaseMappedSegments(handle)
            }.getOrDefault(false)
        }
    }

    /**
     * Returns the number of valid Mach-O load commands.
     *
     * null = native library unavailable
     * -1 = unsupported or invalid Mach-O header
     * -2 = malformed or truncated load commands
     * 0 or higher = successfully inspected command count
     */
    fun inspectMachOLoadCommands(binaryBytes: ByteArray): Int? {
        ensureLibraryLoadAttempted()

        if (!libraryLoaded) return null
        if (binaryBytes.size < 32) return -1

        return runCatching {
            nativeInspectMachOLoadCommands(binaryBytes)
        }.getOrDefault(-2)
    }

    fun inspectRuntimeState(): NativeRuntimeState {
        ensureLibraryLoadAttempted()

        val hostAbis = Build.SUPPORTED_ABIS?.toList().orEmpty()

        val jniProtocol = if (libraryLoaded) {
            runCatching {
                nativeGetProtocolVersion()
            }.getOrDefault("unavailable")
        } else {
            "0.1.0-prep (native library unavailable)"
        }

        val initStatus = if (libraryLoaded) {
            when (runCatching {
                nativeGetSubsystemState()
            }.getOrDefault(-1)) {
                4 -> "Initialized"
                2 -> "Bridge loaded — dyld/Mach-O runtime not installed"
                else -> "Bridge loaded — subsystem uninitialized"
            }
        } else {
            "Native iOS runtime not installed."
        }

        return NativeRuntimeState(
            runtimeVersion = "0.2.0 (Native Segment Mapping)",
            statusHeadline = "Native iOS runtime not installed.",
            initializationStatus = initStatus,
            nativeLibraryName = "lib$NATIVE_LIB_NAME.so",
            nativeLibraryAvailable = libraryLoaded,
            loadDiagnosticMessage = loadErrorReason
                ?: "Native segment staging is available; iOS execution is not implemented.",
            jniProtocolVersion = jniProtocol,
            hostDeviceAbis = hostAbis,
            targetRuntimeArch = "arm64-v8a (Darwin arm64)",
            components = buildComponentMatrix(libraryLoaded)
        )
    }

    private fun buildComponentMatrix(
        nativeLibLoaded: Boolean
    ): List<RuntimeComponentStatus> {
        return listOf(
            RuntimeComponentStatus(
                id = "saf_importer",
                name = "SAF Streaming IPA Importer",
                layer = "Android SDK / Storage",
                description = "Reads IPA archives locally using Android's Storage Access Framework.",
                availability = ComponentAvailability.IMPLEMENTED
            ),
            RuntimeComponentStatus(
                id = "plist_parser",
                name = "XML & Binary Info.plist Parser",
                layer = "Package Analyzer",
                description = "Reads application property-list metadata.",
                availability = ComponentAvailability.IMPLEMENTED
            ),
            RuntimeComponentStatus(
                id = "macho_inspector",
                name = "Mach-O Load Command Inspector",
                layer = "Native Binary Analyzer",
                description = "Validates supported 64-bit Mach-O headers and load-command boundaries.",
                availability = if (nativeLibLoaded) {
                    ComponentAvailability.IMPLEMENTED
                } else {
                    ComponentAvailability.PREPARED_STUB
                }
            ),
            RuntimeComponentStatus(
                id = "native_segment_mapper",
                name = "Native Mach-O Segment Mapper",
                layer = "Native Memory",
                description = "Stages validated segment bytes in temporary non-executable native memory.",
                availability = if (nativeLibLoaded) {
                    ComponentAvailability.IMPLEMENTED
                } else {
                    ComponentAvailability.PREPARED_STUB
                }
            ),
            RuntimeComponentStatus(
                id = "compat_engine",
                name = "Compatibility Assessment",
                layer = "Diagnostics",
                description = "Reports known compatibility gaps and binary information.",
                availability = ComponentAvailability.IMPLEMENTED
            ),
            RuntimeComponentStatus(
                id = "jni_bridge",
                name = "JNI Native Bridge",
                layer = "Bridge / NDK C++",
                description = "Connects Kotlin to the native ASI library.",
                availability = if (nativeLibLoaded) {
                    ComponentAvailability.IMPLEMENTED
                } else {
                    ComponentAvailability.PREPARED_STUB
                }
            ),
            RuntimeComponentStatus(
                id = "macho_loader",
                name = "Darwin Mach-O User-Space Loader",
                layer = "Native Runtime",
                description = "Relocations, imports, symbol resolution and iOS code execution are not implemented.",
                availability = ComponentAvailability.NOT_IMPLEMENTED
            ),
            RuntimeComponentStatus(
                id = "syscall_shim",
                name = "XNU / BSD Syscall Translation",
                layer = "Kernel Compatibility",
                description = "Darwin system-call translation is not implemented.",
                availability = ComponentAvailability.NOT_IMPLEMENTED
            ),
            RuntimeComponentStatus(
                id = "objc_swift_runtime",
                name = "Objective-C & Swift Runtime",
                layer = "Language Runtime",
                description = "Objective-C and Swift runtime compatibility is not implemented.",
                availability = ComponentAvailability.NOT_IMPLEMENTED
            ),
            RuntimeComponentStatus(
                id = "uikit_metal_bridge",
                name = "UIKit / CoreGraphics / Metal Bridge",
                layer = "Graphics",
                description = "iOS graphics and interface compatibility is not implemented.",
                availability = ComponentAvailability.NOT_IMPLEMENTED
            )
        )
    }

    private external fun nativeGetProtocolVersion(): String
    private external fun nativeGetTargetAbi(): String
    private external fun nativeGetSubsystemState(): Int
    private external fun nativeProbeMachOMagic(headerBytes: ByteArray): Int

    private external fun nativeInspectMachOLoadCommands(
        binaryBytes: ByteArray
    ): Int

    private external fun nativeMapSegments(
        binary: ByteArray,
        sourceOffsets: LongArray,
        copySizes: LongArray,
        mappedSizes: LongArray,
        destinationOffsets: LongArray,
        protections: IntArray
    ): Long

    private external fun nativeReleaseMappedSegments(
        handle: Long
    ): Boolean
}
