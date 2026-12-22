package com.example

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ShareLocation
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.ShareLocation
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.TetherMode
import com.example.model.TransportType
import com.example.ui.MainTab
import com.example.ui.TetherViewModel
import com.example.ui.components.StatusPillBadge
import com.example.ui.screens.ReceivingScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SharingScreen
import com.example.ui.theme.GpsTetherTheme

class MainActivity : ComponentActivity() {

    private val viewModel: TetherViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            GpsTetherTheme {
                GpsTetherApp(viewModel = viewModel)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GpsTetherApp(viewModel: TetherViewModel) {
    val context = LocalContext.current
    val config by viewModel.config.collectAsStateWithLifecycle()
    val runtimeState by viewModel.runtimeState.collectAsStateWithLifecycle()
    val uiExtras by viewModel.uiExtras.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshSystemReadiness()
    }

    LaunchedEffect(uiExtras.statusBannerMessage) {
        val msg = uiExtras.statusBannerMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.dismissBanner()
        }
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        viewModel.refreshSystemReadiness()
    }

    val backgroundLocationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        viewModel.refreshSystemReadiness()
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        viewModel.refreshSystemReadiness()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !uiExtras.permissions.hasNotifications) {
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val bluetoothPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        viewModel.refreshSystemReadiness()
    }

    val enableBluetoothLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) {
        viewModel.refreshSystemReadiness()
    }

    val requestLocationPermissions = {
        locationPermissionLauncher.launch(
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION,
            ),
        )
    }

    val requestBluetoothPermissions = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            bluetoothPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.BLUETOOTH_CONNECT,
                    Manifest.permission.BLUETOOTH_SCAN,
                ),
            )
        } else {
            viewModel.refreshSystemReadiness()
        }
    }

    val requestEnableBluetooth = {
        runCatching {
            enableBluetoothLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
        }
        Unit
    }

    val openDeveloperOptions = {
        val devIntent = Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
        if (devIntent.resolveActivity(context.packageManager) != null) {
            context.startActivity(devIntent)
        } else {
            context.startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }

    val openBluetoothSettings = {
        context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
    }

    val openAppSettings = {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null),
        )
        context.startActivity(intent)
    }

    val requestBackgroundLocation = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            backgroundLocationLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
        } else {
            viewModel.refreshSystemReadiness()
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge,
                        )
                    },
                    navigationIcon = {
                        StatusPillBadge(
                            connectionState = runtimeState.connectionState,
                            activeMode = runtimeState.activeMode,
                            modifier = Modifier.padding(start = 12.dp),
                        )
                    },
                    actions = {
                        if (runtimeState.activeMode != TetherMode.NONE) {
                            IconButton(
                                onClick = { viewModel.stopSession() },
                                modifier = Modifier.testTag("top_stop_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Stop,
                                    contentDescription = stringResource(R.string.stop_session),
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ),
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar {
                        MainTab.entries.forEach { tab ->
                            val selected = uiExtras.selectedTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = tabIcon(tab, selected),
                                        contentDescription = stringResource(tabLabelRes(tab)),
                                    )
                                },
                                label = { Text(stringResource(tabLabelRes(tab))) },
                                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}"),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail) {
                    NavigationRail(modifier = Modifier.fillMaxHeight()) {
                        MainTab.entries.forEach { tab ->
                            val selected = uiExtras.selectedTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = tabIcon(tab, selected),
                                        contentDescription = stringResource(tabLabelRes(tab)),
                                    )
                                },
                                label = { Text(stringResource(tabLabelRes(tab))) },
                                modifier = Modifier.testTag("nav_rail_${tab.name.lowercase()}"),
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 640.dp),
                        verticalArrangement = Arrangement.Top,
                    ) {
                        when (uiExtras.selectedTab) {
                            MainTab.SHARING -> SharingScreen(
                                config = config,
                                runtimeState = runtimeState,
                                permissions = uiExtras.permissions,
                                previewLocalIp = uiExtras.previewLocalIp,
                                isBluetoothEnabled = uiExtras.isBluetoothEnabled,
                                onRequestLocationPermission = requestLocationPermissions,
                                onRequestBluetoothPermission = requestBluetoothPermissions,
                                onRequestEnableBluetooth = requestEnableBluetooth,
                                onToggleWifiSharing = {
                                    val isWifiActive = runtimeState.activeMode == TetherMode.SHARING &&
                                        runtimeState.activeTransport == TransportType.WIFI
                                    if (isWifiActive) {
                                        viewModel.stopSession()
                                    } else {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !uiExtras.permissions.hasNotifications) {
                                            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        }
                                        viewModel.startSharing(TransportType.WIFI)
                                    }
                                },
                                onToggleBluetoothSharing = {
                                    val isBtActive = runtimeState.activeMode == TetherMode.SHARING &&
                                        runtimeState.activeTransport == TransportType.BLUETOOTH
                                    if (isBtActive) {
                                        viewModel.stopSession()
                                    } else {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !uiExtras.permissions.hasNotifications) {
                                            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        }
                                        viewModel.startSharing(TransportType.BLUETOOTH)
                                    }
                                },
                                onSelectInterval = { viewModel.setIntervalMillis(it) },
                            )

                            MainTab.RECEIVING -> ReceivingScreen(
                                config = config,
                                runtimeState = runtimeState,
                                permissions = uiExtras.permissions,
                                mockStatus = uiExtras.mockStatus,
                                detectedGatewayIp = uiExtras.detectedGatewayIp,
                                manualHostIpOverride = uiExtras.manualHostIpOverride,
                                isBluetoothEnabled = uiExtras.isBluetoothEnabled,
                                pairedDevices = uiExtras.pairedDevices,
                                onOpenDeveloperOptions = openDeveloperOptions,
                                onOpenBluetoothSettings = openBluetoothSettings,
                                onRequestBluetoothPermission = requestBluetoothPermissions,
                                onRequestEnableBluetooth = requestEnableBluetooth,
                                onHostIpChanged = { viewModel.setTargetHostIp(it) },
                                onDetectGateway = { viewModel.detectAndSetGatewayIp() },
                                onSelectBtDevice = { viewModel.selectBluetoothDevice(it) },
                                onToggleWifiReceiving = {
                                    val isWifiActive = runtimeState.activeMode == TetherMode.RECEIVING &&
                                        runtimeState.activeTransport == TransportType.WIFI
                                    if (isWifiActive) {
                                        viewModel.stopSession()
                                    } else {
                                        viewModel.startReceiving(TransportType.WIFI)
                                    }
                                },
                                onToggleBluetoothReceiving = {
                                    val isBtActive = runtimeState.activeMode == TetherMode.RECEIVING &&
                                        runtimeState.activeTransport == TransportType.BLUETOOTH
                                    if (isBtActive) {
                                        viewModel.stopSession()
                                    } else {
                                        viewModel.startReceiving(TransportType.BLUETOOTH)
                                    }
                                },
                            )

                            MainTab.SETTINGS -> SettingsScreen(
                                config = config,
                                runtimeState = runtimeState,
                                permissions = uiExtras.permissions,
                                onWifiSharingToggled = { viewModel.setWifiSharingEnabled(it) },
                                onApplyTcpPort = { viewModel.setTcpPort(it) },
                                onSelectInterval = { viewModel.setIntervalMillis(it) },
                                onSmartIntervalToggled = { viewModel.setSmartIntervalEnabled(it) },
                                onSelectSmartSkipCount = { viewModel.setSmartSkipCount(it) },
                                onRequestForegroundLocation = requestLocationPermissions,
                                onRequestBackgroundLocation = requestBackgroundLocation,
                                onOpenAppSettings = openAppSettings,
                                onClearAutoLaunch = { viewModel.clearLastAutoLaunchMode() },
                                onToggleNmeaMonitor = { viewModel.setShowNmeaMonitor(it) },
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun tabLabelRes(tab: MainTab): Int = when (tab) {
    MainTab.SHARING -> R.string.tab_sharing
    MainTab.RECEIVING -> R.string.tab_receiving
    MainTab.SETTINGS -> R.string.tab_settings
}

private fun tabIcon(tab: MainTab, selected: Boolean) = when (tab) {
    MainTab.SHARING -> if (selected) Icons.Rounded.ShareLocation else Icons.Outlined.ShareLocation
    MainTab.RECEIVING -> if (selected) Icons.Rounded.Download else Icons.Outlined.Download
    MainTab.SETTINGS -> if (selected) Icons.Rounded.Settings else Icons.Outlined.Settings
}
