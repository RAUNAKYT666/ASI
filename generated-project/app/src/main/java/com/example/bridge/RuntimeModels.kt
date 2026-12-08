package com.example.bridge

enum class ComponentAvailability {
    IMPLEMENTED,
    PREPARED_STUB,
    NOT_IMPLEMENTED
}

data class RuntimeComponentStatus(
    val id: String,
    val name: String,
    val layer: String,
    val description: String,
    val availability: ComponentAvailability
)

data class NativeRuntimeState(
    val runtimeVersion: String,
    val statusHeadline: String,
    val initializationStatus: String,
    val nativeLibraryName: String,
    val nativeLibraryAvailable: Boolean,
    val loadDiagnosticMessage: String,
    val jniProtocolVersion: String,
    val hostDeviceAbis: List<String>,
    val targetRuntimeArch: String,
    val components: List<RuntimeComponentStatus>
)
