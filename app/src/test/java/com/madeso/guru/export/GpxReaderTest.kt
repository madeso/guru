package com.madeso.guru.export

import com.madeso.guru.data.db.ActivityEntity
import com.madeso.guru.data.db.HeartRateSampleEntity
import com.madeso.guru.data.db.TrackPointEntity
import com.madeso.guru.domain.ActivityType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.StringWriter

class GpxReaderTest {
    private fun read(xml: String) = GpxReader.read(xml.byteInputStream())

    @Test
    fun read_roundTripsGuruExport() {
        val activity = ActivityEntity(
            id = 1, type = ActivityType.TRAIL_RUN, startTime = 0, endTime = 3_000, durationMs = 2_000, distanceMeters = 0.0,
        )
        val points = listOf(
            TrackPointEntity(1, 1, 0, 0, 59.0, 18.0, 12.0, null, null),
            TrackPointEntity(2, 1, 0, 1_000, 59.001, 18.0, null, null, null),
            TrackPointEntity(3, 1, 1, 2_000, 59.002, 18.0, null, null, null),
            TrackPointEntity(4, 1, 1, 3_000, 59.003, 18.0, null, null, null),
        )
        val out = StringWriter()
        GpxWriter.write(
            listOf(ActivityWithPoints(activity, points, listOf(HeartRateSampleEntity(activityId = 1, time = 0, bpm = 140)))),
            out,
        )

        val track = read(out.toString()).single()
        assertEquals(2, track.segments.size)
        assertEquals(12.0, track.points.first().elevation!!, 0.01)
        assertEquals(140, track.points.first().heartRate)

        val imported = GpxImport.toActivity(track, ActivityType.RUN)!!
        assertEquals(ActivityType.TRAIL_RUN, imported.type)
        assertEquals(0L, imported.startTime)
        assertEquals(3_000L, imported.endTime)
        // The gap between the segments is a pause and is not counted.
        assertEquals(2_000L, imported.durationMs)
        assertEquals(listOf(0, 0, 1, 1), imported.points.map { it.first })
        assertTrue(imported.distanceMeters in 200.0..240.0)
    }

    @Test
    fun read_handlesRoutesOtherNamespacesAndTimeFormats() {
        val tracks = read(
            """<?xml version="1.0"?>
            <gpx version="1.0" xmlns="http://www.topografix.com/GPX/1/0" xmlns:ns3="urn:x">
              <wpt lat="1" lon="1"><name>ignored</name></wpt>
              <rte><name>Loop &amp; back</name><rtept lat="59.0" lon="18.0"/><rtept lat="59.1" lon="18.1"/></rte>
              <trk><name>Morning</name><type>cycling</type><trkseg>
                <trkpt lat="59.0" lon="18.0"><time>2024-05-01T08:00:00+02:00</time>
                  <extensions><ns3:TrackPointExtension><ns3:hr>120</ns3:hr></ns3:TrackPointExtension></extensions></trkpt>
                <trkpt lat="59.0" lon="18.01"><time>2024-05-01T06:00:10.500Z</time></trkpt>
                <trkpt lat="999" lon="18.0"/>
              </trkseg></trk>
            </gpx>""",
        )
        assertEquals(2, tracks.size)
        val route = tracks[0]
        assertEquals("Loop & back", route.name)
        assertFalse(route.isTimed)
        assertNull(GpxImport.toActivity(route, ActivityType.RUN))

        val track = tracks[1]
        assertEquals("Morning", track.name)
        assertEquals(2, track.points.size)
        assertEquals(120, track.points[0].heartRate)
        val activity = GpxImport.toActivity(track, ActivityType.RUN)!!
        assertEquals(ActivityType.CYCLE, activity.type)
        assertEquals(10_500L, activity.durationMs)
    }

    @Test(expected = GpxFormatException::class)
    fun read_rejectsNonGpx() {
        read("<html><body/></html>")
    }

    @Test
    fun activityType_matchesNamesLabelsAndAliases() {
        assertEquals(ActivityType.E_BIKE_RIDE, GpxImport.activityType("e_bike_ride"))
        assertEquals(ActivityType.MOUNTAIN_BIKE_RIDE, GpxImport.activityType("Mountain Bike Ride"))
        assertEquals(ActivityType.RUN, GpxImport.activityType("running"))
        assertNull(GpxImport.activityType("9"))
        assertNull(GpxImport.activityType(null))
    }
}
