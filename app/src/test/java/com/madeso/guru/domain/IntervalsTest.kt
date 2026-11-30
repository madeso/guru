package com.madeso.guru.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IntervalsTest {
    private fun time(minutes: Double) = SectionGoal.Time((minutes * 60_000).toLong())

    @Test
    fun speed_parseAndFormat_roundTripThroughPace() {
        val pace = Intervals.parseSpeed("12,5", UnitSystem.METRIC)!!
        assertEquals(288.0, pace, 1e-9)
        assertEquals("12.5", Intervals.speedInput(pace, UnitSystem.METRIC))
        assertEquals("20", Intervals.speedInput(180.0, UnitSystem.METRIC))
        assertNull(Intervals.parseSpeed("0", UnitSystem.METRIC))
        assertEquals("10", Intervals.speedInput(Intervals.parseSpeed("10", UnitSystem.IMPERIAL)!!, UnitSystem.IMPERIAL))
    }

    @Test
    fun describeTarget_speedSwapsFastestAndSlowest() {
        // 180 s/km = 20 km/h (fastest, min pace), 144 s/km would be 25.
        val range = TargetRange(144.0, 180.0)
        assertEquals("20-25 km/h", Intervals.describeTarget(range, UnitSystem.METRIC, asSpeed = true))
        assertEquals("at least 20 km/h", Intervals.describeTarget(TargetRange(null, 180.0), UnitSystem.METRIC, asSpeed = true))
        assertEquals("at most 25 km/h", Intervals.describeTarget(TargetRange(144.0, null), UnitSystem.METRIC, asSpeed = true))
        assertEquals("speed 20 to 25 kilometers per hour", Speech.speed(range, UnitSystem.METRIC))
        assertNull(Intervals.describeTarget(TargetRange(null, null), UnitSystem.METRIC, asSpeed = true))
    }

    @Test
    fun barWeights_allTimed_byTime() {
        val w = Intervals.barWeights(listOf(time(4.0), time(1.0)))
        assertEquals(0.8f, w[0], 1e-4f)
        assertEquals(0.2f, w[1], 1e-4f)
    }

    @Test
    fun barWeights_allDistance_byDistance() {
        val w = Intervals.barWeights(listOf(SectionGoal.Distance(300.0), SectionGoal.Distance(100.0)))
        assertEquals(0.75f, w[0], 1e-4f)
        assertEquals(0.25f, w[1], 1e-4f)
    }

    @Test
    fun barWeights_mixed_convertsDistanceAtNominalPace() {
        // 1 km at 6:00/km counts as 6 minutes, next to 2 minutes.
        val w = Intervals.barWeights(listOf(SectionGoal.Distance(1000.0), time(2.0)))
        assertEquals(0.75f, w[0], 1e-4f)
        assertEquals(0.25f, w[1], 1e-4f)
    }

    @Test
    fun barWeights_emptyOrZero() {
        assertTrue(Intervals.barWeights(emptyList()).isEmpty())
        assertEquals(listOf(0.5f, 0.5f), Intervals.barWeights(listOf(SectionGoal.Time(0), SectionGoal.Time(0))))
    }

    @Test
    fun progress_timeGoal() {
        val goal = time(2.0)
        val half = Intervals.Progress(60_000, 500.0)
        assertFalse(Intervals.isDone(goal, half))
        assertEquals(0.5f, Intervals.fraction(goal, half), 1e-4f)
        assertEquals("01:00 left", Intervals.remaining(goal, half, UnitSystem.METRIC))
        assertTrue(Intervals.isDone(goal, Intervals.Progress(120_000, 0.0)))
        assertEquals("00:00 left", Intervals.remaining(goal, Intervals.Progress(130_000, 0.0), UnitSystem.METRIC))
    }

    @Test
    fun progress_distanceGoal() {
        val goal = SectionGoal.Distance(400.0)
        val p = Intervals.Progress(999_000, 80.0)
        assertFalse(Intervals.isDone(goal, p))
        assertEquals(0.2f, Intervals.fraction(goal, p), 1e-4f)
        assertEquals("320 m left", Intervals.remaining(goal, p, UnitSystem.METRIC))
        assertTrue(Intervals.isDone(goal, Intervals.Progress(0, 400.0)))
    }

    @Test
    fun status_againstRange() {
        val range = TargetRange(140.0, 160.0)
        assertEquals(TargetStatus.BELOW, Intervals.status(130.0, range))
        assertEquals(TargetStatus.IN_RANGE, Intervals.status(150.0, range))
        assertEquals(TargetStatus.ABOVE, Intervals.status(170.0, range))
        assertEquals(TargetStatus.IN_RANGE, Intervals.status(500.0, TargetRange(min = 140.0)))
        assertNull(Intervals.status(null, range))
        assertNull(Intervals.status(150.0, TargetRange()))
    }

    @Test
    fun parseTime_formats() {
        assertEquals(90_000L, Intervals.parseTime("1:30"))
        assertEquals(3_723_000L, Intervals.parseTime("1:02:03"))
        assertEquals(240_000L, Intervals.parseTime("4"))
        assertEquals(90_000L, Intervals.parseTime("1,5"))
        assertNull(Intervals.parseTime("1:75"))
        assertNull(Intervals.parseTime("0"))
        assertNull(Intervals.parseTime("abc"))
        assertNull(Intervals.parseTime(""))
    }

    @Test
    fun pace_parseAndFormat() {
        assertEquals(330.0, Intervals.parsePace("5:30", UnitSystem.METRIC)!!, 1e-9)
        val perKm = Intervals.parsePace("8:00", UnitSystem.IMPERIAL)!!
        assertEquals(480 / 1.609344, perKm, 1e-9)
        assertEquals("8:00 /mi", Intervals.formatPace(perKm, UnitSystem.IMPERIAL))
        assertEquals("5:30 /km", Intervals.formatPace(330.0, UnitSystem.METRIC))
    }

    @Test
    fun paceSecondsPerKm_needsDistance() {
        assertNull(Intervals.paceSecondsPerKm(60_000, 10.0))
        assertEquals(300.0, Intervals.paceSecondsPerKm(150_000, 500.0)!!, 1e-9)
    }

    @Test
    fun speech_defaultPatternSaysOnlyANonBlankPrompt() {
        val section = PlannedSection("Run", 0, "Run!", time(1.0), TargetRange(), TargetRange())
        fun say(s: PlannedSection) = Speech.render(Speech.DEFAULT_PATTERN, SectionAnnouncement("I", s, 0, 1, null, UnitSystem.METRIC))
        assertEquals("Run!", say(section))
        assertEquals("", say(section.copy(prompt = " ")))
        assertEquals("", say(section.copy(prompt = null)))
    }

    @Test
    fun speech_joinsEntriesWithSpacesAndSkipsEmptyOnes() {
        val pattern = listOf(
            SpeechPart.Text("Go!"),
            SpeechPart.Param(SpeechParam.SECTION),
            SpeechPart.Param(SpeechParam.GOAL),
            SpeechPart.Param(SpeechParam.HEART_RATE),
            SpeechPart.Text("  "),
            SpeechPart.Param(SpeechParam.NUMBER),
            SpeechPart.Param(SpeechParam.COUNT),
            SpeechPart.Param(SpeechParam.NEXT),
        )
        val sample = Speech.sample(UnitSystem.METRIC)
        assertEquals("Go! Run 4 minutes heart rate 150 to 165 section 3 of 8 then Walk", Speech.render(pattern, sample))
        assertEquals("Go! Run 4 minutes section 8 of 8", Speech.render(pattern, sample.copy(index = 7, next = null, section = sample.section.copy(heartRate = TargetRange()))))
    }

    @Test
    fun speech_spokenValues() {
        assertEquals("1 hour 5 minutes", Speech.duration(3_900_000))
        assertEquals("1 minute 30 seconds", Speech.duration(90_000))
        assertEquals("400 meters", Speech.distance(400.0, UnitSystem.METRIC))
        assertEquals("1.5 kilometers", Speech.distance(1500.0, UnitSystem.METRIC))
        assertEquals("1 mile", Speech.distance(1609.344, UnitSystem.IMPERIAL))
        assertEquals("pace 5 minutes to 5 minutes 30 seconds per kilometer", Speech.pace(TargetRange(300.0, 330.0), UnitSystem.METRIC))
        assertEquals("heart rate below 160", Speech.heartRate(TargetRange(max = 160.0)))
    }

    @Test
    fun speech_patternRoundTrips() {
        val pattern = listOf(SpeechPart.Text("Now: "), SpeechPart.Param(SpeechParam.PROMPT), SpeechPart.Text(""))
        assertEquals(pattern, Speech.decode(Speech.encode(pattern)))
        assertEquals(Speech.DEFAULT_PATTERN, Speech.decode(null))
        assertEquals(emptyList<SpeechPart>(), Speech.decode(Speech.encode(emptyList())))
        assertEquals(listOf(SpeechPart.Text("a")), Speech.decode("Ta\u001EPGONE"))
    }

    @Test
    fun speech_customPhrasesAreUsed() {
        val phrases = SpeechPhrases.DEFAULT
            .with(SpeechPhrase.HEART_RATE_RANGE, "puls {min} till {max}")
            .with(SpeechPhrase.MINUTES, "{n} minuter")
            .with(SpeechPhrase.SECTION_NUMBER, "del")
        assertEquals("puls 150 till 165", Speech.heartRate(TargetRange(150.0, 165.0), phrases))
        assertEquals("4 minuter", Speech.duration(240_000, phrases))
        // A left-out placeholder isn't said.
        assertEquals("del", Speech.value(SpeechParam.NUMBER, Speech.sample(UnitSystem.METRIC), phrases))
        assertEquals(SpeechPhrases.DEFAULT, phrases.with(SpeechPhrase.HEART_RATE_RANGE, SpeechPhrase.HEART_RATE_RANGE.default)
            .with(SpeechPhrase.MINUTES, SpeechPhrase.MINUTES.default).with(SpeechPhrase.SECTION_NUMBER, SpeechPhrase.SECTION_NUMBER.default))
        assertEquals(listOf("max"), SpeechPhrase.HEART_RATE_RANGE.missingPlaceholders("puls {min}"))
    }

    @Test
    fun speech_phrasesAndSampleRoundTrip() {
        val phrases = SpeechPhrases(mapOf(SpeechPhrase.NEXT to "sedan {name}", SpeechPhrase.DONE to ""))
        assertEquals(phrases, Speech.decodePhrases(Speech.encodePhrases(phrases)))
        assertEquals(SpeechPhrases.DEFAULT, Speech.decodePhrases(null))
        assertEquals(SpeechPhrases(mapOf(SpeechPhrase.NEXT to "x")), Speech.decodePhrases("GONE\u001Fy\u001ENEXT\u001Fx"))

        val sample = SpeechSample(goalMs = null, goalMeters = 1500.0, minHeartRate = null, fastestPace = null, paceAsSpeed = true, number = 8, next = "")
        assertEquals(sample, Speech.decodeSample(Speech.encodeSample(sample)))
        assertEquals(SpeechSample(), Speech.decodeSample(null))
        val a = sample.announcement(UnitSystem.METRIC)
        assertEquals(7, a.index)
        assertEquals(null, a.next)
        assertEquals("1.5 kilometers", Speech.value(SpeechParam.GOAL, a))
    }
}
