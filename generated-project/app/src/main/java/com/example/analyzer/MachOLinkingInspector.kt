
package com.example.analyzer

/**
 * Attaches Mach-O linking inspection results to an IPA analysis report.
 *
 * This inspects metadata only. It does not execute iOS code.
 */
object MachOLinkingInspectionService {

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
