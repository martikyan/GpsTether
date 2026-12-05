package com.example.config

/**
 * Central configuration defaults and preset arrays for GPS Tether.
 * Modify [INTERVAL_PRESETS_MS] or [SMART_SKIP_PRESETS] here to customize preset choices.
 */
object TetherDefaults {
    const val DEFAULT_TCP_PORT = 10110
    const val DEFAULT_HOST_IP = "192.168.43.1"

    // Broadcast intervals in milliseconds: 0.2s, 0.5s, 1s (default), 5s
    val INTERVAL_PRESETS_MS: List<Long> = listOf(200L, 500L, 1000L, 5000L)
    const val DEFAULT_INTERVAL_MILLIS = 1000L
    const val MIN_INTERVAL_MILLIS = 200L
    const val MAX_INTERVAL_MILLIS = 3_600_000L

    // Smart interval: skip sending up to X times if no location change is registered
    const val DEFAULT_SMART_INTERVAL_ENABLED = true
    const val DEFAULT_SMART_SKIP_COUNT = 3
    const val MIN_SMART_SKIP_COUNT = 1
    const val MAX_SMART_SKIP_COUNT = 60
    val SMART_SKIP_PRESETS: List<Int> = listOf(1, 2, 3, 5, 10)
    const val SMART_DISTANCE_THRESHOLD_METERS = 0.5
    // Stop sending timed keep-alives once the last real GPS fix is older than 60 seconds
    const val DEFAULT_STALE_FIX_CUTOFF_MS = 60_000L
}
