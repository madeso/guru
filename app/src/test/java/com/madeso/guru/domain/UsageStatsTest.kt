package com.madeso.guru.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class UsageStatsTest {
    private val zone = ZoneId.of("Europe/Stockholm")
    private val today = LocalDate.of(2026, 10, 31) // a Saturday

    private fun entry(type: ActivityType, at: LocalDateTime, meters: Double, steps: Int? = null) =
        StatsEntry(type, at.atZone(zone).toInstant().toEpochMilli(), 60_000, meters, steps, 10.0)

    @Test
    fun range_followsCalendarPeriodsAndWeekStart() {
        assertEquals(
            DateRange(LocalDate.of(2026, 10, 26), LocalDate.of(2026, 11, 2)),
            UsageStatistics.range(StatsPeriod.WEEK, today, 0, DayOfWeek.MONDAY),
        )
        assertEquals(
            DateRange(LocalDate.of(2026, 10, 25), LocalDate.of(2026, 11, 1)),
            UsageStatistics.range(StatsPeriod.WEEK, today, 0, DayOfWeek.SUNDAY),
        )
        assertEquals(
            DateRange(LocalDate.of(2026, 9, 1), LocalDate.of(2026, 10, 1)),
            UsageStatistics.range(StatsPeriod.MONTH, today, -1, DayOfWeek.MONDAY),
        )
        assertEquals(
            DateRange(LocalDate.of(2025, 1, 1), LocalDate.of(2026, 1, 1)),
            UsageStatistics.range(StatsPeriod.YEAR, today, -1, DayOfWeek.MONDAY),
        )
        assertNull(UsageStatistics.range(StatsPeriod.ALL, today, 0, DayOfWeek.MONDAY))
    }

    @Test
    fun compute_filtersByLocalStartDateAndGroupsByType() {
        val entries = listOf(
            entry(ActivityType.WALK, LocalDateTime.of(2026, 10, 26, 0, 30), 2_000.0, steps = 2_500),
            entry(ActivityType.RUN, LocalDateTime.of(2026, 10, 28, 7, 0), 5_000.0, steps = 4_000),
            entry(ActivityType.WALK, LocalDateTime.of(2026, 11, 1, 23, 30), 1_000.0),
            entry(ActivityType.RUN, LocalDateTime.of(2026, 10, 25, 23, 59), 10_000.0),
        )
        val week = UsageStatistics.range(StatsPeriod.WEEK, today, 0, DayOfWeek.MONDAY)
        val stats = UsageStatistics.compute(entries, week, zone)

        assertEquals(3, stats.totals.activities)
        assertEquals(8_000.0, stats.totals.distanceMeters, 0.0)
        assertEquals(180_000, stats.totals.durationMs)
        assertEquals(6_500, stats.totals.steps)
        assertEquals(2, stats.totals.activitiesWithSteps)
        assertEquals(30.0, stats.totals.calories, 0.0)
        assertEquals(listOf(ActivityType.RUN, ActivityType.WALK), stats.byType.map { it.type })
        assertEquals(3_000.0, stats.byType[1].totals.distanceMeters, 0.0)
        assertEquals(LocalDate.of(2026, 10, 26), stats.firstDate)

        val all = UsageStatistics.compute(entries, null, zone)
        assertEquals(4, all.totals.activities)
        assertEquals(LocalDate.of(2026, 10, 25), all.firstDate)
    }

    @Test
    fun weekStart() {
        assertEquals(DayOfWeek.SATURDAY, WeekStart.SUNDAY.lastDay)
        assertEquals(DayOfWeek.SUNDAY, WeekStart.MONDAY.lastDay)
        assertEquals(WeekStart.SUNDAY, WeekStart.forFirstDay(DayOfWeek.SUNDAY))
        assertEquals(WeekStart.MONDAY, WeekStart.forFirstDay(DayOfWeek.MONDAY))
        // Viewed on Wednesday 2026-11-25: a week starting Monday runs Mon 23rd-Sun 29th, one starting Sunday Sun 22nd-Sat 28th.
        val monday = UsageStatistics.range(StatsPeriod.WEEK, LocalDate.of(2026, 11, 25), 0, WeekStart.MONDAY.firstDay)!!
        assertEquals(LocalDate.of(2026, 11, 23), monday.start)
        assertEquals(LocalDate.of(2026, 11, 29), monday.endInclusive)
        val sunday = UsageStatistics.range(StatsPeriod.WEEK, LocalDate.of(2026, 11, 25), 0, WeekStart.SUNDAY.firstDay)!!
        assertEquals(LocalDate.of(2026, 11, 22), sunday.start)
        assertEquals(LocalDate.of(2026, 11, 28), sunday.endInclusive)
    }

    @Test
    fun weekNumbersFollowTheWeekStart() {
        // Monday: ISO weeks. 2026 starts on a Thursday, so it has 53 of them.
        assertEquals(48 to 2026, WeekStart.MONDAY.weekNumber(LocalDate.of(2026, 11, 23)))
        assertEquals(53 to 2026, WeekStart.MONDAY.weekNumber(LocalDate.of(2026, 12, 31)))
        assertEquals(1 to 2026, WeekStart.MONDAY.weekNumber(LocalDate.of(2025, 12, 29)))
        // Sunday: week 1 holds 1 January, so the last days of 2026 are already week 1 of 2027.
        assertEquals(48 to 2026, WeekStart.SUNDAY.weekNumber(LocalDate.of(2026, 11, 22)))
        assertEquals(1 to 2027, WeekStart.SUNDAY.weekNumber(LocalDate.of(2026, 12, 31)))
    }
}
