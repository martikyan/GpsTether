package com.example.model

enum class TetherMode {
    NONE,
    SHARING,
    RECEIVING,
}

enum class TransportType {
    WIFI,
    BLUETOOTH,
}

enum class ConnectionState {
    IDLE,
    STARTING,
    LISTENING,
    CONNECTING,
    CONNECTED,
    RECONNECTING,
    ERROR,
}

enum class MockLocationStatus {
    READY,
    NOT_SELECTED,
    UNAVAILABLE,
}

data class GpsFix(
    val latitude: Double,
    val longitude: Double,
    val altitudeMeters: Double = 0.0,
    val speedMetersPerSec: Float = 0f,
    val bearingDegrees: Float = 0f,
    val accuracyMeters: Float = 5f,
    val satellitesUsed: Int = 8,
    val timestampMillis: Long = System.currentTimeMillis(),
    val provider: String = "gps",
)

data class PairedDeviceInfo(
    val name: String,
    val address: String,
)

data class TetherConfig(
    val lastMode: TetherMode = TetherMode.NONE,
    val lastTransport: TransportType = TransportType.WIFI,
    val wifiSharingEnabled: Boolean = true,
    val tcpPort: Int = DEFAULT_TCP_PORT,
    val intervalMillis: Long = DEFAULT_INTERVAL_MILLIS,
    val smartIntervalEnabled: Boolean = DEFAULT_SMART_INTERVAL_ENABLED,
    val smartSkipCount: Int = DEFAULT_SMART_SKIP_COUNT,
    val targetHostIp: String = DEFAULT_HOST_IP,
    val targetBtAddress: String = "",
    val targetBtName: String = "",
    val showNmeaMonitor: Boolean = false,
) {
    companion object {
        const val DEFAULT_TCP_PORT = com.example.config.TetherDefaults.DEFAULT_TCP_PORT
        const val DEFAULT_INTERVAL_MILLIS = com.example.config.TetherDefaults.DEFAULT_INTERVAL_MILLIS
        const val MIN_INTERVAL_MILLIS = com.example.config.TetherDefaults.MIN_INTERVAL_MILLIS
        const val MAX_INTERVAL_MILLIS = com.example.config.TetherDefaults.MAX_INTERVAL_MILLIS
        const val DEFAULT_HOST_IP = com.example.config.TetherDefaults.DEFAULT_HOST_IP
        const val DEFAULT_SMART_INTERVAL_ENABLED = com.example.config.TetherDefaults.DEFAULT_SMART_INTERVAL_ENABLED
        const val DEFAULT_SMART_SKIP_COUNT = com.example.config.TetherDefaults.DEFAULT_SMART_SKIP_COUNT
        const val MIN_SMART_SKIP_COUNT = com.example.config.TetherDefaults.MIN_SMART_SKIP_COUNT
        const val MAX_SMART_SKIP_COUNT = com.example.config.TetherDefaults.MAX_SMART_SKIP_COUNT
        val INTERVAL_PRESETS_MS = com.example.config.TetherDefaults.INTERVAL_PRESETS_MS
        val SMART_SKIP_PRESETS = com.example.config.TetherDefaults.SMART_SKIP_PRESETS

        fun formatIntervalSeconds(intervalMillis: Long): String {
            return if (intervalMillis % 1000L == 0L) {
                (intervalMillis / 1000L).toString()
            } else {
                String.format(java.util.Locale.US, "%.2f", intervalMillis / 1000.0)
                    .trimEnd('0')
                    .trimEnd('.')
            }
        }
    }
}

data class TetherRuntimeState(
    val activeMode: TetherMode = TetherMode.NONE,
    val activeTransport: TransportType = TransportType.WIFI,
    val connectionState: ConnectionState = ConnectionState.IDLE,
    val localIpAddress: String = "0.0.0.0",
    val activePort: Int = TetherConfig.DEFAULT_TCP_PORT,
    val intervalMillis: Long = TetherConfig.DEFAULT_INTERVAL_MILLIS,
    val connectedClientsCount: Int = 0,
    val remoteEndpointLabel: String = "",
    val currentFix: GpsFix? = null,
    val packetsTransferred: Long = 0L,
    val packetsSkipped: Long = 0L,
    val recentNmeaLines: List<String> = emptyList(),
    val mockLocationStatus: MockLocationStatus = MockLocationStatus.NOT_SELECTED,
    val errorMessage: String? = null,
)
