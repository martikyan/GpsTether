package com.example

import com.example.config.TetherDefaults
import com.example.location.SmartIntervalFilter
import com.example.model.GpsFix
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartIntervalFilterTest {

    @Test
    fun `default interval presets and default interval match specification`() {
        assertEquals(listOf(200L, 500L, 1000L, 5000L), TetherDefaults.INTERVAL_PRESETS_MS)
        assertEquals(1000L, TetherDefaults.DEFAULT_INTERVAL_MILLIS)
        assertEquals(3, TetherDefaults.DEFAULT_SMART_SKIP_COUNT)
        assertEquals(60_000L, TetherDefaults.DEFAULT_STALE_FIX_CUTOFF_MS)
    }

    @Test
    fun `unchanged location skips exactly X times then sends keepalive`() {
        val filter = SmartIntervalFilter(enabled = true, maxSkips = 3)
        val stationary = GpsFix(latitude = 37.4220, longitude = -122.0841)

        // First fix always sends
        assertTrue(filter.onFixReceived(stationary, nowMs = 1_000L))
        // Next 3 unchanged fixes are skipped
        assertFalse(filter.onFixReceived(stationary, nowMs = 2_000L))
        assertFalse(filter.onFixReceived(stationary, nowMs = 3_000L))
        assertFalse(filter.onFixReceived(stationary, nowMs = 4_000L))
        // 4th unchanged fix sends as keep-alive
        assertTrue(filter.onFixReceived(stationary, nowMs = 5_000L))
        // Resets counter and skips 3 again
        assertFalse(filter.onFixReceived(stationary, nowMs = 6_000L))
        assertFalse(filter.onFixReceived(stationary, nowMs = 7_000L))
        assertFalse(filter.onFixReceived(stationary, nowMs = 8_000L))
        assertTrue(filter.onFixReceived(stationary, nowMs = 9_000L))
    }

    @Test
    fun `location movement sends immediately and resets skip counter`() {
        val filter = SmartIntervalFilter(enabled = true, maxSkips = 3)
        val fix1 = GpsFix(latitude = 37.4220, longitude = -122.0841)
        val fix2 = GpsFix(latitude = 37.4225, longitude = -122.0841) // ~55m north

        assertTrue(filter.onFixReceived(fix1, nowMs = 1_000L))
        assertFalse(filter.onFixReceived(fix1, nowMs = 2_000L))
        assertFalse(filter.onFixReceived(fix1, nowMs = 3_000L))

        // Movement sends immediately
        assertTrue(filter.onFixReceived(fix2, nowMs = 4_000L))
        // New position skips 3 times again
        assertFalse(filter.onFixReceived(fix2, nowMs = 5_000L))
        assertFalse(filter.onFixReceived(fix2, nowMs = 6_000L))
        assertFalse(filter.onFixReceived(fix2, nowMs = 7_000L))
        assertTrue(filter.onFixReceived(fix2, nowMs = 8_000L))
    }

    @Test
    fun `disabled smart interval always sends on callback`() {
        val filter = SmartIntervalFilter(enabled = false, maxSkips = 3)
        val stationary = GpsFix(latitude = 37.4220, longitude = -122.0841)

        repeat(6) { idx ->
            assertTrue(filter.onFixReceived(stationary, nowMs = (idx + 1) * 1_000L))
        }
    }

    @Test
    fun `timed keepalive fills callback gaps and stops once fix is stale`() {
        val filter = SmartIntervalFilter(
            enabled = true,
            maxSkips = 3,
            maxFixAgeMs = 10_000L,
        )
        val fix = GpsFix(latitude = 37.4220, longitude = -122.0841, timestampMillis = 100L)

        // Real callback arrives at t = 0
        assertTrue(filter.onFixReceived(fix, nowMs = 0L))

        // Before keepAlivePeriod (1000ms * (3 + 1) = 4000ms), no keepalive is emitted
        assertNull(filter.pollKeepAliveFix(intervalMillis = 1_000L, nowMs = 3_500L, wallNowMs = 5_000L))

        // At t = 4000ms, Android callbacks stalled; keepalive emits refreshed timestamp
        val keepAlive1 = filter.pollKeepAliveFix(intervalMillis = 1_000L, nowMs = 4_000L, wallNowMs = 6_000L)
        assertNotNull(keepAlive1)
        assertEquals(6_000L, keepAlive1!!.timestampMillis)

        // At t = 8000ms (within 10s maxFixAgeMs), second keepalive fires
        val keepAlive2 = filter.pollKeepAliveFix(intervalMillis = 1_000L, nowMs = 8_000L, wallNowMs = 10_000L)
        assertNotNull(keepAlive2)
        assertEquals(10_000L, keepAlive2!!.timestampMillis)

        // At t = 12000ms (> 10s since last real callback at t = 0), staleness cutoff stops sending
        assertNull(filter.pollKeepAliveFix(intervalMillis = 1_000L, nowMs = 12_000L, wallNowMs = 14_000L))

        // Once a fresh real callback arrives at t = 15000ms, keepalive resumes normally
        assertTrue(filter.onFixReceived(fix, nowMs = 15_000L))
        val keepAliveAfterRecovery = filter.pollKeepAliveFix(intervalMillis = 1_000L, nowMs = 19_000L, wallNowMs = 21_000L)
        assertNotNull(keepAliveAfterRecovery)
    }

    @Test
    fun `disabled smart interval still prevents callback gap timeout up to staleness cutoff`() {
        val filter = SmartIntervalFilter(
            enabled = false,
            maxSkips = 3,
            maxFixAgeMs = 10_000L,
        )
        val fix = GpsFix(latitude = 37.4220, longitude = -122.0841)

        assertTrue(filter.onFixReceived(fix, nowMs = 0L))
        // Normal callback gap threshold is max(interval * 2, 1500ms) = 2000ms for 1000ms interval
        assertNull(filter.pollKeepAliveFix(intervalMillis = 1_000L, nowMs = 1_500L, wallNowMs = 1_500L))
        assertNotNull(filter.pollKeepAliveFix(intervalMillis = 1_000L, nowMs = 2_000L, wallNowMs = 2_000L))
        // Past 10s staleness cutoff, keepalive stops
        assertNull(filter.pollKeepAliveFix(intervalMillis = 1_000L, nowMs = 11_000L, wallNowMs = 11_000L))
    }
}
