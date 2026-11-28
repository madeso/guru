package com.madeso.guru.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class GpsInfoTest {
    private val fix = GpsFix(
        latitude = 59.329323,
        longitude = 18.068581,
        accuracyMeters = 4.6f,
        altitudeMeters = 28.0,
        verticalAccuracyMeters = 3.2f,
        speedMetersPerSecond = 2.5f,
        bearingDegrees = 92f,
        provider = "gps",
        elapsedRealtimeMs = 10_000,
    )

    @Test
    fun rowsForFix() {
        val rows = GpsInfo.rows(fix, SatelliteCounts(9, 24), UnitSystem.METRIC, nowElapsedMs = 12_500, locale = Locale.ROOT)
        assertEquals(
            listOf(
                "Accuracy" to "±5 m",
                "Status" to "Recording",
                "Position" to "59.32932, 18.06858",
                "Altitude" to "28 m ±3 m",
                "Speed" to "9.0 km/h",
                "Bearing" to "92° E",
                "Fix age" to "2 s",
                "Provider" to "gps",
                "Satellites" to "9 used / 24 visible",
            ),
            rows,
        )
    }

    @Test
    fun rejectedFixAndMissingValues() {
        val rows = GpsInfo.rows(
            GpsFix(1.0, 2.0, accuracyMeters = null, elapsedRealtimeMs = 0, recorded = false),
            satellites = null,
            units = UnitSystem.METRIC,
            nowElapsedMs = 120_000,
            locale = Locale.ROOT,
        )
        assertEquals("Unknown", rows.toMap()["Accuracy"])
        assertEquals("Too inaccurate, not recorded", rows.toMap()["Status"])
        assertEquals("2 min", rows.toMap()["Fix age"])
    }

    @Test
    fun waitingWithoutFix() {
        assertEquals(listOf("Status" to "Waiting for GPS…"), GpsInfo.rows(null, null, UnitSystem.METRIC, 0))
    }

    @Test
    fun imperialUnits() {
        assertEquals("33 ft", GpsInfo.length(10.0, UnitSystem.IMPERIAL))
        assertEquals("5.6 mph", GpsInfo.speed(2.5, UnitSystem.IMPERIAL, Locale.ROOT))
    }

    @Test
    fun compass() {
        assertEquals("N", GpsInfo.compass(0f))
        assertEquals("N", GpsInfo.compass(350f))
        assertEquals("NE", GpsInfo.compass(30f))
        assertEquals("S", GpsInfo.compass(180f))
        assertEquals("NW", GpsInfo.compass(-45f))
    }
}
