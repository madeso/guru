package com.madeso.guru.domain

/** The line under the activity name in the tracking notification. */
object TrackingNotificationText {
    fun text(paused: Boolean, hasFix: Boolean, distanceMeters: Double, bpm: Int?, units: UnitSystem): String =
        listOfNotNull(
            when {
                paused -> "Paused"
                !hasFix -> "Waiting for GPS"
                else -> null
            },
            Formatters.distance(distanceMeters, units),
            bpm?.let { "$it bpm" },
        ).joinToString(" • ")
}
