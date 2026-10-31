package com.madeso.guru.export

import com.madeso.guru.data.db.ActivityEntity
import com.madeso.guru.data.db.HeartRateSampleEntity
import com.madeso.guru.data.db.TrackPointEntity
import com.madeso.guru.domain.ActivityType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.StringWriter

class GpxWriterTest {
    private fun point(segment: Int, time: Long, lat: Double, altitude: Double? = null) = TrackPointEntity(
        activityId = 1,
        segment = segment,
        time = time,
        latitude = lat,
        longitude = 18.0,
        altitude = altitude,
        accuracy = 5f,
        speed = null,
    )

    @Test
    fun write_splitsSegmentsAndFormatsPoints() {
        val activity = ActivityEntity(
            id = 1,
            type = ActivityType.RUN,
            startTime = 0,
            endTime = 1000,
            durationMs = 1000,
            distanceMeters = 0.0,
        )
        val out = StringWriter()
        GpxWriter.write(
            listOf(
                ActivityWithPoints(
                    activity,
                    listOf(point(0, 0, 59.0, altitude = 12.34), point(0, 1000, 59.1), point(1, 2000, 59.2)),
                ),
            ),
            out,
        )
        val gpx = out.toString()

        assertEquals(2, Regex("<trkseg>").findAll(gpx).count())
        assertTrue(gpx.contains("<trkpt lat=\"59.0000000\" lon=\"18.0000000\"><ele>12.3</ele><time>1970-01-01T00:00:00Z</time></trkpt>"))
        assertTrue(gpx.contains("<type>run</type>"))
        assertTrue(gpx.trimEnd().endsWith("</gpx>"))
    }

    @Test
    fun write_attachesNearestHeartRate() {
        val activity = ActivityEntity(
            id = 1,
            type = ActivityType.RUN,
            startTime = 0,
            endTime = 60_000,
            durationMs = 60_000,
            distanceMeters = 0.0,
        )
        val out = StringWriter()
        GpxWriter.write(
            listOf(
                ActivityWithPoints(
                    activity,
                    listOf(point(0, 0, 59.0), point(0, 60_000, 59.1)),
                    listOf(HeartRateSampleEntity(activityId = 1, time = 1_000, bpm = 132)),
                ),
            ),
            out,
        )
        val gpx = out.toString()

        assertTrue(gpx.contains("xmlns:gpxtpx=\"http://www.garmin.com/xmlschemas/TrackPointExtension/v1\""))
        assertEquals(1, Regex("<gpxtpx:hr>132</gpxtpx:hr>").findAll(gpx).count())
        assertTrue(gpx.contains("<time>1970-01-01T00:01:00Z</time></trkpt>"))
    }
}
