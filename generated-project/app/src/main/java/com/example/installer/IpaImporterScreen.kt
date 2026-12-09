
package com.example.installer

import android.net.Uri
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
    onSelectUri: (Uri?) -> Unit,
    onBrowseUri: (Uri?) -> Unit,
    onSaveToLibrary: () -> Unit,
    onOpenSavedReport: (Long) -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier
) {
    val inspectLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onSelectUri(uri)
    }

    val browseLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onBrowseUri(uri)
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
                    title = "IPA Package Explorer",
                    subtitle = "Inspect application archives and browse their contents"
                )
            }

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
                            contentDescription = "Security notice",
                            tint = ElectricBlueBright,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "IPA files are read locally. ASI does not upload or execute selected applications. Archive browsing uses bounded streaming and path-traversal protection.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            item {
                AsiCard(
                    elevated = true,
                    accentBorder = uiState is IpaImportUiState.Idle,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Choose an iOS application archive",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = "Select an IPA file from your Android device. You can inspect its compatibility information or browse its internal files.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    Button(
                        onClick = {
                            inspectLauncher.launch(arrayOf("*/*"))
                        },
                        enabled = uiState !is IpaImportUiState.Analyzing &&
                            uiState !is IpaImportUiState.LoadingArchive,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("select_ipa_picker_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricBlue
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Visibility,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Inspect IPA")
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedButton(
                        onClick = {
                            browseLauncher.launch(arrayOf("*/*"))
                        },
                        enabled = uiState !is IpaImportUiState.Analyzing &&
                            uiState !is IpaImportUiState.LoadingArchive,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        border = BorderStroke(1.dp, ElectricBlue),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FolderOpen,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Browse IPA contents")
                    }
                }
            }

            item {
                AnimatedVisibility(
                    visible = uiState is IpaImportUiState.LoadingArchive
                ) {
                    if (uiState is IpaImportUiState.LoadingArchive) {
                        AsiCard(
                            accentBorder = true,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Reading archive",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = uiState.fileName,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth(),
                                color = ElectricBlue,
                                trackColor = GraphiteElevated
                            )
                        }
                    }
                }
            }

            item {
                AnimatedVisibility(
                    visible = uiState is IpaImportUiState.Browsing
                ) {
                    if (uiState is IpaImportUiState.Browsing) {
                        AsiCard(
                            accentBorder = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ipa_archive_browser_card")
                        ) {
                            Text(
                                text = "Archive contents",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )

                            Spacer(modifier = Modifier.height(4.dp))

                            Text(
                                text = uiState.fileName,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            Text(
                                text = "${uiState.entries.size} entries found",
                                style = MaterialTheme.typography.labelMedium,
                                color = ElectricBlueBright
                            )

                            Spacer(modifier = Modifier.height(12.dp))

                            if (uiState.entries.isEmpty()) {
                                Text(
                                    text = "No archive entries were found.",
                                    color = TextSecondary,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            } else {
                                uiState.entries.take(300).forEach { entry ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.FolderOpen,
                                            contentDescription = null,
                                            tint = if (entry.isDirectory) {
                                                ElectricBlueBright
                                            } else {
                                                TextTertiary
                                            },
                                            modifier = Modifier.size(19.dp)
                                        )

                                        Column(
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(
                                                text = entry.name,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 3,
                                                overflow = TextOverflow.Ellipsis
                                            )

                                            Text(
                                                text = if (entry.isDirectory) {
                                                    "Folder"
                                                } else {
                                                    formatByteSize(entry.sizeBytes)
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = TextTertiary
                                            )
                                        }
                                    }
                                }

                                if (uiState.entries.size > 300) {
                                    Text(
                                        text = "Showing the first 300 entries to keep the screen responsive. Total entries: ${uiState.entries.size}.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            OutlinedButton(
                                onClick = onReset,
                                modifier = Modifier.fillMaxWidth(),
                                border = BorderStroke(1.dp, GraphiteOutline)
                            ) {
                                Icon(
                                    Icons.Rounded.RestartAlt,
                                    contentDescription = null
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Close archive")
                            }
                        }
                    }
                }
            }

            item {
                AnimatedVisibility(
                    visible = uiState is IpaImportUiState.Analyzing
                ) {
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
                                progress = {
                                    uiState.progress.fraction.coerceIn(0.05f, 1f)
                                },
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
                AnimatedVisibility(
                    visible = uiState is IpaImportUiState.Failed
                ) {
                    if (uiState is IpaImportUiState.Failed) {
                        Surface(
                            color = StatusUnsupportedBg,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(
                                1.dp,
                                StatusUnsupported.copy(alpha = 0.45f)
                            ),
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
          
