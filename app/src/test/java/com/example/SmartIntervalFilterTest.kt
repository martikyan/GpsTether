package com.example

import com.example.config.TetherDefaults
import com.example.location.SmartIntervalFilter
import com.example.model.GpsFix
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartIntervalFilterTest {

    @Test
    fun `default interval presets and default interval match specification`() {
        assertEquals(listOf(200L, 500L, 1000L, 5000L), TetherDefaults.INTERVAL_PRESETS_MS)
        assertEquals(1000L, TetherDefaults.DEFAULT_INTERVAL_MILLIS)
        assertEquals(3, TetherDefaults.DEFAULT_SMART_SKIP_COUNT)
    }

    @Test
    fun `unchanged location skips exactly X times then sends keepalive`() {
        val filter = SmartIntervalFilter(enabled = true, maxSkips = 3)
        val stationary = GpsFix(latitude = 37.4220, longitude = -122.0841)

        // First fix always sends
        assertTrue(filter.shouldSend(stationary))
        // Next 3 unchanged fixes are skipped
        assertFalse(filter.shouldSend(stationary))
        assertFalse(filter.shouldSend(stationary))
        assertFalse(filter.shouldSend(stationary))
        // 4th unchanged fix sends as keep-alive
        assertTrue(filter.shouldSend(stationary))
        // Resets counter and skips 3 again
        assertFalse(filter.shouldSend(stationary))
        assertFalse(filter.shouldSend(stationary))
        assertFalse(filter.shouldSend(stationary))
        assertTrue(filter.shouldSend(stationary))
    }

    @Test
    fun `location movement sends immediately and resets skip counter`() {
        val filter = SmartIntervalFilter(enabled = true, maxSkips = 3)
        val fix1 = GpsFix(latitude = 37.4220, longitude = -122.0841)
        val fix2 = GpsFix(latitude = 37.4225, longitude = -122.0841) // ~55m north

        assertTrue(filter.shouldSend(fix1))
        assertFalse(filter.shouldSend(fix1))
        assertFalse(filter.shouldSend(fix1))

        // Movement sends immediately
        assertTrue(filter.shouldSend(fix2))
        // New position skips 3 times again
        assertFalse(filter.shouldSend(fix2))
        assertFalse(filter.shouldSend(fix2))
        assertFalse(filter.shouldSend(fix2))
        assertTrue(filter.shouldSend(fix2))
    }

    @Test
    fun `disabled smart interval always sends`() {
        val filter = SmartIntervalFilter(enabled = false, maxSkips = 3)
        val stationary = GpsFix(latitude = 37.4220, longitude = -122.0841)

        repeat(6) {
            assertTrue(filter.shouldSend(stationary))
        }
    }
}
