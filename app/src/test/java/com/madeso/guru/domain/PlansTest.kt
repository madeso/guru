package com.madeso.guru.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.Locale

class PlansTest {
    /** A Monday. */
    private val start = LocalDate.of(2026, 11, 23)
    private val monday = PlanEvent(1, 1, 0, null, ActivityType.RUN, EventSchedule.OnDay(DayOfWeek.MONDAY, 7 * 60 + 30))
    private val wednesday = PlanEvent(2, 1, 1, "Hills", ActivityType.RUN, EventSchedule.OnDay(DayOfWeek.WEDNESDAY))
    private val twice = PlanEvent(3, 1, 2, null, ActivityType.WALK, EventSchedule.PerWeek(2))
    private val nextWeek = PlanEvent(4, 2, 0, null, ActivityType.RUN, EventSchedule.PerWeek(1))
    private val events = listOf(twice, wednesday, monday, nextWeek)

    @Test
    fun titlesAndSchedules() {
        assertEquals("Monday run", Plans.eventTitle(monday, Locale.ENGLISH))
        assertEquals("Hills", Plans.eventTitle(wednesday, Locale.ENGLISH))
        assertEquals("Walk", Plans.eventTitle(twice, Locale.ENGLISH))
        assertEquals("Monday 07:30", Plans.scheduleText(monday.schedule, Locale.ENGLISH))
        assertEquals("Twice a week", Plans.scheduleText(twice.schedule, Locale.ENGLISH))
        assertEquals("Once a week", Plans.scheduleText(EventSchedule.PerWeek(1), Locale.ENGLISH))
        assertEquals("3 times a week", Plans.scheduleText(EventSchedule.PerWeek(3), Locale.ENGLISH))
    }

    @Test
    fun parseTime() {
        assertEquals(450, Plans.parseTime("7:30"))
        assertEquals(1439, Plans.parseTime("23.59"))
        assertNull(Plans.parseTime("24:00"))
        assertNull(Plans.parseTime("730"))
        assertEquals("07:05", Plans.formatTime(425))
    }

    @Test
    fun weeksAndDates() {
        assertEquals(1, Plans.weekOf(start, start))
        assertEquals(1, Plans.weekOf(start, start.plusDays(6)))
        assertEquals(2, Plans.weekOf(start, start.plusDays(7)))
        assertEquals(0, Plans.weekOf(start, start.minusDays(1)))
        assertEquals(start.plusDays(9), Plans.dateOf(start, 2, DayOfWeek.WEDNESDAY))
        // A plan started on a Sunday: Monday is the second day of each week.
        val sunday = start.minusDays(1)
        assertEquals(start, Plans.dateOf(sunday, 1, DayOfWeek.MONDAY))
        assertTrue(Plans.isFinished(start, 2, start.plusDays(14)))
        assertFalse(Plans.isFinished(start, 2, start.plusDays(13)))
    }

    @Test
    fun followAndRestart() {
        val saturday = start.plusDays(5)
        assertEquals(start, Plans.followStart(saturday, WeekStart.MONDAY, nextWeek = false))
        assertEquals(start.plusDays(7), Plans.followStart(saturday, WeekStart.MONDAY, nextWeek = true))
        assertEquals(start.minusDays(1), Plans.followStart(saturday, WeekStart.SUNDAY, nextWeek = false))
        // Restarting week 3 in the week of the 7th of December puts week 1 two weeks earlier.
        val today = LocalDate.of(2026, 12, 9)
        val newStart = Plans.restartWeek(3, today, WeekStart.MONDAY)
        assertEquals(LocalDate.of(2026, 11, 23), newStart)
        assertEquals(3, Plans.weekOf(newStart, today))
    }

    @Test
    fun occurrences_notFollowed_haveNoState() {
        val list = Plans.occurrences(events, emptyList(), null, start)
        assertEquals(5, list.size)
        assertTrue(list.all { it.state == null && it.date == null })
        // Sorted by week, then day, then events without a day.
        assertEquals(listOf(1L, 2L, 3L, 3L, 4L), list.map { it.event.id })
    }

