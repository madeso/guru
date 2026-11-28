package com.madeso.guru.location

import android.content.Context
import android.location.Location
import android.location.LocationManager

/** The newest location any enabled provider still remembers, or null without permission or a fix. */
fun Context.lastKnownLocation(): Location? {
    if (!hasLocationPermission()) return null
    val manager = getSystemService(LocationManager::class.java) ?: return null
    return try {
        manager.getProviders(true).mapNotNull { manager.getLastKnownLocation(it) }.maxByOrNull { it.time }
    } catch (_: SecurityException) {
        null
    }
}
