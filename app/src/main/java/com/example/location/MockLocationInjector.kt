package com.example.location

import android.app.AppOpsManager
import android.content.Context
import android.location.Criteria
import android.location.Location
import android.location.LocationManager
import android.location.provider.ProviderProperties
import android.os.Build
import android.os.Process
import android.os.SystemClock
import com.example.model.GpsFix
import com.example.model.MockLocationStatus

/**
 * Injects received NMEA fixes into Android's LocationManager Mock Location provider
 * across Android 6.0 (API 23) through Android 16 (API 36).
 */
class MockLocationInjector(private val context: Context) {

    private val locationManager: LocationManager?
        get() = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager

    private var isProviderAdded = false

    fun checkMockLocationStatus(): MockLocationStatus {
        val lm = locationManager ?: return MockLocationStatus.UNAVAILABLE
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
            ?: return MockLocationStatus.UNAVAILABLE

        val mode = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                appOps.unsafeCheckOpNoThrow(
                    AppOpsManager.OPSTR_MOCK_LOCATION,
                    Process.myUid(),
                    context.packageName,
                )
            } else {
                @Suppress("DEPRECATION")
                appOps.checkOpNoThrow(
                    AppOpsManager.OPSTR_MOCK_LOCATION,
                    Process.myUid(),
                    context.packageName,
                )
            }
        }.getOrDefault(AppOpsManager.MODE_ERRORED)

        if (mode == AppOpsManager.MODE_ALLOWED) {
            return MockLocationStatus.READY
        }

        // Fallback verification in case AppOps reports default on some OEM ROMs
        return try {
            val testProviderName = "gps_tether_probe"
            addProviderCompat(lm, testProviderName)
            runCatching { lm.removeTestProvider(testProviderName) }
            MockLocationStatus.READY
        } catch (_: SecurityException) {
            MockLocationStatus.NOT_SELECTED
        } catch (_: Exception) {
            MockLocationStatus.NOT_SELECTED
        }
    }

    fun enableMockProvider(): Result<Unit> {
        val lm = locationManager ?: return Result.failure(IllegalStateException("LocationManager unavailable"))
        return try {
            runCatching { lm.removeTestProvider(LocationManager.GPS_PROVIDER) }
            addProviderCompat(lm, LocationManager.GPS_PROVIDER)
            lm.setTestProviderEnabled(LocationManager.GPS_PROVIDER, true)
            isProviderAdded = true
            Result.success(Unit)
        } catch (sec: SecurityException) {
            isProviderAdded = false
            Result.failure(sec)
        } catch (t: Throwable) {
            isProviderAdded = false
            Result.failure(t)
        }
    }

    fun injectLocation(fix: GpsFix): Result<Unit> {
        val lm = locationManager ?: return Result.failure(IllegalStateException("LocationManager unavailable"))
        return try {
            if (!isProviderAdded) {
                enableMockProvider().getOrThrow()
            }
            val mockLocation = Location(LocationManager.GPS_PROVIDER).apply {
                latitude = fix.latitude
                longitude = fix.longitude
                altitude = fix.altitudeMeters
                speed = fix.speedMetersPerSec
                bearing = fix.bearingDegrees
                accuracy = fix.accuracyMeters.coerceAtLeast(1f)
                time = System.currentTimeMillis()
                elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
            }
            lm.setTestProviderLocation(LocationManager.GPS_PROVIDER, mockLocation)
            Result.success(Unit)
        } catch (sec: SecurityException) {
            isProviderAdded = false
            Result.failure(sec)
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    fun disableMockProvider() {
        val lm = locationManager ?: return
        if (isProviderAdded) {
            runCatching { lm.setTestProviderEnabled(LocationManager.GPS_PROVIDER, false) }
            runCatching { lm.removeTestProvider(LocationManager.GPS_PROVIDER) }
            isProviderAdded = false
        }
    }

    private fun addProviderCompat(lm: LocationManager, providerName: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val props = ProviderProperties.Builder()
                .setHasAltitudeSupport(true)
                .setHasSpeedSupport(true)
                .setHasBearingSupport(true)
                .setHasNetworkRequirement(false)
                .setHasSatelliteRequirement(false)
                .setHasCellRequirement(false)
                .setHasMonetaryCost(false)
                .setPowerUsage(ProviderProperties.POWER_USAGE_LOW)
                .setAccuracy(ProviderProperties.ACCURACY_FINE)
                .build()
            lm.addTestProvider(providerName, props)
        } else {
            @Suppress("DEPRECATION")
            lm.addTestProvider(
                providerName,
                false,
                false,
                false,
                false,
                true,
                true,
                true,
                Criteria.POWER_LOW,
                Criteria.ACCURACY_FINE,
            )
        }
    }
}
