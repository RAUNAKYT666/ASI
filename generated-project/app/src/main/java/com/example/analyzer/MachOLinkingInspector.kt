package com.example.analyzer

/**
 * Connects Mach-O linking inspection to an existing IPA analysis result.
 *
 * This service does not execute iOS code or modify the original binary.
 */
object MachOLinkingInspectionService {

    /**
     * Inspects the supplied executable and attaches the result
     * to an existing IPA analysis report.
     */
    fun attachInspection(
        analysis: IpaAnalysisResult,
        executableBytes: ByteArray
    ): IpaAnalysisResult {
        if (executableBytes.isEmpty()) {
            return analysis.copy(
                warnings = analysis.warnings +
                    "Mach-O linking inspection skipped: executable is empty.",
                linkingInfo = null
            )
        }

        val inspection = runCatching {
            MachOLinkingInspector.inspect(executableBytes)
        }.getOrElse { error ->
            return analysis.copy(
                warnings = analysis.warnings +
                    "Mach-O linking inspection failed: ${
                        error.message ?: "Unknown error"
                    }",
                linkingInfo = null
            )
        }

        val additionalWarnings = mutableListOf<String>()
        additionalWarnings.addAll(inspection.errors)
        additionalWarnings.addAll(inspection.unsupportedFeatures)

        return analysis.copy(
            linkingInfo = inspection,
            warnings = analysis.warnings + additionalWarnings
        )
    }
}
