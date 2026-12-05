package com.example.service

import com.example.model.GpsFix

internal class LocationSendPolicy(private val unchangedSkipCount: Int) {
    private var lastSentFix: GpsFix? = null
    private var skippedCount = 0

    fun shouldSend(fix: GpsFix): Boolean {
        val previous = lastSentFix
        val unchanged = previous != null &&
            previous.latitude == fix.latitude &&
            previous.longitude == fix.longitude &&
            previous.altitudeMeters == fix.altitudeMeters

        if (unchanged && skippedCount < unchangedSkipCount) {
            skippedCount++
            return false
        }

        lastSentFix = fix
        skippedCount = 0
        return true
    }
}
