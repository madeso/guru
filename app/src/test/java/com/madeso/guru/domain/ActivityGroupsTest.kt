package com.madeso.guru.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneOffset

class ActivityGroupsTest {
    private data class A(val start: Long, val meters: Double)

    private fun at(text: String) = LocalDateTime.parse(text).toInstant(ZoneOffset.UTC).toEpochMilli()

    @Test
    fun groupsByMonthThenDayKeepingOrder() {
        val items = listOf(
            A(at("2026-11-28T18:00"), 5_000.0),
            A(at("2026-11-28T07:00"), 3_000.0),
            A(at("2026-11-02T07:00"), 1_000.0),
            A(at("2026-10-31T23:30"), 2_000.0),
        )
        val rows = ActivityGroups.group(items, ZoneOffset.UTC, { it.start }, { it.meters })
        assertEquals(
            listOf(
                ActivityListRow.MonthHeader(YearMonth.of(2026, 11), GroupTotals(3, 9_000.0)),
                ActivityListRow.DayHeader(LocalDate.of(2026, 11, 28), GroupTotals(2, 8_000.0)),
                ActivityListRow.Item(items[0], LocalDate.of(2026, 11, 28)),
                ActivityListRow.Item(items[1], LocalDate.of(2026, 11, 28)),
                ActivityListRow.DayHeader(LocalDate.of(2026, 11, 2), GroupTotals(1, 1_000.0)),
                ActivityListRow.Item(items[2], LocalDate.of(2026, 11, 2)),
                ActivityListRow.MonthHeader(YearMonth.of(2026, 10), GroupTotals(1, 2_000.0)),
                ActivityListRow.DayHeader(LocalDate.of(2026, 10, 31), GroupTotals(1, 2_000.0)),
                ActivityListRow.Item(items[3], LocalDate.of(2026, 10, 31)),
            ),
            rows,
        )
    }

    @Test
    fun daysFollowTheGivenZone() {
        // 23:30 UTC on Oct 31 is already Nov 1 one hour east.
        val items = listOf(A(at("2026-10-31T23:30"), 0.0))
        val rows = ActivityGroups.group(items, ZoneOffset.ofHours(1), { it.start }, { it.meters })
        assertEquals(LocalDate.of(2026, 11, 1), rows.last().day)
        assertEquals(YearMonth.of(2026, 11), rows.first().month)
    }

    @Test
    fun emptyListHasNoHeaders() {
        assertEquals(emptyList<ActivityListRow<A>>(), ActivityGroups.group(emptyList<A>(), ZoneOffset.UTC, { it.start }, { it.meters }))
    }
}
