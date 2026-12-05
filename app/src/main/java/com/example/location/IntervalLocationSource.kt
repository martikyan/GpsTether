package com.example.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.example.config.TetherDefaults
import com.example.model.GpsFix
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/**
 * Interval-aligned GPS location source without holding persistent CPU wakelocks.
 * Uses FusedLocationProviderClient when Google Play Services is available, with
 * automatic fallback to Android's LocationManager on API 23+ devices.
 */
class IntervalLocationSource(private val context: Context) {

    fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    fun hasBackgroundLocationPermission(): Boolean {
        if (!hasLocationPermission()) return false
        return if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_BACKGROUND_LOCATION,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun isLocationEnabled(): Boolean {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return false
        return LocationManagerCompat.isLocationEnabled(lm)
    }

    @SuppressLint("MissingPermission")
    fun locationUpdates(intervalMillis: Long): Flow<GpsFix> = callbackFlow {
        if (!hasLocationPermission()) {
            close(SecurityException("Location permission not granted"))
            return@callbackFlow
        }

        val intervalMs = intervalMillis.coerceAtLeast(TetherDefaults.MIN_INTERVAL_MILLIS)
        val useFused = isGooglePlayServicesAvailable()

        if (useFused) {
            val fusedClient = LocationServices.getFusedLocationProviderClient(context)
            val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, intervalMs)
                .setMinUpdateIntervalMillis(intervalMs)
                .setMaxUpdateDelayMillis(intervalMs)
                .setWaitForAccurateLocation(false)
                .build()

            val callback = object : LocationCallback() {
                override fun onLocationResult(result: LocationResult) {
                    result.lastLocation?.let { loc ->
                        trySend(loc.toGpsFix())
                    }
                }
            }

            fusedClient.lastLocation.addOnSuccessListener { lastLoc ->
                if (lastLoc != null) {
                    trySend(lastLoc.toGpsFix())
                }
            }

            fusedClient.requestLocationUpdates(request, callback, Looper.getMainLooper())
            awaitClose {
                fusedClient.removeLocationUpdates(callback)
            }
        } else {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    trySend(location.toGpsFix())
                }

                @Deprecated("Deprecated in API 29")
                override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
                override fun onProviderEnabled(provider: String) {}
                override fun onProviderDisabled(provider: String) {}
            }

            val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
                .filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }

            for (provider in providers) {
                runCatching {
                    lm.getLastKnownLocation(provider)?.let { trySend(it.toGpsFix()) }
                    lm.requestLocationUpdates(provider, intervalMs, 0f, listener, Looper.getMainLooper())
                }
            }

            awaitClose {
                runCatching { lm.removeUpdates(listener) }
            }
        }
    }

    private fun isGooglePlayServicesAvailable(): Boolean {
        return runCatching {
            GoogleApiAvailability.getInstance()
                .isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS
        }.getOrDefault(false)
    }

    private fun Location.toGpsFix(): GpsFix {
        val sats = extras?.getInt("satellites", 8)?.takeIf { it > 0 } ?: 8
        return GpsFix(
            latitude = latitude,
            longitude = longitude,
            altitudeMeters = if (hasAltitude()) altitude else 0.0,
            speedMetersPerSec = if (hasSpeed()) speed else 0f,
            bearingDegrees = if (hasBearing()) bearing else 0f,
            accuracyMeters = if (hasAccuracy()) accuracy else 5f,
            satellitesUsed = sats,
            timestampMillis = if (time > 0L) time else System.currentTimeMillis(),
            provider = provider ?: "gps",
        )
    }
}
