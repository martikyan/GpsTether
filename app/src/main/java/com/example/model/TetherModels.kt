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
    val targetHostIp: String = DEFAULT_HOST_IP,
    val targetBtAddress: String = "",
    val targetBtName: String = "",
    val showNmeaMonitor: Boolean = false,
) {
    companion object {
        const val DEFAULT_TCP_PORT = 10110
        const val DEFAULT_INTERVAL_MILLIS = 1000L
        const val MIN_INTERVAL_MILLIS = 100L
        const val MAX_INTERVAL_MILLIS = 3_600_000L
        const val DEFAULT_HOST_IP = "192.168.43.1"
        val INTERVAL_PRESETS_MS = listOf(250L, 500L, 1000L, 5000L)

        // Number of consecutive sends to skip when the position is unchanged. Zero disables skipping.
        const val UNCHANGED_LOCATION_SKIP_COUNT = 3

        fun formatIntervalSeconds(intervalMillis: Long): String {
            return if (intervalMillis % 1000L == 0L) {
                (intervalMillis / 1000L).toString()
            } else {
                String.format(java.util.Locale.US, "%.3f", intervalMillis / 1000.0)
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
    val recentNmeaLines: List<String> = emptyList(),
    val mockLocationStatus: MockLocationStatus = MockLocationStatus.NOT_SELECTED,
    val errorMessage: String? = null,
)
