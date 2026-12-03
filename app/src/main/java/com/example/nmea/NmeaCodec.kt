package com.example.nmea

import com.example.model.GpsFix
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.floor

object NmeaCodec {

    private const val KNOTS_PER_MPS = 1.9438444924406
    private const val KMH_PER_MPS = 3.6

    fun computeChecksum(bodyWithoutDollarOrStar: String): String {
        var xor = 0
        for (ch in bodyWithoutDollarOrStar) {
            xor = xor xor ch.code
        }
        return "%02X".format(Locale.US, xor and 0xFF)
    }

    fun verifyChecksum(sentence: String): Boolean {
        val trimmed = sentence.trim()
        if (!trimmed.startsWith("$")) return false
        val starIdx = trimmed.indexOf('*')
        if (starIdx <= 1 || starIdx + 3 > trimmed.length) return false
        val body = trimmed.substring(1, starIdx)
        val expected = trimmed.substring(starIdx + 1, starIdx + 3).uppercase(Locale.US)
        return computeChecksum(body) == expected
    }

    fun formatBundle(fix: GpsFix): List<String> {
        return listOf(
            formatGga(fix),
            formatRmc(fix),
            formatVtg(fix),
        )
    }

    fun formatGga(fix: GpsFix): String {
        val utcTime = formatUtcTime(fix.timestampMillis)
        val (latStr, latHemi) = formatLatitude(fix.latitude)
        val (lonStr, lonHemi) = formatLongitude(fix.longitude)
        val sats = fix.satellitesUsed.coerceIn(0, 99)
        val hdop = (fix.accuracyMeters / 5f).coerceIn(0.5f, 50f)
        val alt = String.format(Locale.US, "%.1f", fix.altitudeMeters)
        val body = String.format(
            Locale.US,
            "GPGGA,%s,%s,%s,%s,%s,1,%02d,%.1f,%s,M,0.0,M,,",
            utcTime,
            latStr,
            latHemi,
            lonStr,
            lonHemi,
            sats,
            hdop,
            alt,
        )
        return "$$body*${computeChecksum(body)}"
    }

    fun formatRmc(fix: GpsFix): String {
        val utcTime = formatUtcTime(fix.timestampMillis)
        val utcDate = formatUtcDate(fix.timestampMillis)
        val (latStr, latHemi) = formatLatitude(fix.latitude)
        val (lonStr, lonHemi) = formatLongitude(fix.longitude)
        val speedKnots = String.format(Locale.US, "%.2f", fix.speedMetersPerSec * KNOTS_PER_MPS)
        val bearing = String.format(Locale.US, "%.1f", normalizeDegrees(fix.bearingDegrees))
        val body = String.format(
            Locale.US,
            "GPRMC,%s,A,%s,%s,%s,%s,%s,%s,%s,,,A",
            utcTime,
            latStr,
            latHemi,
            lonStr,
            lonHemi,
            speedKnots,
            bearing,
            utcDate,
        )
        return "$$body*${computeChecksum(body)}"
    }

    fun formatVtg(fix: GpsFix): String {
        val bearing = String.format(Locale.US, "%.1f", normalizeDegrees(fix.bearingDegrees))
        val knots = String.format(Locale.US, "%.2f", fix.speedMetersPerSec * KNOTS_PER_MPS)
        val kmh = String.format(Locale.US, "%.2f", fix.speedMetersPerSec * KMH_PER_MPS)
        val body = String.format(
            Locale.US,
            "GPVTG,%s,T,,M,%s,N,%s,K,A",
            bearing,
            knots,
            kmh,
        )
        return "$$body*${computeChecksum(body)}"
    }

    private fun formatLatitude(lat: Double): Pair<String, String> {
        val hemi = if (lat >= 0.0) "N" else "S"
        val absLat = abs(lat)
        val degrees = floor(absLat).toInt()
        val minutes = (absLat - degrees) * 60.0
        val formatted = String.format(Locale.US, "%02d%07.4f", degrees, minutes)
        return formatted to hemi
    }

    private fun formatLongitude(lon: Double): Pair<String, String> {
        val hemi = if (lon >= 0.0) "E" else "W"
        val absLon = abs(lon)
        val degrees = floor(absLon).toInt()
        val minutes = (absLon - degrees) * 60.0
        val formatted = String.format(Locale.US, "%03d%07.4f", degrees, minutes)
        return formatted to hemi
    }

