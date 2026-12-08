package com.example.compatibility

import com.example.analyzer.IpaAnalysisResult

enum class CompatibilityStatus(val label: String) {
    COMPATIBLE_FOR_ANALYSIS("Compatible for analysis"),
    POTENTIAL_ISSUES("Potential compatibility issues"),
    UNSUPPORTED_OR_INVALID("Unsupported or invalid package")
}

data class CompatibilityReport(
    val analysis: IpaAnalysisResult,
    val status: CompatibilityStatus,
    val headlineReason: String,
    val detectedArchitectures: List<String>,
    val requiredDependencies: List<String>,
    val detectedLimitations: List<String>,
    val signatureStatus: String,
    val deviceArchCompatible: Boolean,
    val deviceArchitectureSummary: String,
    val analyzedAtEpochMs: Long = System.currentTimeMillis()
)