    @Test
    fun occurrences_states() {
        val wednesdayDate = start.plusDays(2)
        val logs = listOf(EventLog(3, 0, PlanEventStatus.DONE, activityId = 42), EventLog(1, 0, PlanEventStatus.SKIPPED))
        val list = Plans.occurrences(events, logs, start, wednesdayDate)
        val byKey = list.associateBy { it.event.id to it.index }
        assertEquals(OccurrenceState.SKIPPED, byKey[1L to 0]?.state)
        assertEquals(OccurrenceState.TODAY, byKey[2L to 0]?.state)
        assertEquals(wednesdayDate, byKey[2L to 0]?.date)
        assertEquals(OccurrenceState.DONE, byKey[3L to 0]?.state)
        assertEquals(42L, byKey[3L to 0]?.activityId)
        assertEquals(OccurrenceState.DUE, byKey[3L to 1]?.state)
        assertEquals(OccurrenceState.UPCOMING, byKey[4L to 0]?.state)

        val later = Plans.occurrences(events, emptyList(), start, start.plusDays(8)).associateBy { it.event.id to it.index }
        assertEquals(OccurrenceState.MISSED, later[1L to 0]?.state)
        assertEquals(OccurrenceState.MISSED, later[3L to 1]?.state)
        assertEquals(OccurrenceState.DUE, later[4L to 0]?.state)
    }

    @Test
    fun dueToday_offersTodaysDayAndNextOpenPerWeekOccurrence() {
        val list = Plans.occurrences(events, emptyList(), start, start)
        val due = Plans.dueToday(list)
        assertEquals(listOf(1L to 0, 3L to 0), due.map { it.event.id to it.index })
        val afterOne = Plans.dueToday(Plans.occurrences(events, listOf(EventLog(3, 0, PlanEventStatus.DONE)), start, start))
        assertEquals(listOf(1L to 0, 3L to 1), afterOne.map { it.event.id to it.index })
        assertEquals("Walk 2/2", Plans.occurrenceTitle(afterOne[1], Locale.ENGLISH))
    }

    @Test
    fun weekProgress() {
        val list = Plans.occurrences(events, listOf(EventLog(2, 0, PlanEventStatus.DONE)), start, start)
        assertEquals(1 to 4, Plans.weekProgress(list, 1))
        assertEquals(0 to 1, Plans.weekProgress(list, 2))
    }

    @Test
    fun calendar_marksDaysAndLabelsWeeks() {
        val occurrences = Plans.occurrences(events, listOf(EventLog(1, 0, PlanEventStatus.DONE, activityId = 7)), start, start)
        val plan = FollowedPlan(9, "Plan", 2, start, occurrences)
        val (days, labels) = PlanCalendar.build(listOf(plan), listOf(start.minusDays(7), start, start.plusDays(7), start.plusDays(14)))
        // Monday was done with an activity, so only Wednesday is marked; events without a day aren't on days.
        assertEquals(setOf(start.plusDays(2)), days.keys)
        assertEquals(listOf(1, 2), labels.values.flatten().map { it.week })
        assertEquals(1, labels[start]?.single()?.done)
        assertEquals(4, labels[start]?.single()?.total)
        assertNull(labels[start.minusDays(7)])
    }

    @Test
    fun linkCandidates_sameTypeFirstThenClosestToPlannedDay() {
        val zone = java.time.ZoneOffset.UTC
        fun at(date: LocalDate) = date.atTime(12, 0).toInstant(zone).toEpochMilli()
        // (id, type, day)
        val items = listOf(
            Triple(1, ActivityType.WALK, start.plusDays(2)),
            Triple(2, ActivityType.RUN, start.plusDays(4)),
            Triple(3, ActivityType.RUN, start.plusDays(3)),
            Triple(4, ActivityType.RUN, start.minusDays(3)),
        )
        val occurrence = Plans.occurrences(listOf(wednesday), emptyList(), start, start).single()
        val week = Plans.linkCandidates(items, occurrence, zone, onlyItsWeek = true, type = { it.second }, startTime = { at(it.third) })
        assertEquals(listOf(3, 2, 1), week.map { it.first })
        val all = Plans.linkCandidates(items, occurrence, zone, onlyItsWeek = false, type = { it.second }, startTime = { at(it.third) })
        assertEquals(listOf(3, 2, 4, 1), all.map { it.first })
    }

