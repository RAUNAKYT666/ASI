package com.example.runtime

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeveloperBoard
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.bridge.ComponentAvailability
import com.example.bridge.NativeRuntimeState
import com.example.bridge.RuntimeComponentStatus
import com.example.ui.components.AsiCard
import com.example.ui.components.KeyValueRow
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.ElectricBlueContainer
import com.example.ui.theme.GraphiteOutline
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.StatusCompatible
import com.example.ui.theme.StatusCompatibleBg
import com.example.ui.theme.StatusUnsupported
import com.example.ui.theme.StatusUnsupportedBg
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.StatusWarningBg
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NativeRuntimeScreen(
    runtimeState: NativeRuntimeState,
    onRecheckBridge: () -> Unit,
    modifier: Modifier = Modifier
) {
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
                    title = "Native Runtime",
                    subtitle = "JNI Integration Status & Subsystem Architecture",
                    trailing = {
                        IconButton(
                            onClick = onRecheckBridge,
                            modifier = Modifier.testTag("recheck_runtime_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Recheck native JNI library",
                                tint = TextSecondary
                            )
                        }
                    }
                )
            }

            // Primary Runtime Diagnostic Card
            item {
                AsiCard(accentBorder = false, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeveloperBoard,
                                contentDescription = "Native runtime icon",
                                tint = StatusWarning,
                                modifier = Modifier.size(24.dp)
                            )
                            Column {
                                Text(
                                    text = runtimeState.statusHeadline,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = StatusWarning
                                )
                                Text(
                                    text = "Milestone 1 provides local IPA inspection and prepared JNI contracts.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    KeyValueRow("Runtime Version", runtimeState.runtimeVersion)
                    KeyValueRow("Native Library", runtimeState.nativeLibraryName, monospaceValue = true)
                    KeyValueRow(
                        "Library Availability",
                        if (runtimeState.nativeLibraryAvailable) "Loaded via JNI" else "Not Packaged / Unavailable"
                    )
                    KeyValueRow("Initialization", runtimeState.initializationStatus)
                    KeyValueRow("JNI Protocol", runtimeState.jniProtocolVersion, monospaceValue = true)
                    KeyValueRow("Target ABI", runtimeState.targetRuntimeArch, monospaceValue = true)

                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        color = ObsidianBlack,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, GraphiteOutline)
                    ) {
                        Text(
                            text = "Diagnostic: ${runtimeState.loadDiagnosticMessage}",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextTertiary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp)
                        )
                    }
                }
            }

            // Supported Architectures
            item {
                AsiCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Host Device Supported ABIs",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    if (runtimeState.hostDeviceAbis.isEmpty()) {
                        Text("No host ABIs reported.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            runtimeState.hostDeviceAbis.forEach { abi ->
                                StatusPill(
                                    text = abi,
                                    tint = ElectricBlueBright,
                                    background = ElectricBlueContainer
                                )
                            }
                        }
                    }
                }
            }

            item {
                SectionHeader(
                    title = "Subsystem Component Matrix",
                    subtitle = "Implemented vs prepared stubs vs missing components"
                )
            }

            items(runtimeState.components, key = { it.id }) { component ->
                RuntimeComponentRow(component)
            }
        }
    }
}

@Composable
private fun RuntimeComponentRow(component: RuntimeComponentStatus) {
    val (pillText, pillTint, pillBg) = when (component.availability) {
        ComponentAvailability.IMPLEMENTED ->
            Triple("IMPLEMENTED", StatusCompatible, StatusCompatibleBg)
        ComponentAvailability.PREPARED_STUB ->
            Triple("PREPARED STUB", ElectricBlueBright, ElectricBlueContainer)
        ComponentAvailability.NOT_IMPLEMENTED ->
            Triple("MISSING / FUTURE", StatusUnsupported, StatusUnsupportedBg)
    }

    AsiCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = component.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = component.layer,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextTertiary
                )
            }
            StatusPill(text = pillText, tint = pillTint, background = pillBg)
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = component.description,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )
    }
}
