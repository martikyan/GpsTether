package com.example.location

import com.example.config.TetherDefaults
import com.example.model.GpsFix
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Filters outgoing GPS fixes when no meaningful location change has occurred,
 * skipping up to [maxSkips] consecutive unchanged updates before allowing a
 * periodic keep-alive send.
 */
class SmartIntervalFilter(
    enabled: Boolean = TetherDefaults.DEFAULT_SMART_INTERVAL_ENABLED,
    maxSkips: Int = TetherDefaults.DEFAULT_SMART_SKIP_COUNT,
    private val distanceThresholdMeters: Double = TetherDefaults.SMART_DISTANCE_THRESHOLD_METERS,
) {
    @Volatile
    var isEnabled: Boolean = enabled
        private set

    @Volatile
    var maxSkips: Int = maxSkips.coerceIn(
        TetherDefaults.MIN_SMART_SKIP_COUNT,
        TetherDefaults.MAX_SMART_SKIP_COUNT,
    )
        private set

    private var lastSentFix: GpsFix? = null
    private var consecutiveSkips: Int = 0

    @Synchronized
    fun configure(enabled: Boolean, maxSkips: Int) {
        this.isEnabled = enabled
        this.maxSkips = maxSkips.coerceIn(
            TetherDefaults.MIN_SMART_SKIP_COUNT,
            TetherDefaults.MAX_SMART_SKIP_COUNT,
        )
        if (!enabled) {
            consecutiveSkips = 0
        }
    }

    @Synchronized
    fun reset() {
        lastSentFix = null
        consecutiveSkips = 0
    }

    /**
     * Returns true if [fix] should be transmitted, or false if it should be skipped.
     */
    @Synchronized
    fun shouldSend(fix: GpsFix): Boolean {
        if (!isEnabled) {
            lastSentFix = fix
            consecutiveSkips = 0
            return true
        }

        val previous = lastSentFix
        if (previous == null) {
            lastSentFix = fix
            consecutiveSkips = 0
            return true
        }

        val moved = !isSameLocation(previous, fix)
        return if (moved || consecutiveSkips >= maxSkips) {
            lastSentFix = fix
            consecutiveSkips = 0
            true
        } else {
            consecutiveSkips++
            false
        }
    }

    private fun isSameLocation(a: GpsFix, b: GpsFix): Boolean {
        val distanceMeters = haversineMeters(a.latitude, a.longitude, b.latitude, b.longitude)
        return distanceMeters < distanceThresholdMeters
    }

    companion object {
        private const val EARTH_RADIUS_METERS = 6_371_000.0

        fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
            if (lat1 == lat2 && lon1 == lon2) return 0.0
            val dLat = Math.toRadians(lat2 - lat1)
            val dLon = Math.toRadians(lon2 - lon1)
            val rLat1 = Math.toRadians(lat1)
            val rLat2 = Math.toRadians(lat2)

            val sinLat = sin(dLat / 2.0)
            val sinLon = sin(dLon / 2.0)
            val a = sinLat * sinLat + cos(rLat1) * cos(rLat2) * sinLon * sinLon
            val c = 2.0 * atan2(sqrt(a), sqrt((1.0 - a).coerceAtLeast(0.0)))
            return EARTH_RADIUS_METERS * c
        }
    }
}
