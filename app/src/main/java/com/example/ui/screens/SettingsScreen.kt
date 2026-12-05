package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.SettingsEthernet
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import android.widget.Toast
import com.example.BuildConfig
import com.example.R
import com.example.automation.TetherAutomationContract
import com.example.model.TetherConfig
import com.example.model.TetherMode
import com.example.model.TetherRuntimeState
import com.example.ui.PermissionSnapshot
import com.example.ui.components.NmeaMonitorCard
import com.example.ui.theme.JetBrainsMonoFontFamily

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    config: TetherConfig,
    runtimeState: TetherRuntimeState,
    permissions: PermissionSnapshot,
    onWifiSharingToggled: (Boolean) -> Unit,
    onApplyTcpPort: (Int) -> Unit,
    onSelectInterval: (Long) -> Unit,
    onSmartIntervalToggled: (Boolean) -> Unit,
    onSelectSmartSkipCount: (Int) -> Unit,
    onRequestForegroundLocation: () -> Unit,
    onRequestBackgroundLocation: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onClearAutoLaunch: () -> Unit,
    onToggleNmeaMonitor: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var portText by remember(config.tcpPort) { mutableStateOf(config.tcpPort.toString()) }
    var customIntervalText by remember(config.intervalMillis) {
        mutableStateOf(TetherConfig.formatIntervalSeconds(config.intervalMillis))
    }
    var smartSkipText by remember(config.smartSkipCount) {
        mutableStateOf(config.smartSkipCount.toString())
    }

    LaunchedEffect(config.tcpPort) {
        portText = config.tcpPort.toString()
    }
    LaunchedEffect(config.intervalMillis) {
        customIntervalText = TetherConfig.formatIntervalSeconds(config.intervalMillis)
    }
    LaunchedEffect(config.smartSkipCount) {
        smartSkipText = config.smartSkipCount.toString()
    }

    val parsedPort = portText.toIntOrNull()
    val isPortValid = parsedPort != null && parsedPort in 1024..65535
    val parsedIntervalSec = customIntervalText.toDoubleOrNull()
    val parsedIntervalMs = parsedIntervalSec?.let { Math.round(it * 1000.0) }
    val isIntervalValid = parsedIntervalMs != null &&
        parsedIntervalMs in TetherConfig.MIN_INTERVAL_MILLIS..TetherConfig.MAX_INTERVAL_MILLIS
    val parsedSmartSkip = smartSkipText.toIntOrNull()
    val isSmartSkipValid = parsedSmartSkip != null &&
        parsedSmartSkip in TetherConfig.MIN_SMART_SKIP_COUNT..TetherConfig.MAX_SMART_SKIP_COUNT

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = stringResource(R.string.settings_header),
            style = MaterialTheme.typography.headlineSmall,
        )

        // Wi-Fi NMEA Port & Toggle Card
        ElevatedCard(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.elevatedCardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
            ),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = stringResource(R.string.enable_nmea_wifi_sharing),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = stringResource(R.string.enable_nmea_wifi_sharing_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = config.wifiSharingEnabled,
                        onCheckedChange = onWifiSharingToggled,
                        modifier = Modifier.testTag("wifi_sharing_switch"),
                    )
                }

                HorizontalDivider()

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SettingsEthernet,
                        contentDescription = stringResource(R.string.nmea_tcp_port),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = stringResource(R.string.nmea_tcp_port),
                        style = MaterialTheme.typography.titleSmall,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedTextField(
                        value = portText,
                        onValueChange = { portText = it.filter { ch -> ch.isDigit() }.take(5) },
                        singleLine = true,
                        isError = !isPortValid,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        supportingText = {
                            Text(if (isPortValid) "Range: 1024 – 65535 (default 10110)" else "Enter port 1024–65535")
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tcp_port_input"),
                    )
                    FilledTonalButton(
                        onClick = { parsedPort?.let(onApplyTcpPort) },
                        enabled = isPortValid && parsedPort != config.tcpPort,
                        modifier = Modifier
                            .padding(top = 4.dp)
                            .height(48.dp)
                            .testTag("apply_port_button"),
                    ) {
                        Text(stringResource(R.string.apply))
                    }
                }
            }
        }

        // Sharing Interval Card
        ElevatedCard(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.elevatedCardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
            ),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Timer,
                        contentDescription = stringResource(R.string.sharing_interval_title),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = stringResource(R.string.sharing_interval_title),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                Text(
                    text = stringResource(R.string.sharing_interval_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    TetherConfig.INTERVAL_PRESETS_MS.forEach { ms ->
                        FilterChip(
                            selected = config.intervalMillis == ms,
                            onClick = { onSelectInterval(ms) },
                            label = { Text("${TetherConfig.formatIntervalSeconds(ms)}s") },
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedTextField(
                        value = customIntervalText,
                        onValueChange = { input ->
                            val filtered = input.filter { it.isDigit() || it == '.' }
                            if (filtered.count { it == '.' } <= 1 && filtered.length <= 6) {
                                customIntervalText = filtered
                            }
                        },
                        label = { Text(stringResource(R.string.custom_interval_seconds)) },
                        singleLine = true,
                        isError = !isIntervalValid,
                        supportingText = {
                            Text(if (isIntervalValid) "Min 0.2s – Max 3600s" else "Enter 0.2 – 3600")
                        },
                        textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("custom_interval_input"),
                    )
                    FilledTonalButton(
                        onClick = { parsedIntervalMs?.let(onSelectInterval) },
                        enabled = isIntervalValid && parsedIntervalMs != config.intervalMillis,
                        modifier = Modifier
                            .padding(top = 8.dp)
                            .height(48.dp)
                            .testTag("apply_interval_button"),
                    ) {
                        Text(stringResource(R.string.apply))
                    }
                }
            }
        }

        // Smart Interval Card
        ElevatedCard(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.elevatedCardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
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
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = stringResource(R.string.smart_interval_title),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = stringResource(R.string.smart_interval_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = config.smartIntervalEnabled,
                        onCheckedChange = onSmartIntervalToggled,
                        modifier = Modifier.testTag("smart_interval_switch"),
                    )
                }

                AnimatedVisibility(visible = config.smartIntervalEnabled) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        HorizontalDivider()
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            TetherConfig.SMART_SKIP_PRESETS.forEach { count ->
                                FilterChip(
                                    selected = config.smartSkipCount == count,
                                    onClick = { onSelectSmartSkipCount(count) },
                                    label = { Text("${count}x") },
                                    modifier = Modifier.testTag("smart_skip_chip_${count}"),
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedTextField(
                                value = smartSkipText,
                                onValueChange = { smartSkipText = it.filter { ch -> ch.isDigit() }.take(2) },
                                label = { Text(stringResource(R.string.smart_skip_count_label)) },
                                singleLine = true,
                                isError = !isSmartSkipValid,
                                supportingText = {
                                    Text(if (isSmartSkipValid) "Range: 1 – 60 (default 3)" else "Enter 1 – 60")
                                },
                                textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("custom_smart_skip_input"),
                            )
                            FilledTonalButton(
                                onClick = { parsedSmartSkip?.let(onSelectSmartSkipCount) },
                                enabled = isSmartSkipValid && parsedSmartSkip != config.smartSkipCount,
                                modifier = Modifier
                                    .padding(top = 8.dp)
                                    .height(48.dp)
                                    .testTag("apply_smart_skip_button"),
                            ) {
                                Text(stringResource(R.string.apply))
                            }
                        }
                    }
                }
            }
        }

        // Background Location ("Allow all the time") Card
        ElevatedCard(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.elevatedCardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
            ),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = if (permissions.hasBackgroundLocation) {
                            Icons.Rounded.CheckCircle
                        } else {
                            Icons.Rounded.MyLocation
                        },
                        contentDescription = stringResource(R.string.bg_location_title),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = stringResource(R.string.bg_location_title),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }

                Text(
                    text = when {
                        permissions.hasBackgroundLocation -> stringResource(R.string.bg_location_granted)
                        !permissions.hasLocation -> stringResource(R.string.bg_location_needs_fg)
                        else -> stringResource(R.string.bg_location_needed)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (!permissions.hasBackgroundLocation) {
                        FilledTonalButton(
                            onClick = {
                                if (!permissions.hasLocation) {
                                    onRequestForegroundLocation()
                                } else {
                                    onRequestBackgroundLocation()
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("request_bg_location_button"),
                        ) {
                            Text(
                                text = if (!permissions.hasLocation) {
                                    stringResource(R.string.grant_permission)
                                } else {
                                    stringResource(R.string.enable_all_the_time)
                                },
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = onOpenAppSettings,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("open_app_settings_button"),
                    ) {
                        Text(stringResource(R.string.open_app_permissions))
                    }
                }
            }
        }

        // Launch Auto-Resume Card
        ElevatedCard(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.elevatedCardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
            ),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.History,
                        contentDescription = stringResource(R.string.launch_resume_title),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = stringResource(R.string.launch_resume_title),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                Text(
                    text = stringResource(R.string.launch_resume_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                val savedSummary = if (config.lastMode == TetherMode.NONE) {
                    "Idle (no mode saved yet)"
                } else {
                    "${config.lastMode.name.lowercase().replaceFirstChar { it.uppercase() }} via ${config.lastTransport.name.lowercase().replaceFirstChar { it.uppercase() }}"
                }
                Text(
                    text = stringResource(R.string.last_saved_mode_format, savedSummary),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )

                OutlinedButton(
                    onClick = onClearAutoLaunch,
                    enabled = config.lastMode != TetherMode.NONE,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("clear_auto_launch_button"),
                ) {
                    Text(stringResource(R.string.clear_auto_launch))
                }
            }
        }

        // Raw NMEA Stream Monitor Toggle
        ElevatedCard(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.elevatedCardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
            ),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f).padding(end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Terminal,
                        contentDescription = stringResource(R.string.nmea_monitor_title),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = stringResource(R.string.nmea_monitor_title),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                Switch(
                    checked = config.showNmeaMonitor,
                    onCheckedChange = onToggleNmeaMonitor,
                    modifier = Modifier.testTag("nmea_monitor_switch"),
                )
            }
        }

        AnimatedVisibility(visible = config.showNmeaMonitor) {
            NmeaMonitorCard(lines = runtimeState.recentNmeaLines)
        }

        // Automation & Routines API Reference Card
        AutomationApiCard()

        Text(
            text = "${stringResource(R.string.app_name)} v${BuildConfig.VERSION_NAME}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .padding(top = 4.dp),
        )

        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun AutomationApiCard() {
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val copiedMsg = stringResource(R.string.copied_to_clipboard)

    val copyText: (String) -> Unit = { value ->
        clipboard.setText(AnnotatedString(value))
        Toast.makeText(context, copiedMsg, Toast.LENGTH_SHORT).show()
    }

    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = stringResource(R.string.automation_api_title),
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = stringResource(R.string.automation_api_title),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            Text(
                text = stringResource(R.string.automation_api_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Text(
                text = "Samsung Modes & Routines: Choose Apps → Open an app or do an app action → GPS Tether (Wi-Fi Share, BT Share, Wi-Fi Receive, Stop Tether).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
            )

            HorizontalDivider()

            Text(
                text = "MacroDroid / Tasker Broadcast Actions",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )

            AutomationCommandRow(
                label = "Start Sharing (extra: transport = wifi | bluetooth, interval = int)",
                command = TetherAutomationContract.ACTION_START_SHARING,
                onCopy = { copyText(TetherAutomationContract.ACTION_START_SHARING) },
            )
            AutomationCommandRow(
                label = "Stop Sharing / Receiving",
                command = TetherAutomationContract.ACTION_STOP_SHARING,
                onCopy = { copyText(TetherAutomationContract.ACTION_STOP_SHARING) },
            )
            AutomationCommandRow(
                label = "Toggle Sharing",
                command = TetherAutomationContract.ACTION_TOGGLE_SHARING,
                onCopy = { copyText(TetherAutomationContract.ACTION_TOGGLE_SHARING) },
            )
            AutomationCommandRow(
                label = "Start Receiving (extra: transport, host, port)",
                command = TetherAutomationContract.ACTION_START_RECEIVING,
                onCopy = { copyText(TetherAutomationContract.ACTION_START_RECEIVING) },
            )
            AutomationCommandRow(
                label = "Deep Link URI (Browser / Shortcut / Routines)",
                command = "gpstether://start?mode=sharing&transport=wifi",
                onCopy = { copyText("gpstether://start?mode=sharing&transport=wifi") },
            )
            AutomationCommandRow(
                label = "Stop Deep Link URI",
                command = "gpstether://stop",
                onCopy = { copyText("gpstether://stop") },
            )
        }
    }
}

@Composable
private fun AutomationCommandRow(
    label: String,
    command: String,
    onCopy: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = command,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            IconButton(onClick = onCopy) {
                Icon(
                    imageVector = Icons.Rounded.ContentCopy,
                    contentDescription = "Copy $command",
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}
