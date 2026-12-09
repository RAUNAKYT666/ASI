
package com.example.installer

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.formatByteSize
import com.example.ui.components.*
import com.example.ui.theme.*

@Composable
fun IpaImporterScreen(
    uiState: IpaImportUiState,
    onSelectUri: (Uri?) -> Unit,
    onBrowseUri: (Uri?) -> Unit,
    onSaveToLibrary: () -> Unit,
    onOpenSavedReport: (Long) -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier
) {
    val inspectLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) onSelectUri(uri) }

    val browseLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) onBrowseUri(uri) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        SectionHeader(
            title = "IPA Package Inspector",
            subtitle = "Local IPA inspection and archive browsing"
        )

        Surface(
            color = ElectricBlueContainer.copy(alpha = 0.55f),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.35f))
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Rounded.Lock, contentDescription = null, tint = ElectricBlueBright)
                Text(
                    "Files are inspected locally. The browser does not execute or install iOS apps.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        AsiCard(elevated = true, modifier = Modifier.fillMaxWidth()) {
            Text("Select an iOS application archive (.ipa)", style = MaterialTheme.typography.titleMedium)
            Text(
                "Choose an IPA to inspect its metadata or browse its archive contents.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )

            Button(
                onClick = { inspectLauncher.launch(arrayOf("*/*")) },
                enabled = uiState !is IpaImportUiState.Analyzing &&
                    uiState !is IpaImportUiState.LoadingArchive,
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("select_ipa_picker_button"),
                colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue)
            ) {
                Icon(Icons.Rounded.FolderOpen, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Choose IPA to Inspect")
            }

            OutlinedButton(
                onClick = { browseLauncher.launch(arrayOf("*/*")) },
                enabled = uiState !is IpaImportUiState.Analyzing &&
                    uiState !is IpaImportUiState.LoadingArchive,
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Icon(Icons.Rounded.Visibility, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Browse IPA Contents")
            }
        }

        when (val state = uiState) {
            is IpaImportUiState.Idle -> Unit

            is IpaImportUiState.LoadingArchive -> {
                AsiCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Opening archive", style = MaterialTheme.typography.titleMedium)
                    Text(state.fileName, color = TextSecondary)
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text("Reading archive entries safely…", style = MaterialTheme.typography.bodySmall)
                }
            }

            is IpaImportUiState.Browsing -> {
                AsiCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Archive Contents", style = MaterialTheme.typography.titleLarge)
                    Text(
                        state.fileName,
                        color = TextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "${state.entries.size} entries found",
                        color = ElectricBlueBright,
                        style = MaterialTheme.typography.labelMedium
                    )
                    HorizontalDivider()

                    if (state.entries.isEmpty()) {
                        Text("No readable entries found.")
                    } else {
                        state.entries.take(250).forEach { entry ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    if (entry.isDirectory) Icons.Rounded.FolderOpen else Icons.Rounded.InsertDriveFile,
                                    contentDescription = null,
                                    tint = ElectricBlueBright,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    entry.name,
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (!entry.isDirectory) {
                                    Text(
                                        formatByteSize(entry.sizeBytes),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextTertiary
                                    )
                                }
                            }
                        }
                        if (state.entries.size > 250) {
                            Text(
                                "Showing the first 250 entries to keep the screen responsive.",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextTertiary
                            )
                        }
                    }

                    OutlinedButton(onClick = onReset, modifier = Modifier.fillMaxWidth()) {
                        Text("Close Browser")
                    }
                }
            }

            is IpaImportUiState.Analyzing -> {
                AsiCard(modifier = Modifier.fillMaxWidth()) {
                    Text(state.fileName, style = MaterialTheme.typography.titleMedium)
                    if (state.fileSizeBytes > 0) {
                        Text("Size: ${formatByteSize(state.fileSizeBytes)}", color = TextSecondary)
                    }
                    LinearProgressIndicator(
                        progress = { state.progress.fraction.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(state.progress.stage, style = MaterialTheme.typography.bodySmall)
                    Text("${state.progress.entriesScanned} entries scanned", color = ElectricBlueBright)
                }
            }

            is IpaImportUiState.Failed -> {
                AsiCard(modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = StatusUnsupported)
                    Text("Archive operation failed", style = MaterialTheme.typography.titleMedium)
                    state.fileName?.let { Text(it, color = TextSecondary) }
                    Text(state.message)
                    OutlinedButton(onClick = onReset) {
                        Text("Clear Error")
                    }
                }
            }

            is IpaImportUiState.Completed -> {
                val report = state.report
                val meta = report.analysis.metadata
                val appTitle = meta.bestDisplayName ?: report.analysis.archiveFileName

                AsiCard(
                    accentBorder = true,
                    modifier = Modifier.fillMaxWidth().testTag("inspection_result_card")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SafeAppIcon(
                            iconPath = report.analysis.extractedIconPath,
                            appName = appTitle,
                            size = 52.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(appTitle, style = MaterialTheme.typography.titleLarge)
                            Text(
                                meta.bundleIdentifier ?: "Bundle ID unavailable",
                                color = ElectricBlueBright,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }

                    CompatibilityBadge(status = report.status)
                    Text(report.headlineReason)

                    KeyValueRow("Version", meta.formattedVersion ?: "Unknown")
                    KeyValueRow("Minimum iOS", meta.minimumOsVersion ?: report.analysis.machOInfo?.minOsFromMachO ?: "Not specified")
                    KeyValueRow("Executable", meta.executableName ?: "Not declared")
                    KeyValueRow("Plist Format", meta.plistFormat.label)
                    KeyValueRow("Architectures", report.detectedArchitectures.ifEmpty { listOf("None detected") }.joinToString(", "))
                    KeyValueRow("Linked Dylibs", "${report.requiredDependencies.size} inspected")
                    KeyValueRow("Signature", report.signatureStatus)

                    if (state.savedRecordId != null) {
                        Button(
                            onClick = { onOpenSavedReport(state.savedRecordId) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Visibility, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Full Report")
                        }
                        Text("Saved locally to Application Library", color = StatusCompatible)
                    } else {
                        Button(
                            onClick = onSaveToLibrary,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.BookmarkAdd, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Save to Library")
                        }
                    }

                    OutlinedButton(onClick = onReset, modifier = Modifier.fillMaxWidth()) {
                        Text("Clear")
                    }
                }
            }
        }
    }
}
