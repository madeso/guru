package com.madeso.guru.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Looper
import androidx.core.content.ContextCompat
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.madeso.guru.data.settings.GpsAccuracy
import com.madeso.guru.data.settings.LocationProviderType
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import android.location.LocationRequest as PlatformLocationRequest
import com.google.android.gms.location.LocationRequest as FusedLocationRequest

data class LocationConfig(val intervalMs: Long, val accuracy: GpsAccuracy)

interface LocationSource {
    /** Emits location updates until the collector is cancelled. Requires location permission. */
    fun locations(config: LocationConfig): Flow<Location>
}

fun Context.hasLocationPermission(): Boolean =
    ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

/** Uses the Android framework [LocationManager]; works without Google Play Services. */
class PlatformLocationSource(private val context: Context) : LocationSource {
    @SuppressLint("MissingPermission")
    override fun locations(config: LocationConfig): Flow<Location> = callbackFlow {
        val manager = context.getSystemService(LocationManager::class.java)
        val provider = when {
            config.accuracy == GpsAccuracy.BALANCED && manager.hasProvider(LocationManager.FUSED_PROVIDER) ->
                LocationManager.FUSED_PROVIDER
            manager.hasProvider(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
            else -> LocationManager.FUSED_PROVIDER
        }
        val quality = if (config.accuracy == GpsAccuracy.HIGH) {
            PlatformLocationRequest.QUALITY_HIGH_ACCURACY
        } else {
            PlatformLocationRequest.QUALITY_BALANCED_POWER_ACCURACY
        }
        val request = PlatformLocationRequest.Builder(config.intervalMs)
            .setQuality(quality)
            .setMinUpdateIntervalMillis(config.intervalMs / 2)
            .build()
        val listener = LocationListener { trySend(it) }
        manager.requestLocationUpdates(provider, request, context.mainExecutor, listener)
        awaitClose { manager.removeUpdates(listener) }
    }
}

/** Uses Google Play Services' fused location provider; typically faster fixes and lower battery use. */
class FusedLocationSource(private val context: Context) : LocationSource {
    @SuppressLint("MissingPermission")
    override fun locations(config: LocationConfig): Flow<Location> = callbackFlow {
        val client = LocationServices.getFusedLocationProviderClient(context)
        val priority = if (config.accuracy == GpsAccuracy.HIGH) {
            Priority.PRIORITY_HIGH_ACCURACY
        } else {
            Priority.PRIORITY_BALANCED_POWER_ACCURACY
        }
        val request = FusedLocationRequest.Builder(priority, config.intervalMs)
            .setMinUpdateIntervalMillis(config.intervalMs / 2)
            .build()
        val listener = com.google.android.gms.location.LocationListener { trySend(it) }
        client.requestLocationUpdates(request, listener, Looper.getMainLooper())
        awaitClose { client.removeLocationUpdates(listener) }
    }
}

class LocationSourceFactory(private val context: Context) {
    fun isPlayServicesAvailable(): Boolean =
        GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS

    /** Returns the requested source, falling back to the platform one if Play Services is unavailable. */
    fun create(type: LocationProviderType): LocationSource =
        if (type == LocationProviderType.FUSED && isPlayServicesAvailable()) {
            FusedLocationSource(context)
        } else {
            PlatformLocationSource(context)
        }
}
