package com.madeso.guru.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Time periods the activity list can be narrowed to. Persisted by [name] in saved state. */
enum class FilterPeriod(val label: String) {
    ANY("Any time"),
    LAST_7_DAYS("Last 7 days"),
    LAST_30_DAYS("Last 30 days"),
    THIS_MONTH("This month"),
    THIS_YEAR("This year"),
    CUSTOM("Custom dates"),
}

/**
 * What the activity list shows. Empty [types] or [gearIds] means any; [from] and [to] are the inclusive
 * dates of a [FilterPeriod.CUSTOM] period, either of which may be open.
 */
data class ActivityFilter(
    val types: Set<ActivityType> = emptySet(),
    val period: FilterPeriod = FilterPeriod.ANY,
    val from: LocalDate? = null,
    val to: LocalDate? = null,
    val gearIds: Set<Long> = emptySet(),
) {
    /** Number of filter groups in use, for the menu label. */
    val activeCount: Int
        get() = listOf(types.isNotEmpty(), period != FilterPeriod.ANY, gearIds.isNotEmpty()).count { it }

    val isActive: Boolean get() = activeCount > 0
}

object ActivityFilters {
    /** Inclusive first and last day of [filter]'s period; null ends are open. */
    fun dateRange(filter: ActivityFilter, today: LocalDate): Pair<LocalDate?, LocalDate?> = when (filter.period) {
        FilterPeriod.ANY -> null to null
        FilterPeriod.LAST_7_DAYS -> today.minusDays(6) to today
        FilterPeriod.LAST_30_DAYS -> today.minusDays(29) to today
        FilterPeriod.THIS_MONTH -> today.withDayOfMonth(1) to today
        FilterPeriod.THIS_YEAR -> today.withDayOfYear(1) to today
        FilterPeriod.CUSTOM -> filter.from to filter.to
    }

    /** The items matching [filter]; an item matches the gear filter when it used any of the chosen gear. */
    fun <T> apply(
        items: List<T>,
        filter: ActivityFilter,
        zone: ZoneId,
        today: LocalDate,
        type: (T) -> ActivityType,
        startTime: (T) -> Long,
        gearIds: (T) -> Set<Long>,
    ): List<T> {
        if (!filter.isActive) return items
        val (first, last) = dateRange(filter, today)
        return items.filter { item ->
            val day = Instant.ofEpochMilli(startTime(item)).atZone(zone).toLocalDate()
            (filter.types.isEmpty() || type(item) in filter.types) &&
                (first == null || !day.isBefore(first)) &&
                (last == null || !day.isAfter(last)) &&
                (filter.gearIds.isEmpty() || gearIds(item).any { it in filter.gearIds })
        }
    }
}