    @Test
    fun beginner5k_isNineWeeksOfThreeSessions() {
        val template = PlanTemplates.BEGINNER_5K
        assertEquals(9, template.weeks.size)
        assertTrue(template.weeks.all { week -> week.sumOf { it.timesPerWeek } == 3 })
        val last = template.weeks.last().single().sections
        assertEquals(listOf(PlanTemplates.WARM_UP, PlanTemplates.RUN, PlanTemplates.COOL_DOWN), last.map { it.type })
        assertEquals(1800, last[1].seconds)
        // Week 1: 8 × (60 s run + 90 s walk) between the warm-up and cool-down.
        assertEquals(18, template.weeks[0].single().sections.size)
    }

    @Test
    fun movedDay_showsSuggestion() {
        val moved = EventSchedule.OnDay(DayOfWeek.TUESDAY, 7 * 60 + 30, suggested = DayOfWeek.MONDAY)
        assertEquals("Tuesday 07:30 (suggested Monday)", Plans.scheduleText(moved, Locale.ENGLISH))
        assertFalse(EventSchedule.OnDay(DayOfWeek.MONDAY).moved)
    }

    @Test
    fun planDays_codecAndHelpers() {
        val choices = mapOf(DayOfWeek.MONDAY to DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY to DayOfWeek.WEDNESDAY)
        assertEquals("1=2", PlanDays.encode(choices))
        assertNull(PlanDays.encode(mapOf(DayOfWeek.MONDAY to DayOfWeek.MONDAY)))
        assertEquals(mapOf(DayOfWeek.MONDAY to DayOfWeek.TUESDAY, DayOfWeek.SUNDAY to DayOfWeek.SATURDAY), PlanDays.decode("1=2, 7=6,x=1,9=1"))
        assertTrue(PlanDays.decode(null).isEmpty())
        assertEquals(DayOfWeek.TUESDAY, PlanDays.dayFor(DayOfWeek.MONDAY, choices))
        assertEquals(DayOfWeek.FRIDAY, PlanDays.dayFor(DayOfWeek.FRIDAY, choices))
        val days = listOf(DayOfWeek.MONDAY, DayOfWeek.SUNDAY, DayOfWeek.MONDAY)
        assertEquals(listOf(DayOfWeek.SUNDAY to 1, DayOfWeek.MONDAY to 2), PlanDays.suggested(days, DayOfWeek.SUNDAY))
        assertEquals(listOf(DayOfWeek.MONDAY to 2, DayOfWeek.SUNDAY to 1), PlanDays.suggested(days, DayOfWeek.MONDAY))
        val both = listOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.FRIDAY)
        assertEquals(setOf(DayOfWeek.TUESDAY), PlanDays.sharedDays(both, choices))
        assertTrue(PlanDays.sharedDays(both, emptyMap()).isEmpty())
    }

    @Test
    fun timesAWeek_groupedOnce() {
        val today = start.plusDays(3)
        val logs = listOf(EventLog(3, 0, PlanEventStatus.DONE, activityId = 1))
        val groups = Plans.byEvent(Plans.occurrences(events, logs, start, today))
        assertEquals(listOf(1L, 2L, 3L, 4L), groups.map { it.first().event.id })
        val twiceGroup = groups[2]
        assertEquals(listOf(0, 1), twiceGroup.map { it.index })
        assertEquals(OccurrenceState.DUE, Plans.groupState(twiceGroup))
        assertEquals(1, Plans.nextInGroup(twiceGroup).index)
        val allDone = listOf(EventLog(3, 0, PlanEventStatus.DONE), EventLog(3, 1, PlanEventStatus.SKIPPED))
        val doneGroup = Plans.byEvent(Plans.occurrences(events, allDone, start, today))[2]
        assertEquals(OccurrenceState.DONE, Plans.groupState(doneGroup))
        assertEquals(0, Plans.nextInGroup(doneGroup).index)
        assertNull(Plans.groupState(Plans.byEvent(Plans.occurrences(events, emptyList(), null, today))[2]))
    }
}