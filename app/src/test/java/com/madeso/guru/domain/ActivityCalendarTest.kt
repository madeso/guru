package com.madeso.guru.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class ActivityCalendarTest {
    private data class A(val type: ActivityType, val day: LocalDate, val meters: Double = 1_000.0)

    // Wednesday 25 November 2026; weeks start on Monday.
    private val today = LocalDate.of(2026, 11, 25)
    private val monday = LocalDate.of(2026, 11, 23)

    private fun build(items: List<A>, weeks: List<LocalDate>, showGhost: (ActivityType) -> Boolean = { true }) =
        ActivityCalendar.build(
            items,
            weeks,
            weeks.first()..weeks.last().plusDays(6),
            today,
            WeekStart.MONDAY,
            ZoneOffset.UTC,
            type = { it.type },
            startTime = { it.day.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli() },
            distanceMeters = { it.meters },
            durationMs = { 3_600_000 },
            showGhost = showGhost,
        )

    @Test
    fun recentWeeksSurroundThisWeek() {
        val (weeks, range) = ActivityCalendar.period(CalendarMode.RECENT, today, 0, WeekStart.MONDAY, pastWeeks = 3, futureWeeks = 1)
        assertEquals(listOf(monday.minusWeeks(3), monday.minusWeeks(2), monday.minusWeeks(1), monday, monday.plusWeeks(1)), weeks)
        assertEquals(monday.plusWeeks(1).plusDays(6), range.endInclusive)
    }

    @Test
    fun monthCoversWholeWeeks() {
        val (weeks, range) = ActivityCalendar.period(CalendarMode.MONTH, today, 0, WeekStart.MONDAY, 3, 1)
        assertEquals(LocalDate.of(2026, 10, 26), weeks.first())
        assertEquals(LocalDate.of(2026, 11, 30), weeks.last())
        assertEquals(LocalDate.of(2026, 11, 1)..LocalDate.of(2026, 11, 30), range)
        assertEquals(listOf(LocalDate.of(2026, 11, 16)), ActivityCalendar.period(CalendarMode.WEEK, today, -1, WeekStart.MONDAY, 3, 1).first)
    }

    @Test
    fun ghostsRepeatLastWeekFromTodayOn() {
        val items = listOf(
            A(ActivityType.RUN, monday.minusWeeks(1)), // last Monday: today is past Monday, so no ghost this week
            A(ActivityType.WALK, monday.minusWeeks(1).plusDays(2)), // last Wednesday: ghost today
            A(ActivityType.CYCLE, monday.minusWeeks(1).plusDays(4)), // last Friday: ghost on Friday
        )
        val weeks = build(items, listOf(monday, monday.plusWeeks(1)))
        val thisWeek = weeks[0].days
        assertTrue(thisWeek[0].ghosts.isEmpty())
        assertEquals(listOf(ActivityType.WALK), thisWeek[2].ghosts.map { it.type })
        assertEquals(listOf(ActivityType.CYCLE), thisWeek[4].ghosts.map { it.type })
        // Upcoming week: last week's activities on every weekday.
        assertEquals(listOf(ActivityType.RUN), weeks[1].days[0].ghosts.map { it.type })
    }

    @Test
    fun ghostDisappearsOnceTheTypeHappened() {
        val items = listOf(A(ActivityType.WALK, monday.minusWeeks(1).plusDays(2)), A(ActivityType.WALK, today))
        assertTrue(build(items, listOf(monday))[0].days[2].ghosts.isEmpty())
    }

    @Test
    fun ghostSettings() {
        assertTrue(GhostMode.ALL.shows(ActivityType.RUN, setOf(ActivityType.RUN)))
        assertFalse(GhostMode.SOME.shows(ActivityType.RUN, setOf(ActivityType.RUN)))
        assertTrue(GhostMode.SOME.shows(ActivityType.WALK, setOf(ActivityType.RUN)))
        assertFalse(GhostMode.NONE.shows(ActivityType.WALK, emptySet()))
        val items = listOf(A(ActivityType.WALK, monday.minusWeeks(1).plusDays(2)))
        assertTrue(build(items, listOf(monday)) { false }[0].days[2].ghosts.isEmpty())
    }

    @Test
    fun weekSummaryComparesWithTheWeekBefore() {
        val items = listOf(
            A(ActivityType.RUN, monday.minusWeeks(1), 5_000.0),
            A(ActivityType.RUN, monday, 3_000.0),
            A(ActivityType.WALK, monday.plusDays(1), 4_000.0),
        )
        val weeks = build(items, listOf(monday.minusWeeks(2), monday))
        assertNull(weeks[0].previous)
        assertEquals(WeekTotals(2, 7_000.0, 7_200_000), weeks[1].totals)
        assertEquals(5_000.0, weeks[1].previous!!.distanceMeters, 1e-9)
    }
}
