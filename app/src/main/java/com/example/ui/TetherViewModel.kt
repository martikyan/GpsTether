package com.example.ui

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.TetherPreferencesRepository
import com.example.location.IntervalLocationSource
import com.example.location.MockLocationInjector
import com.example.model.MockLocationStatus
import com.example.model.PairedDeviceInfo
import com.example.model.TetherConfig
import com.example.model.TetherMode
import com.example.model.TetherRuntimeState
import com.example.model.TransportType
import com.example.network.NetworkUtils
import com.example.service.TetherForegroundService
import com.example.service.TetherRuntimeRepository
import com.example.transport.BluetoothCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class MainTab {
    SHARING,
    RECEIVING,
    SETTINGS,
}

data class PermissionSnapshot(
    val hasLocation: Boolean = false,
    val hasBackgroundLocation: Boolean = false,
    val hasBluetoothConnect: Boolean = true,
    val hasNotifications: Boolean = true,
)

data class TetherUiExtras(
    val selectedTab: MainTab = MainTab.SHARING,
    val permissions: PermissionSnapshot = PermissionSnapshot(),
    val mockStatus: MockLocationStatus = MockLocationStatus.NOT_SELECTED,
    val previewLocalIp: String = "0.0.0.0",
    val detectedGatewayIp: String = TetherConfig.DEFAULT_HOST_IP,
    val manualHostIpOverride: String? = null,
    val isBluetoothEnabled: Boolean = false,
    val pairedDevices: List<PairedDeviceInfo> = emptyList(),
    val statusBannerMessage: String? = null,
)

class TetherViewModel(application: Application) : AndroidViewModel(application) {

    private val context = application.applicationContext
    private val prefsRepo = TetherPreferencesRepository(context)
    private val locationSource = IntervalLocationSource(context)
    private val mockInjector = MockLocationInjector(context)

