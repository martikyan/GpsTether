package com.example.service

import com.example.model.GpsFix
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocationSendPolicyTest {
    private val fix = GpsFix(latitude = 40.0, longitude = 44.0, timestampMillis = 1000L)

    @Test
    fun `resends after the configured number of unchanged positions`() {
        val policy = LocationSendPolicy(3)

        assertTrue(policy.shouldSend(fix))
        assertFalse(policy.shouldSend(fix.copy(timestampMillis = 1100L)))
        assertFalse(policy.shouldSend(fix.copy(timestampMillis = 1200L)))
        assertFalse(policy.shouldSend(fix.copy(timestampMillis = 1300L)))
        assertTrue(policy.shouldSend(fix.copy(timestampMillis = 1400L)))
        assertFalse(policy.shouldSend(fix))
    }

    @Test
    fun `a new position sends immediately and resets the skip count`() {
        val policy = LocationSendPolicy(1)
        val movedFix = fix.copy(longitude = 44.1)

        assertTrue(policy.shouldSend(fix))
        assertFalse(policy.shouldSend(fix))
        assertTrue(policy.shouldSend(movedFix))
        assertFalse(policy.shouldSend(movedFix))
        assertTrue(policy.shouldSend(movedFix.copy(altitudeMeters = 10.0)))
    }

    @Test
    fun `zero skips sends every position`() {
        val policy = LocationSendPolicy(0)

        assertTrue(policy.shouldSend(fix))
        assertTrue(policy.shouldSend(fix))
    }
}
