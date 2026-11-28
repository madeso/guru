package com.madeso.guru.domain

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** Count and distance of the activities under a header. */
data class GroupTotals(val count: Int, val distanceMeters: Double)

/**
 * A row of the grouped activity list. Every row knows its [month] and, below a day header, its [day], so the
 * list can show which month and day the topmost visible row belongs to.
 */
sealed interface ActivityListRow<out T> {
    val month: YearMonth
    val day: LocalDate?

    data class MonthHeader(override val month: YearMonth, val totals: GroupTotals) : ActivityListRow<Nothing> {
        override val day: LocalDate? get() = null
    }

    data class DayHeader(override val day: LocalDate, val totals: GroupTotals) : ActivityListRow<Nothing> {
        override val month: YearMonth get() = YearMonth.from(day)
    }

    data class Item<T>(val item: T, override val day: LocalDate) : ActivityListRow<T> {
        override val month: YearMonth get() = YearMonth.from(day)
    }
}

object ActivityGroups {
    /**
     * Splits [items] (sorted by start time, either direction) into month and day groups, each starting with
     * a header. Days are local days in [zone].
     */
    fun <T> group(
        items: List<T>,
        zone: ZoneId,
        startTime: (T) -> Long,
        distanceMeters: (T) -> Double,
    ): List<ActivityListRow<T>> {
        val byDay = items.groupBy { Instant.ofEpochMilli(startTime(it)).atZone(zone).toLocalDate() }
        val byMonth = byDay.entries.groupBy { YearMonth.from(it.key) }
        fun totals(list: List<T>) = GroupTotals(list.size, list.sumOf(distanceMeters))
        return buildList {
            for ((month, days) in byMonth) {
                add(ActivityListRow.MonthHeader(month, totals(days.flatMap { it.value })))
                for ((day, dayItems) in days) {
                    add(ActivityListRow.DayHeader(day, totals(dayItems)))
                    dayItems.forEach { add(ActivityListRow.Item(it, day)) }
                }
            }
        }
    }
}
