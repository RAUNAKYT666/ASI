package com.example.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material.icons.rounded.SettingsInputComponent
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.formatByteSize
import com.example.ui.components.AsiCard
import com.example.ui.components.CompatibilityBadge
import com.example.ui.components.SafeAppIcon
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.TelemetryMetricTile
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.ElectricBlueContainer
import com.example.ui.theme.GraphiteBase
import com.example.ui.theme.GraphiteOutline
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.StatusCompatible
import com.example.ui.theme.StatusCompatibleBg
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.StatusWarningBg
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DashboardScreen(
    uiState: DashboardUiState,
    onNavigateToImporter: () -> Unit,
    onNavigateToRuntime: () -> Unit,
    onNavigateToLibrary: () -> Unit,
    onOpenRecord: (Long) -> Unit,
    onRefreshTelemetry: () -> Unit,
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
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Hero ASI Identity Banner
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = GraphiteBase,
                    border = BorderStroke(1.dp, GraphiteOutline)
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Image(
                            painter = painterResource(id = R.drawable.img_asi_banner_1796725385264),
                            contentDescription = "ASI Subsystem architecture graphic",
                            contentScale = ContentScale.Crop,
                            alpha = 0.42f,
                            modifier = Modifier.matchParentSize()
                        )
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(
                                            ObsidianBlack.copy(alpha = 0.94f),
                                            GraphiteBase.copy(alpha = 0.78f),
                                            Color.Transparent
                                        )
                                    )
                                )
                        )

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.ic_asi_foreground_1796725383957),
                                    contentDescription = "ASI Manager Logo",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = uiState.projectName,
                                            style = MaterialTheme.typography.headlineMedium,
                                            color = MaterialTheme.colorScheme.onBackground
                                        )
                                        StatusPill(
                                            text = "v${uiState.versionName}",
                                            tint = ElectricBlueBright,
                                            background = ElectricBlueContainer
                                        )
                                    }
                                    Text(
                                        text = uiState.projectSubtitle,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextSecondary
                                    )
                                }
                            }

                            Surface(
                                color = GraphiteBase.copy(alpha = 0.85f),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.3f))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Shield,
                                            contentDescription = "Milestone development status",
                                            tint = ElectricBlueBright,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = uiState.milestoneStatus,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    Text(
                                        text = "LOCAL-FIRST",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = StatusCompatible
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = onNavigateToImporter,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("import_ipa_button"),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = ElectricBlue,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.FileOpen,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Inspect .ipa", style = MaterialTheme.typography.labelLarge)
                                }
                                OutlinedButton(
                                    onClick = onNavigateToLibrary,
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("open_library_button"),
                                    border = BorderStroke(1.dp, GraphiteOutline),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Layers,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                        tint = TextSecondary
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Library (${uiState.totalLibraryCount})",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Native Runtime Readiness Card
            item {
                AsiCard(
                    onClick = onNavigateToRuntime,
                    accentBorder = false,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("runtime_status_card")
                ) {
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
                            Surface(
                                color = StatusWarningBg,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.SettingsInputComponent,
                                        contentDescription = "Native runtime status",
                                        tint = StatusWarning,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Column {
                                Text(
                                    text = "Native Runtime Status",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextTertiary
                                )
                                Text(
                                    text = uiState.runtimeState.statusHeadline,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = StatusWarning
                                )
                            }
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = "Open Native Runtime Console",
                            tint = TextSecondary
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Static IPA & Mach-O analysis is active. Native Darwin Mach-O execution, dyld linker, and UIKit bridge are staged for future milestones.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }

            // Host Device Telemetry
            item {
                SectionHeader(
                    title = "Host Environment",
                    subtitle = uiState.telemetry.deviceModel,
                    trailing = {
                        IconButton(
                            onClick = onRefreshTelemetry,
                            modifier = Modifier.testTag("refresh_telemetry_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Refresh host device telemetry",
                                tint = TextSecondary
                            )
                        }
                    }
                )
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TelemetryMetricTile(
                            label = "ANDROID OS",
                            value = "API ${uiState.telemetry.apiLevel}",
                            detail = uiState.telemetry.androidVersionLabel,
                            icon = Icons.Rounded.Android,
                            modifier = Modifier.weight(1f)
                        )
                        TelemetryMetricTile(
                            label = "CPU ARCHITECTURE",
                            value = uiState.telemetry.primaryCpuAbi,
                            detail = if (uiState.telemetry.isArm64Device) "ARM64 target ready" else "Non-ARM64 host",
                            icon = Icons.Rounded.Memory,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TelemetryMetricTile(
                            label = "AVAILABLE RAM",
                            value = formatByteSize(uiState.telemetry.availableMemoryBytes),
                            detail = "of ${formatByteSize(uiState.telemetry.totalMemoryBytes)} total",
                            icon = Icons.Rounded.Memory,
                            modifier = Modifier.weight(1f)
                        )
                        TelemetryMetricTile(
                            label = "AVAILABLE STORAGE",
                            value = formatByteSize(uiState.telemetry.availableStorageBytes),
                            detail = "of ${formatByteSize(uiState.telemetry.totalStorageBytes)} data",
                            icon = Icons.Rounded.SdStorage,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Recent IPA Analysis
            item {
                SectionHeader(
                    title = "Recent IPA Analysis",
                    subtitle = "Latest locally inspected package",
                    trailing = if (uiState.latestRecord != null) {
                        {
                            StatusPill(
                                text = "STATIC REPORT",
                                tint = StatusCompatible,
                                background = StatusCompatibleBg
                            )
                        }
                    } else null
                )
            }

            item {
                val latest = uiState.latestRecord
                if (latest == null) {
                    AsiCard(
                        onClick = onNavigateToImporter,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("empty_recent_analysis_card")
                    ) {
                        Text(
                            text = "No IPA archives inspected yet",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Select a local .ipa file via Storage Access Framework to inspect its Payload bundle, Info.plist, Mach-O headers, and architecture compatibility.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                } else {
                    val formattedDate = SimpleDateFormat("MMM d, HH:mm", Locale.US)
                        .format(Date(latest.analyzedAtEpochMs))
                    AsiCard(
                        onClick = { onOpenRecord(latest.id) },
                        accentBorder = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("recent_analysis_card")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SafeAppIcon(
                                iconPath = latest.extractedIconPath,
                                appName = latest.displayName,
                                size = 48.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = latest.displayName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = latest.bundleIdentifier ?: latest.fileName,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = formattedDate,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextTertiary
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CompatibilityBadge(status = latest.compatibilityStatus)
                            Text(
                                text = latest.architectures.ifEmpty { listOf("No Mach-O") }.joinToString(", "),
                                style = MaterialTheme.typography.labelMedium,
                                color = ElectricBlueBright
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = latest.summaryReason,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
