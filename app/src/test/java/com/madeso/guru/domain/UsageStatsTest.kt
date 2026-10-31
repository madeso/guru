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
}
