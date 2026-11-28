package com.madeso.guru.location

import android.annotation.SuppressLint
import android.content.Context
import android.location.GnssStatus
import android.location.LocationManager
import com.madeso.guru.domain.SatelliteCounts
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/**
 * Satellites in view and used in the fix, from the platform GNSS status. Needs the location permission;
 * the flow fails with a [SecurityException] without it.
 */
@SuppressLint("MissingPermission") // Callers hold the location permission; see above.
fun Context.gnssSatellites(): Flow<SatelliteCounts> = callbackFlow {
    val manager = getSystemService(LocationManager::class.java)
    val callback = object : GnssStatus.Callback() {
        override fun onSatelliteStatusChanged(status: GnssStatus) {
            val used = (0 until status.satelliteCount).count { status.usedInFix(it) }
            trySend(SatelliteCounts(used = used, visible = status.satelliteCount))
        }
    }
    manager.registerGnssStatusCallback(mainExecutor, callback)
    awaitClose { manager.unregisterGnssStatusCallback(callback) }
}
