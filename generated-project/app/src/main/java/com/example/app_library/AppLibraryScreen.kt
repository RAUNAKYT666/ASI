package com.example.app_library

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.compatibility.CompatibilityStatus
import com.example.data.AnalyzedAppRecord
import com.example.data.formatByteSize
import com.example.ui.components.AsiCard
import com.example.ui.components.CompatibilityBadge
import com.example.ui.components.SafeAppIcon
import com.example.ui.components.SectionHeader
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.ElectricBlueContainer
import com.example.ui.theme.GraphiteOutline
import com.example.ui.theme.GraphiteSurface
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.StatusUnsupported
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AppLibraryScreen(
    uiState: AppLibraryUiState,
    onSearchChanged: (String) -> Unit,
    onFilterSelected: (CompatibilityStatus?) -> Unit,
    onOpenRecord: (Long) -> Unit,
    onDeleteRecord: (Long) -> Unit,
    onNavigateToImporter: () -> Unit,
    modifier: Modifier = Modifier
) {
    var pendingDelete by remember { mutableStateOf<AnalyzedAppRecord?>(null) }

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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SectionHeader(
                    title = "Application Library",
                    subtitle = "Inspected IPA reports stored locally • Non-executable"
                )
            }

            item {
                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = onSearchChanged,
                    placeholder = { Text("Search name, bundle ID, or .ipa filename") },
                    leadingIcon = {
                        Icon(Icons.Rounded.Search, contentDescription = "Search library", tint = TextSecondary)
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ElectricBlue,
                        unfocusedBorderColor = GraphiteOutline,
                        focusedContainerColor = GraphiteSurface,
                        unfocusedContainerColor = GraphiteSurface
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("library_search_input")
                )
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = uiState.selectedFilter == null,
                        onClick = { onFilterSelected(null) },
                        label = { Text("All") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ElectricBlueContainer,
                            selectedLabelColor = ElectricBlueBright
                        )
                    )
                    CompatibilityStatus.entries.forEach { status ->
                        FilterChip(
                            selected = uiState.selectedFilter == status,
                            onClick = { onFilterSelected(status) },
                            label = { Text(status.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ElectricBlueContainer,
                                selectedLabelColor = ElectricBlueBright
                            )
                        )
                    }
                }
            }

            if (uiState.records.isEmpty()) {
                item {
                    AsiCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("library_empty_card")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Inventory2,
                                contentDescription = "Empty application library",
                                tint = ElectricBlueBright,
                                modifier = Modifier.size(40.dp)
                            )
                            Text(
                                text = "No Inspected Packages",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Import a local .ipa file to inspect its Mach-O headers, Info.plist metadata, and compatibility status.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Button(
                                onClick = onNavigateToImporter,
                                colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.height(48.dp)
                            ) {
                                Icon(Icons.Rounded.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.size(8.dp))
                                Text("Import IPA")
                            }
                        }
                    }
                }
            } else {
                items(uiState.records, key = { it.id }) { record ->
                    LibraryAppCard(
                        record = record,
                        onClick = { onOpenRecord(record.id) },
                        onRequestDelete = { pendingDelete = record }
                    )
                }
            }
        }
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = GraphiteSurface,
            title = { Text("Delete Analysis Record?") },
            text = {
                Text(
                    "Remove the inspection report for \"${target.displayName}\" from local storage? Your original .ipa file on disk will not be modified.",
                    color = TextSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteRecord(target.id)
                        pendingDelete = null
                    },
                    modifier = Modifier.testTag("confirm_delete_record_button")
                ) {
                    Text("Delete", color = StatusUnsupported)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun LibraryAppCard(
    record: AnalyzedAppRecord,
    onClick: () -> Unit,
    onRequestDelete: () -> Unit
) {
    val dateLabel = remember(record.analyzedAtEpochMs) {
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(record.analyzedAtEpochMs))
    }
    val versionLabel = listOfNotNull(record.versionShort, record.buildVersion?.let { "($it)" })
        .joinToString(" ")
        .ifBlank { "Version unknown" }

    AsiCard(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("library_item_card_${record.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SafeAppIcon(
                iconPath = record.extractedIconPath,
                appName = record.displayName,
                size = 48.dp
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = record.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = record.bundleIdentifier ?: record.fileName,
                    style = MaterialTheme.typography.labelMedium,
                    color = ElectricBlueBright,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "$versionLabel • ${formatByteSize(record.fileSizeBytes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onRequestDelete,
                modifier = Modifier.testTag("delete_record_button_${record.id}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Delete ${record.displayName} analysis record",
                    tint = TextTertiary
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            CompatibilityBadge(status = record.compatibilityStatus)
            Text(
                text = dateLabel,
                style = MaterialTheme.typography.labelSmall,
                color = TextTertiary
            )
        }
    }
}
