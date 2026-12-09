package com.example.bridge

import android.os.Build

/**
 * JNI boundary between the Android app and the ASI native runtime.
 * The native inspector validates Mach-O load commands only.
 * It does not load or execute iOS applications.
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
     * Returns the number of valid Mach-O load commands.
     *
     * Returns:
     * null = native library unavailable
     * -1 = unsupported or invalid Mach-O header
     * -2 = malformed or truncated load commands
     * 0 or higher = successfully inspected command count
     *
     * Pass the complete Mach-O binary slice, not just its header.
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
            runtimeVersion = "0.1.0 (Mach-O Inspector)",
            statusHeadline = "Native iOS runtime not installed.",
            initializationStatus = initStatus,
            nativeLibraryName = "lib$NATIVE_LIB_NAME.so",
            nativeLibraryAvailable = libraryLoaded,
            loadDiagnosticMessage = loadErrorReason
                ?: "JNI bridge loaded; runtime execution components are still in development.",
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
                description = "Memory mapping, relocations and symbol resolution are not implemented.",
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
}