    val config: StateFlow<TetherConfig> = prefsRepo.configFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = TetherConfig(),
    )

    val runtimeState: StateFlow<TetherRuntimeState> = TetherRuntimeRepository.state

    private val _uiExtras = MutableStateFlow(TetherUiExtras())
    val uiExtras: StateFlow<TetherUiExtras> = _uiExtras.asStateFlow()

    private var hasEvaluatedLaunchResume = false

    init {
        refreshSystemReadiness()
        evaluateAutoResumeOnLaunch()
    }

    fun selectTab(tab: MainTab) {
        _uiExtras.update { it.copy(selectedTab = tab) }
        refreshSystemReadiness()
    }

    fun refreshSystemReadiness() {
        val hasLocation = locationSource.hasLocationPermission()
        val hasBgLocation = locationSource.hasBackgroundLocationPermission()
        val hasBtConnect = BluetoothCompat.hasConnectPermission(context)
        val hasNotifications = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        val mockStatus = mockInjector.checkMockLocationStatus()
        val localIp = NetworkUtils.getLocalIpAddress()
        val gatewayIp = NetworkUtils.detectHotspotGatewayIp(context)
        val btEnabled = BluetoothCompat.isEnabled(context)
        val paired = BluetoothCompat.getPairedDevices(context)

        _uiExtras.update {
            it.copy(
                permissions = PermissionSnapshot(
                    hasLocation = hasLocation,
                    hasBackgroundLocation = hasBgLocation,
                    hasBluetoothConnect = hasBtConnect,
                    hasNotifications = hasNotifications,
                ),
                mockStatus = mockStatus,
                previewLocalIp = localIp,
                detectedGatewayIp = gatewayIp,
                isBluetoothEnabled = btEnabled,
                pairedDevices = paired,
            )
        }
        TetherRuntimeRepository.update { it.copy(mockLocationStatus = mockStatus) }
    }

    private fun evaluateAutoResumeOnLaunch() {
        if (hasEvaluatedLaunchResume) return
        hasEvaluatedLaunchResume = true

        viewModelScope.launch {
            val saved = prefsRepo.configFlow.first()
            if (saved.lastMode == TetherMode.NONE) return@launch

            // Set the initial tab to match the resumed mode
            val targetTab = when (saved.lastMode) {
                TetherMode.SHARING -> MainTab.SHARING
                TetherMode.RECEIVING -> MainTab.RECEIVING
                TetherMode.NONE -> MainTab.SHARING
            }
            _uiExtras.update { it.copy(selectedTab = targetTab) }

            // If service is already actively running in this mode, no need to restart it
            if (runtimeState.value.activeMode == saved.lastMode &&
                runtimeState.value.activeTransport == saved.lastTransport
            ) {
                return@launch
            }

            if (canStartSession(saved.lastMode, saved.lastTransport, saved)) {
                TetherForegroundService.start(context, saved.lastMode, saved.lastTransport)
            } else {
                _uiExtras.update {
                    it.copy(
                        statusBannerMessage = "Grant required permissions or check settings to resume ${saved.lastMode.name.lowercase()} (${saved.lastTransport.name.lowercase()}).",
                    )
                }
            }
        }
    }

    private fun canStartSession(
        mode: TetherMode,
        transport: TransportType,
        currentConfig: TetherConfig,
    ): Boolean {
        refreshSystemReadiness()
        val perms = _uiExtras.value.permissions
        return when (mode) {
            TetherMode.NONE -> false
            TetherMode.SHARING -> {
                if (!perms.hasLocation) return false
                if (transport == TransportType.WIFI && !currentConfig.wifiSharingEnabled) return false
                if (transport == TransportType.BLUETOOTH && (!perms.hasBluetoothConnect || !BluetoothCompat.isEnabled(context))) return false
                true
            }
            TetherMode.RECEIVING -> {
                if (_uiExtras.value.mockStatus != MockLocationStatus.READY) return false
                if (transport == TransportType.BLUETOOTH && (!perms.hasBluetoothConnect || !BluetoothCompat.isEnabled(context) || currentConfig.targetBtAddress.isBlank())) return false
                true
            }
        }
    }

    fun startSharing(transport: TransportType) {
        viewModelScope.launch {
            if (transport == TransportType.WIFI && !config.value.wifiSharingEnabled) {
                prefsRepo.setWifiSharingEnabled(true)
            }
            prefsRepo.saveLastSession(TetherMode.SHARING, transport)
            _uiExtras.update { it.copy(statusBannerMessage = null) }
            TetherForegroundService.start(context, TetherMode.SHARING, transport)
        }
    }

    fun startReceiving(transport: TransportType) {
        viewModelScope.launch {
            val hostOverride = if (transport == TransportType.WIFI) {
                _uiExtras.value.manualHostIpOverride?.trim()?.takeIf { it.isNotBlank() }
            } else {
                null
            }
            val gatewayIp = if (transport == TransportType.WIFI && hostOverride == null) {
                NetworkUtils.detectHotspotGatewayIp(context)
            } else {
                _uiExtras.value.detectedGatewayIp
            }
            prefsRepo.saveLastSession(TetherMode.RECEIVING, transport)
            _uiExtras.update {
                it.copy(
                    detectedGatewayIp = gatewayIp,
                    manualHostIpOverride = hostOverride,
                    statusBannerMessage = null,
                )
            }
            TetherForegroundService.start(context, TetherMode.RECEIVING, transport, hostOverride)
        }
    }

    fun stopSession() {
        TetherForegroundService.stop(context)
        val gatewayIp = NetworkUtils.detectHotspotGatewayIp(context)
        _uiExtras.update {
            it.copy(
                detectedGatewayIp = gatewayIp,
                manualHostIpOverride = null,
            )
        }
    }

    fun setWifiSharingEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setWifiSharingEnabled(enabled)
            if (!enabled && runtimeState.value.activeMode == TetherMode.SHARING && runtimeState.value.activeTransport == TransportType.WIFI) {
                stopSession()
            }
        }
    }

    fun setTcpPort(port: Int) {
        viewModelScope.launch {
            prefsRepo.setTcpPort(port)
        }
    }

    fun setIntervalMillis(millis: Long) {
        val clamped = millis.coerceIn(
            TetherConfig.MIN_INTERVAL_MILLIS,
            TetherConfig.MAX_INTERVAL_MILLIS,
        )
        viewModelScope.launch {
            prefsRepo.setIntervalMillis(clamped)
            if (runtimeState.value.activeMode == TetherMode.SHARING) {
                TetherForegroundService.updateInterval(context, clamped)
            }
        }
    }

    fun setSmartIntervalEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setSmartIntervalEnabled(enabled)
            if (runtimeState.value.activeMode == TetherMode.SHARING) {
                TetherForegroundService.updateSmartInterval(context, enabled, config.value.smartSkipCount)
            }
        }
    }

    fun setSmartSkipCount(count: Int) {
        val clamped = count.coerceIn(
            TetherConfig.MIN_SMART_SKIP_COUNT,
            TetherConfig.MAX_SMART_SKIP_COUNT,
        )
        viewModelScope.launch {
            prefsRepo.setSmartSkipCount(clamped)
            if (runtimeState.value.activeMode == TetherMode.SHARING) {
                TetherForegroundService.updateSmartInterval(context, config.value.smartIntervalEnabled, clamped)
            }
        }
    }

    fun setTargetHostIp(ip: String) {
        val cleaned = ip.trim()
        _uiExtras.update { state ->
            val override = if (cleaned == state.detectedGatewayIp) null else ip
            state.copy(manualHostIpOverride = override)
        }
    }

    fun detectAndSetGatewayIp() {
        val gateway = NetworkUtils.detectHotspotGatewayIp(context)
        _uiExtras.update {
            it.copy(
                detectedGatewayIp = gateway,
                manualHostIpOverride = null,
            )
        }
    }

    fun selectBluetoothDevice(device: PairedDeviceInfo) {
        viewModelScope.launch {
            prefsRepo.setTargetBluetoothDevice(device.address, device.name)
        }
    }

    fun setShowNmeaMonitor(show: Boolean) {
        viewModelScope.launch {
            prefsRepo.setShowNmeaMonitor(show)
        }
    }

    fun clearLastAutoLaunchMode() {
        viewModelScope.launch {
            prefsRepo.clearLastMode()
            _uiExtras.update {
                it.copy(statusBannerMessage = "Auto-launch reset. App will open idle next time.")
            }
        }
    }

    fun dismissBanner() {
        _uiExtras.update { it.copy(statusBannerMessage = null) }
    }
}
