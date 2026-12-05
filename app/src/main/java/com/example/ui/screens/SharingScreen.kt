package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.TetherConfig
import com.example.model.TetherMode
import com.example.model.TetherRuntimeState
import com.example.model.TransportType
import com.example.ui.PermissionSnapshot
import com.example.ui.components.LiveTelemetryCard
import com.example.ui.components.NmeaMonitorCard
import com.example.ui.components.PermissionNoticeCard
import com.example.ui.components.PrimaryActionButton
import com.example.ui.theme.JetBrainsMonoFontFamily

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SharingScreen(
    config: TetherConfig,
    runtimeState: TetherRuntimeState,
    permissions: PermissionSnapshot,
    previewLocalIp: String,
    isBluetoothEnabled: Boolean,
    onRequestLocationPermission: () -> Unit,
    onRequestBluetoothPermission: () -> Unit,
    onRequestEnableBluetooth: () -> Unit,
    onToggleWifiSharing: () -> Unit,
    onToggleBluetoothSharing: () -> Unit,
    onSelectInterval: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isSharingWifi = runtimeState.activeMode == TetherMode.SHARING &&
        runtimeState.activeTransport == TransportType.WIFI
    val isSharingBt = runtimeState.activeMode == TetherMode.SHARING &&
        runtimeState.activeTransport == TransportType.BLUETOOTH

    val displayedIp = if (isSharingWifi && runtimeState.localIpAddress != "0.0.0.0") {
        runtimeState.localIpAddress
    } else {
        previewLocalIp
    }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = stringResource(R.string.sharing_header),
                style = MaterialTheme.typography.headlineSmall,
            )
            Text(
                text = stringResource(R.string.sharing_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (!permissions.hasLocation) {
            PermissionNoticeCard(
                title = "Location Permission Needed",
                description = stringResource(R.string.location_permission_needed),
                actionLabel = stringResource(R.string.grant_permission),
                onAction = onRequestLocationPermission,
                testTag = "grant_location_permission_button",
            )
        }

        if (!runtimeState.errorMessage.isNullOrBlank() && runtimeState.activeMode == TetherMode.SHARING) {
            PermissionNoticeCard(
                title = "Sharing Notice",
                description = runtimeState.errorMessage,
                actionLabel = stringResource(R.string.stop_session),
                onAction = onToggleWifiSharing,
                testTag = "sharing_error_stop_button",
                isErrorTone = true,
            )
        }

        // Wi-Fi Hotspot Sharing Card
        val activeWifiCardColor = lerp(
            MaterialTheme.colorScheme.surfaceContainer,
            MaterialTheme.colorScheme.primaryContainer,
            0.35f,
        )
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = if (isSharingWifi) activeWifiCardColor else MaterialTheme.colorScheme.surfaceContainer,
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = if (isSharingWifi) 0.dp else 1.dp),
            border = if (isSharingWifi) {
                BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
            } else {
                null
            },
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        modifier = Modifier.size(52.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WifiTethering,
                            contentDescription = stringResource(R.string.wifi_hotspot_sharing),
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.wifi_hotspot_sharing),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = stringResource(R.string.wifi_sharing_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(
                                R.string.active_endpoint_format,
                                displayedIp,
                                config.tcpPort,
                            ),
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (isSharingWifi) {
                            Text(
                                text = "${runtimeState.connectedClientsCount} client(s)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }

                if (!config.wifiSharingEnabled && !isSharingWifi) {
                    Text(
                        text = stringResource(R.string.wifi_sharing_disabled_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                }

                PrimaryActionButton(
                    label = when {
                        isSharingWifi -> stringResource(R.string.stop_sharing)
                        !config.wifiSharingEnabled -> stringResource(R.string.enable_and_start)
                        else -> stringResource(R.string.start_sharing)
                    },
                    isActive = isSharingWifi,
                    onClick = {
                        if (!permissions.hasLocation) {
                            onRequestLocationPermission()
                        } else {
                            onToggleWifiSharing()
                        }
                    },
                    testTag = "wifi_sharing_toggle_button",
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        // Bluetooth Sharing Card
        val activeBtCardColor = lerp(
            MaterialTheme.colorScheme.surfaceContainer,
            MaterialTheme.colorScheme.secondaryContainer,
            0.40f,
        )
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = if (isSharingBt) activeBtCardColor else MaterialTheme.colorScheme.surfaceContainer,
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = if (isSharingBt) 0.dp else 1.dp),
            border = if (isSharingBt) {
                BorderStroke(1.5.dp, MaterialTheme.colorScheme.secondary)
            } else {
                null
            },
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.size(52.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bluetooth,
                            contentDescription = stringResource(R.string.bluetooth_sharing),
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.bluetooth_sharing),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = stringResource(R.string.bluetooth_sharing_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                if (isSharingBt) {
                    Text(
                        text = stringResource(
                            R.string.connected_clients_format,
                            runtimeState.connectedClientsCount,
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                }

                PrimaryActionButton(
                    label = when {
                        isSharingBt -> stringResource(R.string.stop_sharing)
                        !permissions.hasBluetoothConnect -> stringResource(R.string.grant_permission)
                        !isBluetoothEnabled -> "Enable Bluetooth"
                        else -> stringResource(R.string.start_sharing)
                    },
                    isActive = isSharingBt,
                    onClick = {
                        when {
                            !permissions.hasLocation -> onRequestLocationPermission()
                            !permissions.hasBluetoothConnect -> onRequestBluetoothPermission()
                            !isBluetoothEnabled -> onRequestEnableBluetooth()
                            else -> onToggleBluetoothSharing()
                        }
                    },
                    testTag = "bluetooth_sharing_toggle_button",
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        // Quick Interval Selector Card
        ElevatedCard(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.elevatedCardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Timer,
                            contentDescription = stringResource(R.string.interval_label),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = "${stringResource(R.string.interval_label)}: ${TetherConfig.formatIntervalSeconds(config.intervalMillis)}s",
                            style = MaterialTheme.typography.titleSmall,
                        )
                    }
                    if (config.smartIntervalEnabled) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                        ) {
                            Text(
                                text = "Smart skip: ${config.smartSkipCount}x",
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    TetherConfig.INTERVAL_PRESETS_MS.forEach { ms ->
                        val secLabel = TetherConfig.formatIntervalSeconds(ms)
                        FilterChip(
                            selected = config.intervalMillis == ms,
                            onClick = { onSelectInterval(ms) },
                            label = { Text("${secLabel}s") },
                            modifier = Modifier.testTag("interval_chip_${ms}"),
                        )
                    }
                }
            }
        }

        LiveTelemetryCard(
            fix = if (runtimeState.activeMode == TetherMode.SHARING) runtimeState.currentFix else null,
            packetsTransferred = if (runtimeState.activeMode == TetherMode.SHARING) runtimeState.packetsTransferred else 0L,
            latestNmeaLine = if (runtimeState.activeMode == TetherMode.SHARING) runtimeState.recentNmeaLines.firstOrNull() else null,
            isActive = runtimeState.activeMode == TetherMode.SHARING,
            packetsSkipped = if (runtimeState.activeMode == TetherMode.SHARING) runtimeState.packetsSkipped else 0L,
        )

        AnimatedVisibility(visible = config.showNmeaMonitor) {
            NmeaMonitorCard(lines = runtimeState.recentNmeaLines)
        }

        Spacer(modifier = Modifier.height(8.dp))
    }
}
