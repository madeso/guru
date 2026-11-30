package com.madeso.guru.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanTransferTest {
    private val warmUp = SectionTypeData("Warm up", 0xFF4CAF50.toInt(), icon = "directions_walk", prompt = "Warm up")
    private val run = SectionTypeData("Run", 0xFFF44336.toInt())
    private val pkg = PlanPackage(
        name = "Beginner 5K",
        description = "Nine weeks",
        weeks = 2,
        exportedAt = 1_700_000_000_000,
        events = listOf(
            PlanEventData(1, 0, null, "RUN", dayOfWeek = 1, timeMinutes = 450),
            PlanEventData(
                1, 1, "Easy", "WALK", timesPerWeek = 3, notes = "Slow",
                interval = IntervalData(
                    "Easy", sections = listOf(
                        SectionData(warmUp, durationMs = 300_000),
                        SectionData(run, distanceMeters = 1000.0, minHeartRate = 120, maxHeartRate = 150, minPace = 300.0, maxPace = 360.0, paceAsSpeed = true),
                        SectionData(null, durationMs = 60_000),
                    ),
                ),
            ),
            PlanEventData(2, 0, null, "RUN", dayOfWeek = 3),
        ),
    )

    @Test
    fun roundTrip() {
        val decoded = PlanTransfer.decode(PlanTransfer.encode(pkg)) as DecodedPlan.Success
        assertEquals(pkg, decoded.pkg)
        assertTrue(decoded.warnings.isEmpty())
        assertEquals(listOf(warmUp, run), decoded.pkg.sectionTypes)
        assertEquals("guru-plan-beginner-5k.json", PlanTransfer.fileName(pkg))
    }

    @Test
    fun rejectsOtherFiles() {
        assertTrue((PlanTransfer.decode("") as DecodedPlan.Failure).message.contains("empty"))
        assertTrue((PlanTransfer.decode("{") as DecodedPlan.Failure).message.startsWith("Not valid JSON"))
        assertEquals("This isn't a Guru plan file", (PlanTransfer.decode("""{"format":"x"}""") as DecodedPlan.Failure).message)
        val activity = PlanTransfer.decode("""{"format":"${ActivityTransfer.FORMAT}","version":1}""") as DecodedPlan.Failure
        assertTrue(activity.message.contains("activity file"))
        val newer = PlanTransfer.decode("""{"format":"guru-plan","version":99,"weeks":1,"events":[]}""") as DecodedPlan.Failure
        assertTrue(newer.message.contains("newer version"))
        val tooLong = PlanTransfer.decode("""{"format":"guru-plan","version":1,"weeks":500,"events":[]}""") as DecodedPlan.Failure
        assertTrue(tooLong.message.contains("damaged"))
    }

    @Test
    fun warnsAboutSkippedEventsAndUnknownTypes() {
        val text = """{"format":"guru-plan","version":1,"name":" ","weeks":1,"events":[
            {"week":1,"position":0,"type":"UNICYCLING","dayOfWeek":2,"time":2000},
            {"week":3,"position":0,"type":"RUN"},
            {"week":1,"position":1,"type":"RUN","timesPerWeek":50}]}"""
        val decoded = PlanTransfer.decode(text) as DecodedPlan.Success
        assertEquals("Imported plan", decoded.pkg.name)
        assertEquals(2, decoded.pkg.events.size)
        val first = decoded.pkg.events[0]
        assertEquals(ActivityType.OTHER.name, first.type)
        assertNull(first.timeMinutes)
        assertEquals(Plans.MAX_TIMES_PER_WEEK, decoded.pkg.events[1].timesPerWeek)
        assertEquals(2, decoded.warnings.size)
        assertTrue(decoded.warnings[0].contains("1 event is outside"))
        assertTrue(decoded.warnings[1].contains("UNICYCLING"))
    }

    @Test
    fun matchTypes_byNameIgnoringCase() {
        val matches = PlanTransfer.matchTypes(pkg, listOf(7L to " warm UP ", 8L to "Cool down"))
        assertEquals(listOf(7L, null), matches.map { it.existingId })
    }
}
