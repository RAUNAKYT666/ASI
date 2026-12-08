package com.example.compatibility

import com.example.analyzer.IpaAnalysisResult
import com.example.analyzer.PlistFormat
import com.example.data.DeviceTelemetry

/**
 * Generates an honest, conservative compatibility assessment for an analyzed IPA.
 * Never claims an iOS binary is runnable on Android merely because ARM64 is detected.
 */
object CompatibilityEngine {

    fun evaluate(
        analysis: IpaAnalysisResult,
        device: DeviceTelemetry,
        timestampMs: Long = System.currentTimeMillis()
    ): CompatibilityReport {
        val limitations = mutableListOf<String>()

        if (!analysis.isValidZip || analysis.failureReason != null) {
            val reason = analysis.failureReason ?: "Archive is not a valid ZIP/IPA container."
            limitations.add(reason)
            return CompatibilityReport(
                analysis = analysis,
                status = CompatibilityStatus.UNSUPPORTED_OR_INVALID,
                headlineReason = reason,
                detectedArchitectures = emptyList(),
                requiredDependencies = emptyList(),
                detectedLimitations = limitations,
                signatureStatus = analysis.signature.summary,
                deviceArchCompatible = false,
                deviceArchitectureSummary = "Host ABI: ${device.primaryCpuAbi} (Package invalid)",
                analyzedAtEpochMs = timestampMs
            )
        }

        if (!analysis.hasPayloadDirectory || analysis.appBundleDirectory == null) {
            val reason = "Missing Payload/<App>.app bundle directory."
            limitations.add(reason)
            return CompatibilityReport(
                analysis = analysis,
                status = CompatibilityStatus.UNSUPPORTED_OR_INVALID,
                headlineReason = reason,
                detectedArchitectures = emptyList(),
                requiredDependencies = emptyList(),
                detectedLimitations = limitations,
                signatureStatus = analysis.signature.summary,
                deviceArchCompatible = false,
                deviceArchitectureSummary = "Host ABI: ${device.primaryCpuAbi} (No .app bundle)",
                analyzedAtEpochMs = timestampMs
            )
        }

        if (!analysis.hasInfoPlist || analysis.metadata.plistFormat == PlistFormat.UNKNOWN) {
            limitations.add(analysis.metadata.parseError ?: "Info.plist missing or uses an unsupported encoding.")
        }

        val machO = analysis.machOInfo
        val archs = machO?.architectures.orEmpty()
        val hasArm64 = archs.any { it == "arm64" }
        val hasArm64eOnly = !hasArm64 && archs.any { it == "arm64e" }
        val hasSimulatorOnly = archs.isNotEmpty() && archs.all { it == "x86_64" || it == "i386" }
        val has32BitArmOnly = archs.isNotEmpty() && archs.all { it == "armv7" }

        val deviceMatchesArm64 = device.isArm64Device && (hasArm64 || hasArm64eOnly)
        val archSummary = when {
            archs.isEmpty() -> "No Mach-O architecture slices detected (Host: ${device.primaryCpuAbi})"
            deviceMatchesArm64 -> "ARM64 ABI alignment verified (${archs.joinToString(", ")} ↔ ${device.primaryCpuAbi}). Execution still requires native runtime."
            hasSimulatorOnly -> "iOS Simulator binary (${archs.joinToString(", ")}) is incompatible with Android ${device.primaryCpuAbi}."
            has32BitArmOnly -> "Legacy 32-bit armv7 iOS binary; ASI targets ARM64 exclusively."
            !device.isArm64Device -> "Host device (${device.primaryCpuAbi}) lacks ARM64 execution capability."
            else -> "Architecture mismatch (${archs.joinToString(", ")} vs ${device.primaryCpuAbi})."
        }

        // Honest runtime limitation is ALWAYS present in Milestone 1
        limitations.add("Native iOS runtime not installed: ASI v0.1.0 performs static inspection only and cannot execute Darwin Mach-O binaries.")

        if (machO == null || !machO.isValidMachO) {
            limitations.add(machO?.parseError ?: "Main Mach-O executable could not be validated.")
        }
        if (hasSimulatorOnly) {
            limitations.add("Package contains only simulator x86_64/i386 slices, not physical ARM64 iOS binaries.")
        }
        if (has32BitArmOnly) {
            limitations.add("Package contains only 32-bit armv7 slices; ASI initial target is ARM64.")
        }
        if (hasArm64eOnly) {
            limitations.add("Binary targets arm64e (Pointer Authentication Codes); standard Android ARM64 cores lack Apple PAC keys.")
        }
        if (analysis.signature.hasEncryptedCryptId) {
            limitations.add("FairPlay DRM detected (LC_ENCRYPTION_INFO cryptid != 0): encrypted App Store binaries cannot be inspected or loaded without Apple decryption.")
        }
        if (!device.isArm64Device) {
            limitations.add("Device primary ABI is ${device.primaryCpuAbi}; ASI native runtime requires an ARM64 (arm64-v8a) host.")
        }

        val libs = machO?.linkedLibraries.orEmpty()
        evaluateFrameworkBarriers(libs, limitations)
        analysis.warnings.forEach { w ->
            if (!limitations.contains(w)) limitations.add(w)
        }

        val status: CompatibilityStatus
        val headline: String

        when {
            !analysis.hasInfoPlist && (machO == null || !machO.isValidMachO) -> {
                status = CompatibilityStatus.UNSUPPORTED_OR_INVALID
                headline = "Both Info.plist and Mach-O executable inspection failed."
            }
            hasSimulatorOnly || has32BitArmOnly -> {
                status = CompatibilityStatus.UNSUPPORTED_OR_INVALID
                headline = "Unsupported binary architecture (${archs.joinToString(", ")}); ARM64 iOS slice required."
            }
            machO == null || !machO.isValidMachO -> {
                status = CompatibilityStatus.POTENTIAL_ISSUES
                headline = "Bundle metadata parsed, but main executable Mach-O headers could not be verified."
            }
            analysis.signature.hasEncryptedCryptId -> {
                status = CompatibilityStatus.POTENTIAL_ISSUES
                headline = "ARM64 Mach-O detected, but FairPlay encryption (cryptid != 0) blocks future execution."
            }
            !deviceMatchesArm64 || hasArm64eOnly || !analysis.hasInfoPlist || analysis.warnings.isNotEmpty() -> {
                status = CompatibilityStatus.POTENTIAL_ISSUES
                headline = "Package inspected with compatibility warnings or host architecture constraints."
            }
            else -> {
                status = CompatibilityStatus.COMPATIBLE_FOR_ANALYSIS
                headline = "Valid ARM64 iOS bundle inspected cleanly; awaiting future ASI native runtime for execution."
            }
        }

        return CompatibilityReport(
            analysis = analysis,
            status = status,
            headlineReason = headline,
            detectedArchitectures = archs,
            requiredDependencies = libs,
            detectedLimitations = limitations.distinct(),
            signatureStatus = analysis.signature.summary,
            deviceArchCompatible = deviceMatchesArm64,
            deviceArchitectureSummary = archSummary,
            analyzedAtEpochMs = timestampMs
        )
    }

    private fun evaluateFrameworkBarriers(libs: List<String>, limitations: MutableList<String>) {
        if (libs.isEmpty()) return
        val hasMetal = libs.any { it.contains("Metal.framework", ignoreCase = true) }
        val hasSwiftUI = libs.any { it.contains("SwiftUI.framework", ignoreCase = true) }
        val hasUIKit = libs.any { it.contains("UIKit.framework", ignoreCase = true) }
        val hasWebKit = libs.any { it.contains("WebKit.framework", ignoreCase = true) }

        if (hasUIKit || hasSwiftUI) {
            val frameworks = listOfNotNull(
                if (hasUIKit) "UIKit" else null,
                if (hasSwiftUI) "SwiftUI" else null
            ).joinToString(" & ")
            limitations.add("Depends on $frameworks: requires future Apple UI framework compatibility layer.")
        }
        if (hasMetal) {
            limitations.add("Links Metal.framework: GPU shader and Metal-to-Vulkan translation is not yet implemented.")
        }
        if (hasWebKit) {
            limitations.add("Links WebKit.framework: Apple browser engine IPC/JIT entitlements are unavailable.")
        }
    }
}
