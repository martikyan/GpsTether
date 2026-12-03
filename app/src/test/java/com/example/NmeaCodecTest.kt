package com.example

import com.example.model.GpsFix
import com.example.nmea.NmeaCodec
import com.example.nmea.NmeaStreamAssembler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NmeaCodecTest {

    @Test
    fun `format and parse round-trip preserves coordinates and telemetry`() {
        val input = GpsFix(
            latitude = 37.4219983,
            longitude = -122.0840000,
            altitudeMeters = 42.5,
            speedMetersPerSec = 10.0f,
            bearingDegrees = 135.5f,
            accuracyMeters = 5.0f,
            satellitesUsed = 11,
            timestampMillis = 1_700_000_000_000L,
        )

        val bundle = NmeaCodec.formatBundle(input)
        assertEquals(3, bundle.size)
        assertTrue(bundle.all { NmeaCodec.verifyChecksum(it) })

        val assembler = NmeaStreamAssembler()
        var parsed: GpsFix? = null
        for (line in bundle) {
            val result = assembler.processSentence(line)
            if (result != null) {
                parsed = result
            }
        }

        assertNotNull(parsed)
        assertEquals(input.latitude, parsed!!.latitude, 0.0001)
        assertEquals(input.longitude, parsed.longitude, 0.0001)
        assertEquals(input.altitudeMeters, parsed.altitudeMeters, 0.2)
        assertEquals(input.speedMetersPerSec, parsed.speedMetersPerSec, 0.1f)
        assertEquals(input.bearingDegrees, parsed.bearingDegrees, 0.2f)
        assertEquals(11, parsed.satellitesUsed)
    }

    @Test
    fun `invalid checksum sentence is rejected`() {
        val invalid = "\$GPGGA,123519,4807.038,N,01131.000,E,1,08,0.9,545.4,M,46.9,M,,*00"
        assertFalse(NmeaCodec.verifyChecksum(invalid))
        val assembler = NmeaStreamAssembler()
        assertNull(assembler.processSentence(invalid))
    }
}
