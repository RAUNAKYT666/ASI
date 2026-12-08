package com.example.settings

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.unit.dp
import com.example.data.AsiSettingsState
import com.example.ui.components.AsiCard
import com.example.ui.components.KeyValueRow
import com.example.ui.components.SectionHeader
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.ElectricBlueContainer
import com.example.ui.theme.GraphiteSurface
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.StatusUnsupported
import com.example.ui.theme.TextSecondary

@Composable
fun SettingsScreen(
    settingsState: AsiSettingsState,
    onToggleAutoSave: (Boolean) -> Unit,
    onToggleStrictZip: (Boolean) -> Unit,
    onToggleExtractIcons: (Boolean) -> Unit,
    onSelectMaxBufferMb: (Int) -> Unit,
    onClearLibrary: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showClearConfirm by remember { mutableStateOf(false) }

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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                SectionHeader(
                    title = "Settings",
                    subtitle = "Local-first inspection & security configuration"
                )
            }

            item {
                AsiCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Analyzer Behavior",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    SettingsToggleRow(
                        title = "Auto-save reports to Library",
                        subtitle = "Persist compatibility reports locally in Room after inspection.",
                        checked = settingsState.autoSaveToLibrary,
                        onCheckedChange = onToggleAutoSave,
                        testTag = "setting_auto_save"
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    SettingsToggleRow(
                        title = "Strict ZIP path-traversal guard",
                        subtitle = "Abort inspection immediately if any entry contains '..' or root-anchored paths.",
                        checked = settingsState.strictZipValidation,
                        onCheckedChange = onToggleStrictZip,
                        testTag = "setting_strict_zip"
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    SettingsToggleRow(
                        title = "Extract standard PNG app icons",
                        subtitle = "Safely cache non-CgBI app icon previews in private app storage.",
                        checked = settingsState.extractAppIcons,
                        onCheckedChange = onToggleExtractIcons,
                        testTag = "setting_extract_icons"
                    )
                }
            }

            item {
                AsiCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Bounded Mach-O Inspection Buffer",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Caps RAM usage per binary inspection pass for 4 GB RAM devices.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf(16, 32, 64).forEach { mb ->
                            FilterChip(
                                selected = settingsState.maxBinaryReadMb == mb,
                                onClick = { onSelectMaxBufferMb(mb) },
                                label = { Text("${mb} MB") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ElectricBlueContainer,
                                    selectedLabelColor = ElectricBlueBright
                                )
                            )
                        }
                    }
                }
            }

            item {
                AsiCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Local Storage Management",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Clears saved inspection reports and cached icon thumbnails. Never touches your source .ipa files.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = { showClearConfirm = true },
                        border = BorderStroke(1.dp, StatusUnsupported.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("clear_library_button")
                    ) {
                        Text("Clear Library Records", color = StatusUnsupported)
                    }
                }
            }

            item {
                AsiCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "About ASI Manager",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    KeyValueRow("Application", "ASI Manager")
                    KeyValueRow("Version", "0.1.0 (Milestone 1)", monospaceValue = true)
                    KeyValueRow("Architecture Target", "ARM64 (arm64-v8a)", monospaceValue = true)
                    KeyValueRow("Network Access", "None — 100% Local-First")
                    KeyValueRow("Root Requirement", "None (Unprivileged SAF)")
                    KeyValueRow("DRM / Signing Policy", "Inspection only; no FairPlay bypass")
                }
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            containerColor = GraphiteSurface,
            title = { Text("Clear Application Library?") },
            text = {
                Text(
                    "Delete all locally stored compatibility reports and extracted icon thumbnails?",
                    color = TextSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onClearLibrary()
                        showClearConfirm = false
                    }
                ) {
                    Text("Clear All", color = StatusUnsupported)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag),
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = ElectricBlue
            )
        )
    }
}
