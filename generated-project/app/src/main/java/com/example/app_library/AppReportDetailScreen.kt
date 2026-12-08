package com.example.app_library

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.AnalyzedAppRecord
import com.example.data.formatByteSize
import com.example.ui.components.AsiCard
import com.example.ui.components.CompatibilityBadge
import com.example.ui.components.KeyValueRow
import com.example.ui.components.SafeAppIcon
import com.example.ui.components.StatusPill
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.ElectricBlueContainer
import com.example.ui.theme.GraphiteBase
import com.example.ui.theme.GraphiteElevated
import com.example.ui.theme.GraphiteOutline
import com.example.ui.theme.GraphiteSurface
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.StatusCompatible
import com.example.ui.theme.StatusCompatibleBg
import com.example.ui.theme.StatusUnsupported
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.StatusWarningBg
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AppReportDetailScreen(
    record: AnalyzedAppRecord?,
    onBack: () -> Unit,
    onDelete: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var showDeleteConfirm by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = ObsidianBlack,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = record?.displayName ?: "Compatibility Report",
                        maxLines = 1
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("report_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                actions = {
                    if (record != null) {
                        IconButton(
                            onClick = { showDeleteConfirm = true },
                            modifier = Modifier.testTag("report_delete_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Delete report",
                                tint = StatusUnsupported
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = GraphiteBase,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        }
    ) { innerPadding ->
        if (record == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Text("Report record not found.", color = TextSecondary)
            }
        } else {
            val analyzedDate = remember(record.analyzedAtEpochMs) {
                SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
                    .format(Date(record.analyzedAtEpochMs))
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.TopCenter
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 840.dp),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Header Summary
                    item {
                        AsiCard(accentBorder = true, modifier = Modifier.fillMaxWidth()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                SafeAppIcon(
                                    iconPath = record.extractedIconPath,
                                    appName = record.displayName,
                                    size = 56.dp
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = record.displayName,
                                        style = MaterialTheme.typography.headlineSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = record.bundleIdentifier ?: "No CFBundleIdentifier",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = ElectricBlueBright
                                    )
                                    Text(
                                        text = "Inspected $analyzedDate",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextTertiary
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(14.dp))
                            CompatibilityBadge(status = record.compatibilityStatus)
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = record.summaryReason,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    // Non-Execution Honest Notice
                    item {
                        Surface(
                            color = GraphiteElevated,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, GraphiteOutline)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Info,
                                    contentDescription = null,
                                    tint = ElectricBlueBright,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Static Inspection Record Only — Binary execution is disabled in ASI v0.1.0 until the native runtime is built.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }

                    // Application Metadata
                    item {
                        AsiCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "Bundle Metadata",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            KeyValueRow("Archive File", record.fileName, monospaceValue = true)
                            KeyValueRow("Archive Size", "${formatByteSize(record.fileSizeBytes)} (${record.totalArchiveEntries} entries)")
                            KeyValueRow("Bundle Directory", record.appDirectoryName ?: "Not found", monospaceValue = true)
                            KeyValueRow("Bundle Identifier", record.bundleIdentifier ?: "Missing", monospaceValue = true)
                            KeyValueRow("Display Name", record.displayName)
                            KeyValueRow("Short Version", record.versionShort ?: "Not declared", monospaceValue = true)
                            KeyValueRow("Build Version", record.buildVersion ?: "Not declared", monospaceValue = true)
                            KeyValueRow("Minimum iOS", record.minimumOsVersion ?: "Not declared", monospaceValue = true)
                            KeyValueRow("Info.plist Format", record.plistFormat)
                            KeyValueRow("Main Executable", record.executableName ?: "Missing", monospaceValue = true)
                        }
                    }

                    // Architecture & Device Alignment
                    item {
                        AsiCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Executable & Device ABI",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                StatusPill(
                                    text = if (record.deviceArchCompatible) "ARM64 ALIGNED" else "ABI BARRIER",
                                    tint = if (record.deviceArchCompatible) StatusCompatible else StatusWarning,
                                    background = if (record.deviceArchCompatible) StatusCompatibleBg else StatusWarningBg
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            if (record.architectures.isEmpty()) {
                                Text(
                                    text = "No Mach-O architecture slices were parsed.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            } else {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    record.architectures.forEach { arch ->
                                        StatusPill(
                                            text = arch,
                                            tint = ElectricBlueBright,
                                            background = ElectricBlueContainer
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            KeyValueRow("Signature Status", record.signatureStatus)
                            KeyValueRow(
                                "FairPlay CryptID",
                                if (record.hasEncryptedBinaryHint) "Encrypted (cryptid != 0)" else "Unencrypted / Not flagged"
                            )
                        }
                    }

                    // Detected Limitations
                    item {
                        AsiCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WarningAmber,
                                    contentDescription = null,
                                    tint = StatusWarning,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Detected Limitations (${record.limitations.size})",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            record.limitations.forEach { limitation ->
                                Text(
                                    text = "• $limitation",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    modifier = Modifier.padding(vertical = 3.dp)
                                )
                            }
                        }
                    }

                    // Linked Dynamic Libraries
                    item {
                        AsiCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "Linked Dynamic Libraries (${record.linkedLibraries.size})",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            if (record.linkedLibraries.isEmpty()) {
                                Text(
                                    text = "No LC_LOAD_DYLIB entries detected.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            } else {
                                record.linkedLibraries.forEach { lib ->
                                    Text(
                                        text = lib,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = TextSecondary,
                                        modifier = Modifier.padding(vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm && record != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = GraphiteSurface,
            title = { Text("Delete Report?") },
            text = {
                Text(
                    "Remove \"${record.displayName}\" from your local Application Library?",
                    color = TextSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete(record.id)
                        onBack()
                    }
                ) {
                    Text("Delete", color = StatusUnsupported)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }
}
