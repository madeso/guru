package com.madeso.guru.ui.common

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.madeso.guru.domain.LatLon
import java.util.Locale

private const val GOOGLE_MAPS_PACKAGE = "com.google.android.apps.maps"

/**
 * Opens directions to [destination] in Google Maps, or in the browser without the app. Only on the user's
 * request, since it hands the position to another app. Returns false when nothing could open it.
 */
fun Context.openDirections(destination: LatLon): Boolean {
    val uri = Uri.parse(
        String.format(
            Locale.ROOT,
            "https://www.google.com/maps/dir/?api=1&destination=%.6f,%.6f&travelmode=walking",
            destination.latitude,
            destination.longitude,
        ),
    )
    val intent = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    return try {
        startActivity(Intent(intent).setPackage(GOOGLE_MAPS_PACKAGE))
        true
    } catch (_: ActivityNotFoundException) {
        try {
            startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }
}