    private fun formatUtcTime(millis: Long): String {
        val fmt = SimpleDateFormat("HHmmss.SS", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return fmt.format(Date(millis))
    }

    private fun formatUtcDate(millis: Long): String {
        val fmt = SimpleDateFormat("ddMMyy", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return fmt.format(Date(millis))
    }

    private fun normalizeDegrees(deg: Float): Float {
        var d = deg % 360f
        if (d < 0f) d += 360f
        return d
    }

    fun parseCoordinate(raw: String, hemisphere: String): Double? {
        if (raw.isBlank() || hemisphere.isBlank()) return null
        val dotIdx = raw.indexOf('.')
        val degDigits = if (dotIdx >= 4) dotIdx - 2 else return null
        val degrees = raw.substring(0, degDigits).toDoubleOrNull() ?: return null
        val minutes = raw.substring(degDigits).toDoubleOrNull() ?: return null
        val decimal = degrees + (minutes / 60.0)
        return when (hemisphere.uppercase(Locale.US)) {
            "S", "W" -> -decimal
            "N", "E" -> decimal
            else -> null
        }
    }
}

/**
 * Accumulates incoming NMEA 0183 sentences (GGA, RMC, VTG) and emits merged [GpsFix] updates.
 */
class NmeaStreamAssembler {
    private var lastAltitudeMeters: Double = 0.0
    private var lastSpeedMps: Float = 0f
    private var lastBearingDeg: Float = 0f
    private var lastAccuracyMeters: Float = 5f
    private var lastSatellites: Int = 8

    fun processSentence(rawLine: String): GpsFix? {
        val line = rawLine.trim()
        if (!NmeaCodec.verifyChecksum(line)) return null

        val starIdx = line.indexOf('*')
        val fields = line.substring(1, starIdx).split(',')
        if (fields.isEmpty() || fields[0].length < 5) return null

        val sentenceType = fields[0].substring(2).uppercase(Locale.US)
        return when (sentenceType) {
            "GGA" -> parseGga(fields)
            "RMC" -> parseRmc(fields)
            "VTG" -> {
                parseVtg(fields)
                null
            }
            else -> null
        }
    }

    private fun parseGga(fields: List<String>): GpsFix? {
        if (fields.size < 10) return null
        val fixQuality = fields[6].toIntOrNull() ?: 0
        if (fixQuality <= 0) return null

        val lat = NmeaCodec.parseCoordinate(fields[2], fields[3]) ?: return null
        val lon = NmeaCodec.parseCoordinate(fields[4], fields[5]) ?: return null
        val sats = fields[7].toIntOrNull() ?: lastSatellites
        val hdop = fields[8].toFloatOrNull() ?: 1.0f
        val alt = fields[9].toDoubleOrNull() ?: lastAltitudeMeters

        lastSatellites = sats
        lastAccuracyMeters = (hdop * 5f).coerceIn(1f, 200f)
        lastAltitudeMeters = alt

        return GpsFix(
            latitude = lat,
            longitude = lon,
            altitudeMeters = lastAltitudeMeters,
            speedMetersPerSec = lastSpeedMps,
            bearingDegrees = lastBearingDeg,
            accuracyMeters = lastAccuracyMeters,
            satellitesUsed = lastSatellites,
            timestampMillis = System.currentTimeMillis(),
        )
    }

    private fun parseRmc(fields: List<String>): GpsFix? {
        if (fields.size < 9) return null
        if (!fields[2].equals("A", ignoreCase = true)) return null

        val lat = NmeaCodec.parseCoordinate(fields[3], fields[4]) ?: return null
        val lon = NmeaCodec.parseCoordinate(fields[5], fields[6]) ?: return null
        val speedKnots = fields[7].toFloatOrNull()
        if (speedKnots != null) {
            lastSpeedMps = speedKnots / 1.9438445f
        }
        val bearing = fields[8].toFloatOrNull()
        if (bearing != null) {
            lastBearingDeg = bearing
        }

        return GpsFix(
            latitude = lat,
            longitude = lon,
            altitudeMeters = lastAltitudeMeters,
            speedMetersPerSec = lastSpeedMps,
            bearingDegrees = lastBearingDeg,
            accuracyMeters = lastAccuracyMeters,
            satellitesUsed = lastSatellites,
            timestampMillis = System.currentTimeMillis(),
        )
    }

    private fun parseVtg(fields: List<String>) {
        if (fields.size < 8) return
        fields[1].toFloatOrNull()?.let { lastBearingDeg = it }
        val kmh = fields[7].toFloatOrNull()
        if (kmh != null) {
            lastSpeedMps = kmh / 3.6f
        } else {
            fields[5].toFloatOrNull()?.let { knots ->
                lastSpeedMps = knots / 1.9438445f
            }
        }
    }
}
