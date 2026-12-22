package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.TetherPreferencesRepository
import com.example.location.IntervalLocationSource
import com.example.location.MockLocationInjector
import com.example.location.SmartIntervalFilter
import com.example.model.ConnectionState
import com.example.model.GpsFix
import com.example.model.MockLocationStatus
import com.example.model.TetherConfig
import com.example.model.TetherMode
import com.example.model.TransportType
import com.example.network.NetworkUtils
import com.example.nmea.NmeaCodec
import com.example.nmea.NmeaStreamAssembler
import com.example.transport.NmeaBluetoothClient
import com.example.transport.NmeaBluetoothServer
import com.example.transport.NmeaClientTransport
import com.example.transport.NmeaHostTransport
import com.example.transport.NmeaTcpClient
import com.example.transport.NmeaTcpServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale

class TetherForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var prefsRepo: TetherPreferencesRepository
    private lateinit var locationSource: IntervalLocationSource
    private lateinit var mockInjector: MockLocationInjector
    private val nmeaAssembler = NmeaStreamAssembler()
    private val smartFilter = SmartIntervalFilter()

    private var hostTransport: NmeaHostTransport? = null
    private var clientTransport: NmeaClientTransport? = null
    private var locationJob: Job? = null
    private var keepAliveJob: Job? = null
    private var lastNotificationUpdateMs = 0L

    private var currentMode: TetherMode = TetherMode.NONE
    private var currentTransport: TransportType = TransportType.WIFI

    override fun onCreate() {
        super.onCreate()
        prefsRepo = TetherPreferencesRepository(applicationContext)
        locationSource = IntervalLocationSource(applicationContext)
        mockInjector = MockLocationInjector(applicationContext)
        createNotificationChannelIfNeeded()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopAllSessions()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_UPDATE_INTERVAL -> {
                val newIntervalMs = intent.getLongExtra(EXTRA_INTERVAL_MILLIS, TetherConfig.DEFAULT_INTERVAL_MILLIS)
                if (currentMode == TetherMode.SHARING) {
                    TetherRuntimeRepository.update { it.copy(intervalMillis = newIntervalMs) }
                    restartLocationPolling(newIntervalMs)
                }
                return START_STICKY
            }
            ACTION_UPDATE_SMART_INTERVAL -> {
                val enabled = intent.getBooleanExtra(EXTRA_SMART_ENABLED, TetherConfig.DEFAULT_SMART_INTERVAL_ENABLED)
                val skipCount = intent.getIntExtra(EXTRA_SMART_SKIP_COUNT, TetherConfig.DEFAULT_SMART_SKIP_COUNT)
                smartFilter.configure(enabled, skipCount)
                return START_STICKY
            }
            ACTION_START -> {
                val modeName = intent.getStringExtra(EXTRA_MODE) ?: TetherMode.NONE.name
                val transportName = intent.getStringExtra(EXTRA_TRANSPORT) ?: TransportType.WIFI.name
                val mode = runCatching { TetherMode.valueOf(modeName) }.getOrDefault(TetherMode.NONE)
                val transport = runCatching { TransportType.valueOf(transportName) }.getOrDefault(TransportType.WIFI)
                val hostOverride = intent.getStringExtra(EXTRA_HOST_OVERRIDE)?.trim()?.takeIf { it.isNotBlank() }
                if (mode == TetherMode.NONE) {
                    stopAllSessions()
                    stopSelf()
                    return START_NOT_STICKY
                }
                startSession(mode, transport, hostOverride)
                return START_STICKY
            }
            else -> {
                // If restarted by the system with null intent while sticky, resume from DataStore config
                serviceScope.launch {
                    val config = prefsRepo.getCurrentConfig()
                    if (config.lastMode != TetherMode.NONE) {
                        startSession(config.lastMode, config.lastTransport)
                    } else {
                        stopSelf()
                    }
                }
                return START_STICKY
            }
        }
    }

    private fun startSession(
        mode: TetherMode,
        transport: TransportType,
        hostOverride: String? = null,
    ) {
        stopAllSessions(resetState = false)

        currentMode = mode
        currentTransport = transport

        val fgsType = computeForegroundServiceType(mode)
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildNotification(
                title = if (mode == TetherMode.SHARING) "GPS Sharing Active" else "GPS Receiving Active",
                text = "Starting ${transportLabel(transport)} session…",
            ),
            fgsType,
        )

        serviceScope.launch {
            val config = prefsRepo.getCurrentConfig()
            when (mode) {
                TetherMode.SHARING -> startSharing(transport, config)
                TetherMode.RECEIVING -> startReceiving(transport, config, hostOverride)
                TetherMode.NONE -> stopSelf()
            }
        }
    }

    private fun startSharing(transport: TransportType, config: TetherConfig) {
        if (!locationSource.hasLocationPermission()) {
            reportError("Location permission is required to share GPS.")
            return
        }

        val localIp = NetworkUtils.getLocalIpAddress()
        val intervalLabel = TetherConfig.formatIntervalSeconds(config.intervalMillis)
        smartFilter.configure(config.smartIntervalEnabled, config.smartSkipCount)
        smartFilter.reset()
        TetherRuntimeRepository.update {
            it.copy(
                activeMode = TetherMode.SHARING,
                activeTransport = transport,
                connectionState = ConnectionState.STARTING,
                localIpAddress = localIp,
                activePort = config.tcpPort,
                intervalMillis = config.intervalMillis,
                connectedClientsCount = 0,
                packetsTransferred = 0L,
                packetsSkipped = 0L,
                errorMessage = null,
            )
        }

        hostTransport = when (transport) {
            TransportType.WIFI -> NmeaTcpServer(
                port = config.tcpPort,
                scope = serviceScope,
                onListening = {
                    val refreshedIp = NetworkUtils.getLocalIpAddress()
                    TetherRuntimeRepository.update {
                        it.copy(
                            connectionState = ConnectionState.LISTENING,
                            localIpAddress = refreshedIp,
                            errorMessage = null,
                        )
                    }
                    updateNotificationNow(
                        "Sharing via Wi-Fi TCP",
                        "$refreshedIp:${config.tcpPort} • Every ${intervalLabel}s",
                    )
                },
                onClientCountChanged = { count ->
                    TetherRuntimeRepository.update {
                        it.copy(
                            connectedClientsCount = count,
                            connectionState = if (count > 0) ConnectionState.CONNECTED else ConnectionState.LISTENING,
                        )
                    }
                },
                onError = { msg -> reportError(msg) },
            )
            TransportType.BLUETOOTH -> NmeaBluetoothServer(
                context = applicationContext,
                scope = serviceScope,
                onListening = {
                    TetherRuntimeRepository.update {
                        it.copy(
                            connectionState = ConnectionState.LISTENING,
                            errorMessage = null,
                        )
                    }
                    updateNotificationNow(
                        "Sharing via Bluetooth SPP",
                        "Listening for paired clients • Every ${intervalLabel}s",
                    )
                },
                onClientCountChanged = { count ->
                    TetherRuntimeRepository.update {
                        it.copy(
                            connectedClientsCount = count,
                            connectionState = if (count > 0) ConnectionState.CONNECTED else ConnectionState.LISTENING,
                        )
                    }
                },
                onError = { msg -> reportError(msg) },
            )
        }

        hostTransport?.start()
        restartLocationPolling(config.intervalMillis)
    }

    private fun restartLocationPolling(intervalMillis: Long) {
        locationJob?.cancel()
        keepAliveJob?.cancel()
        val intervalLabel = TetherConfig.formatIntervalSeconds(intervalMillis)
        locationJob = serviceScope.launch {
            locationSource.locationUpdates(intervalMillis)
                .catch { throwable ->
                    reportError(throwable.message ?: "Unable to read GPS location")
                }
                .collect { fix ->
                    if (!smartFilter.onFixReceived(fix)) {
                        TetherRuntimeRepository.update { state ->
                            state.copy(
                                currentFix = fix,
                                packetsSkipped = state.packetsSkipped + 1,
                            )
                        }
                        return@collect
                    }
                    broadcastFix(fix, intervalLabel)
                }
        }

        val checkStepMs = intervalMillis.coerceIn(250L, 1_000L)
        keepAliveJob = serviceScope.launch {
            while (isActive) {
                delay(checkStepMs)
                val keepAliveFix = smartFilter.pollKeepAliveFix(intervalMillis)
                if (keepAliveFix != null) {
                    broadcastFix(keepAliveFix, intervalLabel)
                }
            }
        }
    }

    private fun broadcastFix(fix: GpsFix, intervalLabel: String) {
        val sentences = NmeaCodec.formatBundle(fix)
        hostTransport?.broadcastLines(sentences)
        TetherRuntimeRepository.update { state ->
            val refreshedIp = if (state.activeTransport == TransportType.WIFI && state.localIpAddress == "0.0.0.0") {
                NetworkUtils.getLocalIpAddress()
            } else {
                state.localIpAddress
            }
            state.copy(
                localIpAddress = refreshedIp,
                currentFix = fix,
                packetsTransferred = state.packetsTransferred + sentences.size,
                recentNmeaLines = (sentences.asReversed() + state.recentNmeaLines).take(30),
            )
        }
        maybeUpdateNotification(
            title = "Sharing GPS (${transportLabel(currentTransport)})",
            text = String.format(
                Locale.US,
                "%.5f, %.5f • %d client(s) • %ss",
                fix.latitude,
                fix.longitude,
                TetherRuntimeRepository.state.value.connectedClientsCount,
                intervalLabel,
            ),
        )
    }

    private fun startReceiving(
        transport: TransportType,
        config: TetherConfig,
        hostOverride: String? = null,
    ) {
        val mockStatus = mockInjector.checkMockLocationStatus()
        TetherRuntimeRepository.update {
            it.copy(
                activeMode = TetherMode.RECEIVING,
                activeTransport = transport,
                connectionState = ConnectionState.CONNECTING,
                activePort = config.tcpPort,
                packetsTransferred = 0L,
                mockLocationStatus = mockStatus,
                errorMessage = null,
            )
        }

        if (mockStatus != MockLocationStatus.READY) {
            reportError("Select GPS Tether as Mock Location App in Developer Options first.")
            return
        }

        val enableResult = mockInjector.enableMockProvider()
        if (enableResult.isFailure) {
            TetherRuntimeRepository.update { it.copy(mockLocationStatus = MockLocationStatus.NOT_SELECTED) }
            reportError("Mock location permission denied. Select GPS Tether in Developer Options.")
            return
        }

        val onLine: (String) -> Unit = { rawLine ->
            TetherRuntimeRepository.appendNmeaLine(rawLine)
            val parsedFix = nmeaAssembler.processSentence(rawLine)
            if (parsedFix != null) {
                val injectResult = mockInjector.injectLocation(parsedFix)
                if (injectResult.isSuccess) {
                    TetherRuntimeRepository.update { state ->
                        state.copy(
                            currentFix = parsedFix,
                            packetsTransferred = state.packetsTransferred + 1,
                            mockLocationStatus = MockLocationStatus.READY,
                        )
                    }
                    maybeUpdateNotification(
                        title = "Mock GPS Active (${transportLabel(transport)})",
                        text = String.format(Locale.US, "%.5f, %.5f", parsedFix.latitude, parsedFix.longitude),
                    )
                } else {
                    TetherRuntimeRepository.update { it.copy(mockLocationStatus = MockLocationStatus.NOT_SELECTED) }
                    reportError("Mock location access revoked in Developer Options.")
                }
            } else {
                TetherRuntimeRepository.update { state ->
                    state.copy(packetsTransferred = state.packetsTransferred + 1)
                }
            }
        }

        clientTransport = when (transport) {
            TransportType.WIFI -> NmeaTcpClient(
                hostProvider = {
                    hostOverride ?: NetworkUtils.detectHotspotGatewayIp(applicationContext)
                },
                port = config.tcpPort,
                scope = serviceScope,
                onConnecting = { endpoint ->
                    TetherRuntimeRepository.update {
                        it.copy(connectionState = ConnectionState.CONNECTING, remoteEndpointLabel = endpoint, errorMessage = null)
                    }
                },
                onConnected = { endpoint ->
                    TetherRuntimeRepository.update {
                        it.copy(connectionState = ConnectionState.CONNECTED, remoteEndpointLabel = endpoint, errorMessage = null)
                    }
                    updateNotificationNow("Receiving Mock GPS (Wi-Fi)", "Connected to $endpoint")
                },
                onReconnecting = { msg ->
                    TetherRuntimeRepository.update {
                        it.copy(connectionState = ConnectionState.RECONNECTING, errorMessage = msg)
                    }
                    maybeUpdateNotification("Reconnecting Mock GPS", msg)
                },
                onLineReceived = onLine,
                onFatalError = { msg -> reportError(msg) },
            )
            TransportType.BLUETOOTH -> NmeaBluetoothClient(
                context = applicationContext,
                address = config.targetBtAddress,
                deviceName = config.targetBtName,
                scope = serviceScope,
                onConnecting = {
                    TetherRuntimeRepository.update {
                        it.copy(
                            connectionState = ConnectionState.CONNECTING,
                            remoteEndpointLabel = config.targetBtName.ifBlank { config.targetBtAddress },
                            errorMessage = null,
                        )
                    }
                },
                onConnected = { endpoint ->
                    TetherRuntimeRepository.update {
                        it.copy(connectionState = ConnectionState.CONNECTED, remoteEndpointLabel = endpoint, errorMessage = null)
                    }
                    updateNotificationNow("Receiving Mock GPS (Bluetooth)", "Connected to $endpoint")
                },
                onReconnecting = { msg ->
                    TetherRuntimeRepository.update {
                        it.copy(connectionState = ConnectionState.RECONNECTING, errorMessage = msg)
                    }
                    maybeUpdateNotification("Reconnecting Bluetooth GPS", msg)
                },
                onLineReceived = onLine,
                onFatalError = { msg -> reportError(msg) },
            )
        }

        clientTransport?.start()
    }

    private fun reportError(message: String) {
        TetherRuntimeRepository.update {
            it.copy(
                connectionState = ConnectionState.ERROR,
                errorMessage = message,
            )
        }
        updateNotificationNow("GPS Tether Attention", message)
    }

    private fun stopAllSessions(resetState: Boolean = true) {
        locationJob?.cancel()
        locationJob = null
        keepAliveJob?.cancel()
        keepAliveJob = null
        hostTransport?.stop()
        hostTransport = null
        clientTransport?.stop()
        clientTransport = null
        mockInjector.disableMockProvider()
        currentMode = TetherMode.NONE
        if (resetState) {
            TetherRuntimeRepository.resetToIdle()
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        }
    }

    override fun onDestroy() {
        stopAllSessions(resetState = true)
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun computeForegroundServiceType(mode: TetherMode): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            when (mode) {
                TetherMode.SHARING -> {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION or
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
                }
                TetherMode.RECEIVING -> ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
                TetherMode.NONE -> 0
            }
        } else {
            0
        }
    }

    private fun createNotificationChannelIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.notif_channel_desc)
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun maybeUpdateNotification(title: String, text: String) {
        val now = System.currentTimeMillis()
        if (now - lastNotificationUpdateMs >= 2000L) {
            updateNotificationNow(title, text)
        }
    }

    private fun updateNotificationNow(title: String, text: String) {
        lastNotificationUpdateMs = System.currentTimeMillis()
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, buildNotification(title, text))
    }

    private fun buildNotification(title: String, text: String): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val stopIntent = Intent(this, TetherForegroundService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_gps_tether)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openPending)
            .addAction(0, getString(R.string.stop_session), stopPending)
            .build()
    }

    private fun transportLabel(transport: TransportType): String = when (transport) {
        TransportType.WIFI -> "Wi-Fi"
        TransportType.BLUETOOTH -> "Bluetooth"
    }

    companion object {
        private const val CHANNEL_ID = "gps_tether_channel"
        private const val NOTIFICATION_ID = 10110

        const val ACTION_START = "com.example.action.START_TETHER"
        const val ACTION_STOP = "com.example.action.STOP_TETHER"
        const val ACTION_UPDATE_INTERVAL = "com.example.action.UPDATE_INTERVAL"
        const val ACTION_UPDATE_SMART_INTERVAL = "com.example.action.UPDATE_SMART_INTERVAL"

        const val EXTRA_MODE = "extra_mode"
        const val EXTRA_TRANSPORT = "extra_transport"
        const val EXTRA_INTERVAL_MILLIS = "extra_interval_millis"
        const val EXTRA_SMART_ENABLED = "extra_smart_enabled"
        const val EXTRA_SMART_SKIP_COUNT = "extra_smart_skip_count"
        const val EXTRA_HOST_OVERRIDE = "extra_host_override"

        fun start(
            context: Context,
            mode: TetherMode,
            transport: TransportType,
            hostOverride: String? = null,
        ) {
            val intent = Intent(context, TetherForegroundService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_MODE, mode.name)
                putExtra(EXTRA_TRANSPORT, transport.name)
                val trimmedOverride = hostOverride?.trim()?.takeIf { it.isNotBlank() }
                if (trimmedOverride != null) {
                    putExtra(EXTRA_HOST_OVERRIDE, trimmedOverride)
                }
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, TetherForegroundService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }

        fun updateInterval(context: Context, intervalMillis: Long) {
            val intent = Intent(context, TetherForegroundService::class.java).apply {
                action = ACTION_UPDATE_INTERVAL
                putExtra(EXTRA_INTERVAL_MILLIS, intervalMillis)
            }
            context.startService(intent)
        }

        fun updateSmartInterval(context: Context, enabled: Boolean, skipCount: Int) {
            val intent = Intent(context, TetherForegroundService::class.java).apply {
                action = ACTION_UPDATE_SMART_INTERVAL
                putExtra(EXTRA_SMART_ENABLED, enabled)
                putExtra(EXTRA_SMART_SKIP_COUNT, skipCount)
            }
            context.startService(intent)
        }
    }
}
