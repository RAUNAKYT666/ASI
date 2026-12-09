package com.example.analyzer

data class MachOLinkingInspectionResult(
    val valid: Boolean,
    val dependencies: MachODylibDependencyResult?,
    val dyldInfo: MachODyldInfoResult?,
    val rebaseInfo: MachORebaseResult?,
    val bindInfo: MachOBindResult?,
    val exportInfo: MachOExportTrieResult?,
    val unsupportedFeatures: List<String>,
    val errors: List<String>
)

object MachOLinkingInspector {

    fun inspect(binary: ByteArray): MachOLinkingInspectionResult {
        val errors = mutableListOf<String>()
        val unsupported = mutableListOf<String>()

        val dependencies =
            MachODylibDependencyParser.inspect(binary)

        if (!dependencies.valid) {
            errors.add(
                dependencies.error ?: "Dependency inspection failed."
            )
        }

        val dyldInfo = MachODyldInfoParser.inspect(binary)

        if (!dyldInfo.valid) {
            errors.add(
                dyldInfo.error ?: "Dyld metadata inspection failed."
            )

            return MachOLinkingInspectionResult(
                valid = false,
                dependencies = dependencies,
                dyldInfo = dyldInfo,
                rebaseInfo = null,
                bindInfo = null,
                exportInfo = null,
                unsupportedFeatures = listOf(
                    "Linking streams could not be inspected."
                ),
                errors = errors
            )
        }

        fun findRange(name: String): ByteArray? {
            val range = dyldInfo.dataRanges.firstOrNull {
                it.name == name
            } ?: return null

            if (
                range.fileOffset < 0 ||
                range.size < 0 ||
                range.fileOffset > binary.size.toLong() ||
                range.size > binary.size.toLong() - range.fileOffset
            ) {
                errors.add("Invalid $name data range.")
                return null
            }

            val start = range.fileOffset.toInt()
            val end = start + range.size.toInt()

            return binary.copyOfRange(start, end)
        }

        val rebaseData = findRange("rebase")
        val bindData = findRange("bind")

        val exportData = findRange("exports_trie")
            ?: findRange("export")

        val rebaseInfo = rebaseData?.let {
            MachORebaseOpcodeParser.inspect(it)
        }

        val bindInfo = bindData?.let {
            MachOBindOpcodeParser.inspect(it)
        }

        val exportInfo = exportData?.let {
            MachOExportTrieParser.inspect(it)
        }

        if (rebaseInfo?.valid == false) {
            errors.add(
                rebaseInfo.error ?: "Rebase inspection failed."
            )
        }

        if (bindInfo?.valid == false) {
            errors.add(
                bindInfo.error ?: "Bind inspection failed."
            )
        }

        if (exportInfo?.valid == false) {
            errors.add(
                exportInfo.error ?: "Export inspection failed."
            )
        }

        if (dyldInfo.hasChainedFixups) {
            unsupported.add(
                "Chained fixups are detected but not parsed yet."
            )
        }

        if (dyldInfo.dataRanges.any { it.name == "weak_bind" }) {
            unsupported.add(
                "Weak binding instructions are detected but not parsed yet."
            )
        }

        if (dyldInfo.dataRanges.any { it.name == "lazy_bind" }) {
            unsupported.add(
                "Lazy binding instructions are detected but not parsed yet."
            )
        }

        return MachOLinkingInspectionResult(
            valid = errors.isEmpty(),
            dependencies = dependencies,
            dyldInfo = dyldInfo,
            rebaseInfo = rebaseInfo,
            bindInfo = bindInfo,
            exportInfo = exportInfo,
            unsupportedFeatures = unsupported,
            errors = errors
        )
    }
}
