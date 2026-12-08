package com.example.installer

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.formatByteSize
import com.example.ui.components.AsiCard
import com.example.ui.components.CompatibilityBadge
import com.example.ui.components.KeyValueRow
import com.example.ui.components.SafeAppIcon
import com.example.ui.components.SectionHeader
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.ElectricBlueContainer
import com.example.ui.theme.GraphiteElevated
import com.example.ui.theme.GraphiteOutline
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.StatusCompatible
import com.example.ui.theme.StatusUnsupported
import com.example.ui.theme.StatusUnsupportedBg
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary

@Composable
fun IpaImporterScreen(
    uiState: IpaImportUiState,
    onSelectUri: (android.net.Uri?) -> Unit,
    onSaveToLibrary: () -> Unit,
    onOpenSavedReport: (Long) -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier
) {
    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onSelectUri(uri)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                SectionHeader(
                    title = "IPA Package Inspector",
                    subtitle = "Storage Access Framework • Streaming ZIP & Mach-O Analysis"
                )
            }

            // Local-First Security Guarantee Card
            item {
                Surface(
                    color = ElectricBlueContainer.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = "Local processing security notice",
                            tint = ElectricBlueBright,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Archives are inspected locally in bounded streaming chunks with ZIP path-traversal protection. No files are uploaded or executed.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // Action Picker Card
            item {
                AsiCard(
                    elevated = true,
                    accentBorder = uiState is IpaImportUiState.Idle,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Select iOS Application Archive (.ipa)",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Uses Android Storage Access Framework without requesting broad storage permissions. Supports large IPAs on 4 GB RAM devices.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Button(
                        onClick = {
                            openDocumentLauncher.launch(
                                arrayOf("*/*")
                            )
                        },
                        enabled = uiState !is IpaImportUiState.Analyzing,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("select_ipa_picker_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FolderOpen,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (uiState is IpaImportUiState.Analyzing) "Inspecting Archive…" else "Choose .ipa File",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }

            // Dynamic State Body
            item {
                AnimatedVisibility(visible = uiState is IpaImportUiState.Analyzing) {
                    if (uiState is IpaImportUiState.Analyzing) {
                        AsiCard(
                            accentBorder = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("analyzing_progress_card")
                        ) {
                            Text(
                                text = uiState.fileName,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (uiState.fileSizeBytes > 0) {
                                Text(
                                    text = "Archive size: ${formatByteSize(uiState.fileSizeBytes)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextTertiary
                                )
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            LinearProgressIndicator(
                                progress = { uiState.progress.fraction.coerceIn(0.05f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp),
                                color = ElectricBlue,
                                trackColor = GraphiteElevated
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = uiState.progress.stage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                                Text(
                                    text = "${uiState.progress.entriesScanned} entries",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ElectricBlueBright
                                )
                            }
                        }
                    }
                }
            }

            item {
                AnimatedVisibility(visible = uiState is IpaImportUiState.Failed) {
                    if (uiState is IpaImportUiState.Failed) {
                        Surface(
                            color = StatusUnsupportedBg,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, StatusUnsupported.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("import_error_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ErrorOutline,
                                        contentDescription = "Inspection error",
                                        tint = StatusUnsupported
                                    )
                                    Text(
                                        text = "Archive Inspection Failed",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = StatusUnsupported
                                    )
                                }
                                if (!uiState.fileName.isNullOrBlank()) {
                                    Text(
                                        text = uiState.fileName,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = TextSecondary
                                    )
                                }
                                Text(
                                    text = uiState.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                OutlinedButton(
                                    onClick = onReset,
                                    border = BorderStroke(1.dp, StatusUnsupported.copy(alpha = 0.5f)),
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Icon(Icons.Rounded.RestartAlt, contentDescription = null, tint = StatusUnsupported)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Clear Error", color = StatusUnsupported)
                                }
                            }
                        }
                    }
                }
            }

            item {
                AnimatedVisibility(visible = uiState is IpaImportUiState.Completed) {
                    if (uiState is IpaImportUiState.Completed) {
                        val report = uiState.report
                        val meta = report.analysis.metadata
                        val appTitle = meta.bestDisplayName ?: report.analysis.archiveFileName

                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            AsiCard(
                                accentBorder = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("inspection_result_card")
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
                                        Text(
                                            text = appTitle,
                                            style = MaterialTheme.typography.titleLarge,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = meta.bundleIdentifier ?: "Bundle ID unavailable",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = ElectricBlueBright,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(12.dp))
                                CompatibilityBadge(status = report.status)
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = report.headlineReason,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(12.dp))

                                KeyValueRow("Version", meta.formattedVersion ?: "Unknown", monospaceValue = true)
                                KeyValueRow("Minimum iOS", meta.minimumOsVersion ?: report.analysis.machOInfo?.minOsFromMachO ?: "Not specified", monospaceValue = true)
                                KeyValueRow("Plist Format", meta.plistFormat.label)
                                KeyValueRow("Executable", meta.executableName ?: "Not declared", monospaceValue = true)
                                KeyValueRow(
                                    "Architectures",
                                    report.detectedArchitectures.ifEmpty { listOf("None detected") }.joinToString(", "),
                                    monospaceValue = true
                                )
                                KeyValueRow("Linked Dylibs", "${report.requiredDependencies.size} inspected")
                                KeyValueRow("Signature", report.signatureStatus)

                                Spacer(modifier = Modifier.height(14.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    val savedId = uiState.savedRecordId
                                    if (savedId != null) {
                                        Button(
                                            onClick = { onOpenSavedReport(savedId) },
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .testTag("view_saved_report_button"),
                                            colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                                            shape = RoundedCornerShape(12.dp)
                                        ) {
                                            Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Full Report")
                                        }
                                    } else {
                                        Button(
                                            onClick = onSaveToLibrary,
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .testTag("save_report_button"),
                                            colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                                            shape = RoundedCornerShape(12.dp)
                                        ) {
                                            Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Save to Library")
                                        }
                                    }

                                    OutlinedButton(
                                        onClick = onReset,
                                        modifier = Modifier.height(48.dp),
                                        border = BorderStroke(1.dp, GraphiteOutline),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Text("Clear", color = TextSecondary)
                                    }
                                }

                                if (uiState.savedRecordId != null) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = null,
                                            tint = StatusCompatible,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = "Saved locally to Application Library",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = StatusCompatible
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
