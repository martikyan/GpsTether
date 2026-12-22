package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeveloperMode
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.WifiFind
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.MockLocationStatus
import com.example.model.PairedDeviceInfo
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReceivingScreen(
    config: TetherConfig,
    runtimeState: TetherRuntimeState,
    permissions: PermissionSnapshot,
    mockStatus: MockLocationStatus,
    detectedGatewayIp: String,
    manualHostIpOverride: String?,
    isBluetoothEnabled: Boolean,
    pairedDevices: List<PairedDeviceInfo>,
    onOpenDeveloperOptions: () -> Unit,
    onOpenBluetoothSettings: () -> Unit,
    onRequestBluetoothPermission: () -> Unit,
    onRequestEnableBluetooth: () -> Unit,
    onHostIpChanged: (String) -> Unit,
    onDetectGateway: () -> Unit,
    onSelectBtDevice: (PairedDeviceInfo) -> Unit,
    onToggleWifiReceiving: () -> Unit,
    onToggleBluetoothReceiving: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isReceivingWifi = runtimeState.activeMode == TetherMode.RECEIVING &&
        runtimeState.activeTransport == TransportType.WIFI
    val isReceivingBt = runtimeState.activeMode == TetherMode.RECEIVING &&
        runtimeState.activeTransport == TransportType.BLUETOOTH

    val activeHostIp = runtimeState.remoteEndpointLabel
        .substringBefore(':')
        .takeIf { isReceivingWifi && it.isNotBlank() }
    val displayedHostIp = manualHostIpOverride ?: activeHostIp ?: detectedGatewayIp
    var showBtPicker by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = stringResource(R.string.receiving_header),
                style = MaterialTheme.typography.headlineSmall,
            )
            Text(
                text = stringResource(R.string.receiving_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // Mock Location Readiness Banner
        if (mockStatus == MockLocationStatus.READY) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = stringResource(R.string.mock_ready_title),
                    )
                    Column {
                        Text(
                            text = stringResource(R.string.mock_ready_title),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = stringResource(R.string.mock_ready_desc),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        } else {
            PermissionNoticeCard(
                title = stringResource(R.string.mock_missing_title),
                description = stringResource(R.string.mock_missing_desc),
                actionLabel = stringResource(R.string.open_dev_options),
                onAction = onOpenDeveloperOptions,
                testTag = "open_dev_options_button",
            )
        }

        if (!runtimeState.errorMessage.isNullOrBlank() && runtimeState.activeMode == TetherMode.RECEIVING) {
            PermissionNoticeCard(
                title = "Receiver Status",
                description = runtimeState.errorMessage,
                actionLabel = stringResource(R.string.disconnect),
                onAction = onToggleWifiReceiving,
                testTag = "receiver_error_stop_button",
                isErrorTone = true,
            )
        }

        // Wi-Fi Hotspot Receiver Card
        val activeWifiCardColor = lerp(
            MaterialTheme.colorScheme.surfaceContainer,
            MaterialTheme.colorScheme.primaryContainer,
            0.35f,
        )
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = if (isReceivingWifi) activeWifiCardColor else MaterialTheme.colorScheme.surfaceContainer,
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = if (isReceivingWifi) 0.dp else 1.dp),
            border = if (isReceivingWifi) {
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
                            imageVector = Icons.Rounded.WifiFind,
                            contentDescription = stringResource(R.string.wifi_hotspot_receiver),
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.wifi_hotspot_receiver),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = stringResource(R.string.wifi_receiver_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                OutlinedTextField(
                    value = displayedHostIp,
                    onValueChange = { value ->
                        onHostIpChanged(value)
                    },
                    label = { Text(stringResource(R.string.host_ip_label)) },
                    singleLine = true,
                    enabled = !isReceivingWifi,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    supportingText = {
                        val modeHint = if (manualHostIpOverride.isNullOrBlank()) {
                            stringResource(R.string.auto_detected_gateway_hint)
                        } else {
                            stringResource(R.string.session_override_hint)
                        }
                        Text("$modeHint • Port ${config.tcpPort}")
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("target_host_ip_input"),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onDetectGateway,
                        enabled = !isReceivingWifi,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("detect_gateway_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Router,
                            contentDescription = stringResource(R.string.use_hotspot_gateway),
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(stringResource(R.string.use_hotspot_gateway))
                    }

                    PrimaryActionButton(
                        label = if (isReceivingWifi) stringResource(R.string.disconnect) else stringResource(R.string.connect),
                        isActive = isReceivingWifi,
                        onClick = {
                            if (mockStatus != MockLocationStatus.READY && !isReceivingWifi) {
                                onOpenDeveloperOptions()
                            } else {
                                onToggleWifiReceiving()
                            }
                        },
                        testTag = "wifi_receiver_toggle_button",
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // Bluetooth Receiver Card
        val activeBtCardColor = lerp(
            MaterialTheme.colorScheme.surfaceContainer,
            MaterialTheme.colorScheme.secondaryContainer,
            0.40f,
        )
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = if (isReceivingBt) activeBtCardColor else MaterialTheme.colorScheme.surfaceContainer,
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = if (isReceivingBt) 0.dp else 1.dp),
            border = if (isReceivingBt) {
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
                            imageVector = Icons.Rounded.BluetoothSearching,
                            contentDescription = stringResource(R.string.bluetooth_receiver),
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.bluetooth_receiver),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = stringResource(R.string.bluetooth_receiver_desc),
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
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = config.targetBtName.ifBlank { stringResource(R.string.no_bt_device_selected) },
                                style = MaterialTheme.typography.titleSmall,
                            )
                            if (config.targetBtAddress.isNotBlank()) {
                                Text(
                                    text = config.targetBtAddress,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        FilledTonalButton(
                            onClick = {
                                if (!permissions.hasBluetoothConnect) {
                                    onRequestBluetoothPermission()
                                } else {
                                    showBtPicker = true
                                }
                            },
                            enabled = !isReceivingBt,
                            modifier = Modifier.testTag("select_bt_device_button"),
                        ) {
                            Text(stringResource(R.string.select_bt_device))
                        }
                    }
                }

                PrimaryActionButton(
                    label = when {
                        isReceivingBt -> stringResource(R.string.disconnect)
                        !permissions.hasBluetoothConnect -> stringResource(R.string.grant_permission)
                        !isBluetoothEnabled -> "Enable Bluetooth"
                        mockStatus != MockLocationStatus.READY -> stringResource(R.string.open_dev_options)
                        else -> stringResource(R.string.connect)
                    },
                    isActive = isReceivingBt,
                    enabled = isReceivingBt || config.targetBtAddress.isNotBlank() || !permissions.hasBluetoothConnect || !isBluetoothEnabled || mockStatus != MockLocationStatus.READY,
                    onClick = {
                        when {
                            !permissions.hasBluetoothConnect -> onRequestBluetoothPermission()
                            !isBluetoothEnabled -> onRequestEnableBluetooth()
                            mockStatus != MockLocationStatus.READY -> onOpenDeveloperOptions()
                            else -> onToggleBluetoothReceiving()
                        }
                    },
                    testTag = "bluetooth_receiver_toggle_button",
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        LiveTelemetryCard(
            fix = if (runtimeState.activeMode == TetherMode.RECEIVING) runtimeState.currentFix else null,
            packetsTransferred = if (runtimeState.activeMode == TetherMode.RECEIVING) runtimeState.packetsTransferred else 0L,
            latestNmeaLine = if (runtimeState.activeMode == TetherMode.RECEIVING) runtimeState.recentNmeaLines.firstOrNull() else null,
            isActive = runtimeState.activeMode == TetherMode.RECEIVING,
        )

        AnimatedVisibility(visible = config.showNmeaMonitor) {
            NmeaMonitorCard(lines = runtimeState.recentNmeaLines)
        }

        Spacer(modifier = Modifier.height(8.dp))
    }

    if (showBtPicker) {
        ModalBottomSheet(onDismissRequest = { showBtPicker = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.paired_devices_title),
                        style = MaterialTheme.typography.titleLarge,
                    )
                    OutlinedButton(onClick = onOpenBluetoothSettings) {
                        Text(stringResource(R.string.open_bt_settings))
                    }
                }

                if (pairedDevices.isEmpty()) {
                    Text(
                        text = stringResource(R.string.no_paired_devices),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        items(pairedDevices, key = { it.address }) { device ->
                            ListItem(
                                headlineContent = { Text(device.name) },
                                supportingContent = {
                                    Text(
                                        text = device.address,
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    )
                                },
                                leadingContent = {
                                    Icon(
                                        imageVector = Icons.Rounded.DeveloperMode,
                                        contentDescription = device.name,
                                    )
                                },
                                modifier = Modifier.clickable {
                                    onSelectBtDevice(device)
                                    showBtPicker = false
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}
