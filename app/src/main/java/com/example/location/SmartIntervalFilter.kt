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
 * keep-alive send. Also provides timed keep-alive evaluation to handle gaps
 * in Android location callbacks while stopping once the last real fix is stale.
 */
class SmartIntervalFilter(
    enabled: Boolean = TetherDefaults.DEFAULT_SMART_INTERVAL_ENABLED,
    maxSkips: Int = TetherDefaults.DEFAULT_SMART_SKIP_COUNT,
    private val distanceThresholdMeters: Double = TetherDefaults.SMART_DISTANCE_THRESHOLD_METERS,
    private val maxFixAgeMs: Long = TetherDefaults.DEFAULT_STALE_FIX_CUTOFF_MS,
    private val clockMs: () -> Long = { System.nanoTime() / 1_000_000L },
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
    private var latestObservedFix: GpsFix? = null
    private var consecutiveSkips: Int = 0
    private var lastFixObservedAtMs: Long = 0L
    private var lastSentAtMs: Long = 0L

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
        latestObservedFix = null
        consecutiveSkips = 0
        lastFixObservedAtMs = 0L
        lastSentAtMs = 0L
    }

    /**
     * Convenience entry point using the filter's monotonic clock.
     */
    fun shouldSend(fix: GpsFix): Boolean = onFixReceived(fix, clockMs())

    /**
     * Records a real location callback at [nowMs] and returns true if [fix] should be transmitted,
     * or false if it should be skipped by Smart Interval.
     */
    @Synchronized
    fun onFixReceived(fix: GpsFix, nowMs: Long = clockMs()): Boolean {
        val previousObservedAtMs = lastFixObservedAtMs
        latestObservedFix = fix
        lastFixObservedAtMs = nowMs

        if (!isEnabled) {
            lastSentFix = fix
            lastSentAtMs = nowMs
            consecutiveSkips = 0
            return true
        }

        val previous = lastSentFix
        if (previous == null) {
            lastSentFix = fix
            lastSentAtMs = nowMs
            consecutiveSkips = 0
            return true
        }

        val wasStale = nowMs - previousObservedAtMs > maxFixAgeMs
        val moved = !isSameLocation(previous, fix)
        return if (moved || wasStale || consecutiveSkips >= maxSkips) {
            lastSentFix = fix
            lastSentAtMs = nowMs
            consecutiveSkips = 0
            true
        } else {
            consecutiveSkips++
            false
        }
    }

    /**
     * Evaluates whether a timed keep-alive fix should be sent when Android location callbacks
     * stall. Returns a refreshed [GpsFix] if a send is due and the last observed fix is still
     * within [maxFixAgeMs], or null if no keep-alive should be sent.
     */
    @Synchronized
    fun pollKeepAliveFix(
        intervalMillis: Long,
        nowMs: Long = clockMs(),
        wallNowMs: Long = System.currentTimeMillis(),
    ): GpsFix? {
        val latest = latestObservedFix ?: return null
        if (lastSentFix == null) return null

        // Stop broadcasting if no fresh real GPS fix has been received within maxFixAgeMs
        if (nowMs - lastFixObservedAtMs > maxFixAgeMs) {
            return null
        }

        val keepAlivePeriodMs = if (isEnabled) {
            intervalMillis.coerceAtLeast(TetherDefaults.MIN_INTERVAL_MILLIS) * (maxSkips + 1L)
        } else {
            maxOf(intervalMillis.coerceAtLeast(TetherDefaults.MIN_INTERVAL_MILLIS) * 2L, 1_500L)
        }

        if (nowMs - lastSentAtMs < keepAlivePeriodMs) {
            return null
        }

        lastSentFix = latest
        lastSentAtMs = nowMs
        consecutiveSkips = 0
        return latest.copy(timestampMillis = wallNowMs)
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
