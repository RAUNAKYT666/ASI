package com.example.bridge

import android.os.Build

/**
 * Clean JNI integration boundary between the Kotlin/Compose ASI Manager layer and
 * future native C/C++ subsystem libraries (`libasi_runtime.so`).
 *
 * Milestone 1 (`0.1.0`) intentionally ships without compiled runtime execution binaries.
 * Calling [inspectRuntimeState] attempts a safe library load and truthfully reports
 * unimplemented components without faking availability.
 */
object NativeRuntimeBridge {

    private const val NATIVE_LIB_NAME = "asi_runtime"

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
                loadErrorReason = e.message ?: "lib$NATIVE_LIB_NAME.so is not packaged in this milestone build."
            } catch (e: SecurityException) {
                libraryLoaded = false
                loadErrorReason = e.message ?: "Native library load blocked by security policy."
            } finally {
                loadAttempted = true
            }
        }
    }

    fun isNativeLibraryAvailable(): Boolean {
        ensureLibraryLoadAttempted()
        return libraryLoaded
    }

    fun inspectRuntimeState(): NativeRuntimeState {
        ensureLibraryLoadAttempted()
        val hostAbis = Build.SUPPORTED_ABIS?.toList().orEmpty()
        val jniProtocol = if (libraryLoaded) {
            runCatching { nativeGetProtocolVersion() }.getOrElse { "unavailable" }
        } else {
            "0.1.0-prep (JNI bridge defined, native .so not linked)"
        }

        val initStatus = if (libraryLoaded) {
            when (runCatching { nativeGetSubsystemState() }.getOrDefault(-1)) {
                4 -> "Initialized"
                2 -> "Bridge loaded — dyld/Mach-O runtime not installed"
                else -> "Bridge loaded — subsystem uninitialized"
            }
        } else {
            "Native iOS runtime not installed."
        }

        return NativeRuntimeState(
            runtimeVersion = "0.1.0 (Milestone 1 — Inspector)",
            statusHeadline = "Native iOS runtime not installed.",
            initializationStatus = initStatus,
            nativeLibraryName = "lib$NATIVE_LIB_NAME.so",
            nativeLibraryAvailable = libraryLoaded,
            loadDiagnosticMessage = loadErrorReason
                ?: "JNI bridge loaded successfully; runtime subsystems awaiting Milestone 2+.",
            jniProtocolVersion = jniProtocol,
            hostDeviceAbis = hostAbis,
            targetRuntimeArch = "arm64-v8a (Darwin arm64)",
            components = buildComponentMatrix(libraryLoaded)
        )
    }

    private fun buildComponentMatrix(nativeLibLoaded: Boolean): List<RuntimeComponentStatus> {
        return listOf(
            RuntimeComponentStatus(
                id = "saf_importer",
                name = "SAF Streaming IPA Importer",
                layer = "Android SDK / Storage",
                description = "Zero-permission Storage Access Framework streaming archive reader with ZIP traversal protection.",
                availability = ComponentAvailability.IMPLEMENTED
            ),
            RuntimeComponentStatus(
                id = "plist_parser",
                name = "XML & Binary Info.plist Parser",
                layer = "Package Analyzer",
                description = "Parses XML and Apple binary (bplist00) property lists locally without cloud dependencies.",
                availability = ComponentAvailability.IMPLEMENTED
            ),
            RuntimeComponentStatus(
                id = "macho_inspector",
                name = "Mach-O & Fat Binary Header Parser",
                layer = "Binary Analyzer",
                description = "Inspects MH_MAGIC_64, FAT_MAGIC slices, CPU type, minOS load commands, and LC_LOAD_DYLIB entries.",
                availability = ComponentAvailability.IMPLEMENTED
            ),
            RuntimeComponentStatus(
                id = "compat_engine",
                name = "Honest Compatibility Assessment",
                layer = "Diagnostics",
                description = "Evaluates ABI alignment, system framework dependencies, FairPlay/signature notes, and runtime gaps.",
                availability = ComponentAvailability.IMPLEMENTED
            ),
            RuntimeComponentStatus(
                id = "jni_bridge",
                name = "JNI Native Bridge Contract",
                layer = "Bridge / NDK C++",
                description = "Kotlin external declarations, CMakeLists.txt, and C++ JNI skeleton prepared for ARM64 builds.",
                availability = if (nativeLibLoaded) ComponentAvailability.IMPLEMENTED else ComponentAvailability.PREPARED_STUB
            ),
            RuntimeComponentStatus(
                id = "macho_loader",
                name = "Darwin Mach-O User-Space Loader",
                layer = "Native Runtime (Milestone 2+)",
                description = "Maps __TEXT/__DATA segments, rebases chained fixups, and resolves dyld symbols in memory.",
                availability = ComponentAvailability.NOT_IMPLEMENTED
            ),
            RuntimeComponentStatus(
                id = "syscall_shim",
                name = "XNU / BSD Syscall Translation Layer",
                layer = "Kernel / Bionic Bridge",
                description = "Translates Darwin Mach traps and BSD syscalls to Linux/Android Bionic equivalents.",
                availability = ComponentAvailability.NOT_IMPLEMENTED
            ),
            RuntimeComponentStatus(
                id = "objc_swift_runtime",
                name = "Objective-C & Swift ABI Runtime",
                layer = "Language Runtime",
                description = "Provides libobjc message dispatch, ARC hooks, and Swift standard library shims.",
                availability = ComponentAvailability.NOT_IMPLEMENTED
            ),
            RuntimeComponentStatus(
                id = "uikit_metal_bridge",
                name = "UIKit / CoreGraphics / Metal Surface Bridge",
                layer = "Graphics & UI Subsystem",
                description = "Maps UIKit/CALayer rendering pipelines onto Android SurfaceControl and Vulkan.",
                availability = ComponentAvailability.NOT_IMPLEMENTED
            )
        )
    }

    // JNI native declarations prepared for libasi_runtime.so
    private external fun nativeGetProtocolVersion(): String
    private external fun nativeGetTargetAbi(): String
    private external fun nativeGetSubsystemState(): Int
    private external fun nativeProbeMachOMagic(headerBytes: ByteArray): Int
}
