package com.madeso.guru

import com.madeso.guru.domain.ActivityPackage
import com.madeso.guru.domain.ActivityTransfer
import com.madeso.guru.domain.ActivityType
import com.madeso.guru.domain.DecodedActivity
import com.madeso.guru.domain.ExistingGear
import com.madeso.guru.domain.ExistingRoute
import com.madeso.guru.domain.Json
import com.madeso.guru.domain.LatLon
import com.madeso.guru.domain.RouteSegment
import com.madeso.guru.domain.Routing
import com.madeso.guru.domain.SegmentKind
import com.madeso.guru.domain.TransferActivity
import com.madeso.guru.domain.TransferGear
import com.madeso.guru.domain.TransferHeartRate
import com.madeso.guru.domain.TransferInterval
import com.madeso.guru.domain.TransferPart
import com.madeso.guru.domain.TransferPoint
import com.madeso.guru.domain.TransferRoute
import com.madeso.guru.domain.TransferWeather
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ActivityTransferTest {
    private val line = listOf(LatLon(59.1, 18.1), LatLon(59.2, 18.2))
    private val full = ActivityPackage(
        activity = TransferActivity(
            type = ActivityType.RUN,
            startTime = 1_700_000_000_000,
            endTime = 1_700_001_900_000,
            durationMs = 1_800_000,
            distanceMeters = 5_230.5,
            avgHeartRate = 150,
            maxHeartRate = 181,
            steps = 5_000,
            calories = 412.25,
            ascentMeters = 33.0,
            avgCadence = 170,
            maxCadence = 182,
        ),
        points = listOf(
            TransferPoint(0, 1_700_000_000_000, 59.123456789, 18.987654321, 12.5, 3.1f, 2.7f),
            TransferPoint(1, 1_700_000_001_000, -33.9, -70.6),
        ),
        heartRate = listOf(TransferHeartRate(1_700_000_000_500, 140)),
        intervals = listOf(TransferInterval(0, "Run \"fast\"\n", 0xFFE53935.toInt(), 1_700_000_000_000, 60_000, 250.0, 165, completed = false)),
        weather = TransferWeather(3, -2.5, -6.0, 4.2, null, 270, "OPEN_METEO", 1_700_002_000_000),
        gear = listOf(TransferGear("Shoes", "SHOES", "directions_run", 120_000.0, 800_000.0)),
        route = TransferRoute("Lake loop", listOf(RouteSegment(SegmentKind.TAP, Routing.FOOT, line.take(1), line))),
        exportedAt = 1_700_003_000_000,
    )

    @Test
    fun roundTripKeepsEverything() {
        val decoded = ActivityTransfer.decode(ActivityTransfer.encode(full))
        decoded as DecodedActivity.Success
        assertEquals(full, decoded.pkg)
        assertTrue(decoded.warnings.isEmpty())
    }

    @Test
    fun leftOutPartsAreNotWritten() {
        val text = ActivityTransfer.encode(full.only(TransferPart.entries.toSet() - TransferPart.GPS_POINTS - TransferPart.ROUTE))
        val pkg = (ActivityTransfer.decode(text) as DecodedActivity.Success).pkg
        assertTrue(pkg.points.isEmpty())
        assertNull(pkg.route)
        assertEquals(full.heartRate, pkg.heartRate)
        assertEquals(full.activity, pkg.activity)
    }

    @Test
    fun rejectsOtherFilesAndNewerVersions() {
        assertTrue(ActivityTransfer.decode("") is DecodedActivity.Failure)
        assertTrue(ActivityTransfer.decode("{not json") is DecodedActivity.Failure)
        assertTrue(ActivityTransfer.decode("""{"format":"gpx"}""") is DecodedActivity.Failure)
        val newer = ActivityTransfer.decode("""{"format":"guru-activity","version":99,"activity":{}}""")
        assertTrue((newer as DecodedActivity.Failure).message.contains("newer"))
        val damaged = ActivityTransfer.decode("""{"format":"guru-activity","version":1,"activity":{"type":"RUN"}}""")
        assertTrue(damaged is DecodedActivity.Failure)
    }

    @Test
    fun unknownTypeBecomesOtherWithWarning() {
        val text = """{"format":"guru-activity","version":1,"activity":{"type":"SPACEWALK","startTime":10,"durationMs":5,"distanceMeters":0}}"""
        val decoded = ActivityTransfer.decode(text) as DecodedActivity.Success
        assertEquals(ActivityType.OTHER, decoded.pkg.activity.type)
        assertEquals(15L, decoded.pkg.activity.endTime)
        assertEquals(1, decoded.warnings.size)
    }

    @Test
    fun planMatchesGearByNameAndKindAndRouteByLine() {
        val plan = ActivityTransfer.plan(
            full,
            gear = listOf(ExistingGear(7, "shoes ", "SHOES"), ExistingGear(8, "Shoes", "BIKE")),
            routes = listOf(ExistingRoute(3, "Lake loop", line.reversed()), ExistingRoute(4, "lake LOOP", line)),
            duplicate = false,
        )
        assertEquals(7L, plan.gear.single().existingId)
        assertEquals(4L, plan.existingRouteId)
        val none = ActivityTransfer.plan(full, emptyList(), listOf(ExistingRoute(3, "Other", line)), duplicate = true)
        assertNull(none.gear.single().existingId)
        assertNull(none.existingRouteId)
        assertTrue(none.duplicate)
    }

    @Test
    fun jsonParsesEscapesNumbersAndNesting() {
        val value = Json.parse(""" { "a": [1, -2.5e1, true, null], "s": "x\u00e9\n\"" } """) as Map<*, *>
        assertEquals(listOf(1L, -25.0, true, null), value["a"])
        assertEquals("xé\n\"", value["s"])
        // Whole doubles are written without a fraction, so they come back as Long; readers take any Number.
        val again = Json.parse(Json.write(value)) as Map<*, *>
        assertEquals(listOf(1L, -25L, true, null), again["a"])
        assertEquals(value["s"], again["s"])
    }
}
