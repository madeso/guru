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

/** An activity's state in Health Connect, including whether an imported workout's route was requested. */
enum class HealthStatus(val label: String) {
    NOT_SHARED("Not in Health Connect"),
    SHARED("Shared"),
    SYNC_FAILED("Sync failed"),
    IMPORTED_WITH_ROUTE("Imported with route"),
    ROUTE_NOT_REQUESTED("Imported, route not requested"),
    ROUTE_NOT_SHARED("Imported, route requested but not shared"),
    ;

    companion object {
        /**
         * [direction] and [status] are the stored sync row's values (null without a row); an imported
         * activity's route state depends on whether it [hasPoints] and whether the route was [routeRequested].
         */
        fun of(direction: String?, status: String?, hasPoints: Boolean, routeRequested: Boolean): HealthStatus = when {
            direction == null -> NOT_SHARED
            direction == "IMPORTED" -> when {
                hasPoints -> IMPORTED_WITH_ROUTE
                routeRequested -> ROUTE_NOT_SHARED
                else -> ROUTE_NOT_REQUESTED
            }
            status == "FAILED" -> SYNC_FAILED
            else -> SHARED
        }
    }
}

/**
 * What the activity list shows. Empty [types] or [gearIds] means any; [from] and [to] are the inclusive
 * dates of a [FilterPeriod.CUSTOM] period, either of which may be open. Empty [healthStatuses] and
 * [sources] mean any; a source is the app a workout was imported from, or [ActivityFilters.GURU_SOURCE].
 */
data class ActivityFilter(
    val types: Set<ActivityType> = emptySet(),
    val period: FilterPeriod = FilterPeriod.ANY,
    val from: LocalDate? = null,
    val to: LocalDate? = null,
    val gearIds: Set<Long> = emptySet(),
    val healthStatuses: Set<HealthStatus> = emptySet(),
    val sources: Set<String> = emptySet(),
) {
    /** Number of filter groups in use, for the menu label. */
    val activeCount: Int
        get() = listOf(
            types.isNotEmpty(),
            period != FilterPeriod.ANY,
            gearIds.isNotEmpty(),
            healthStatuses.isNotEmpty(),
            sources.isNotEmpty(),
        ).count { it }

    val isActive: Boolean get() = activeCount > 0
}

object ActivityFilters {
    /** The source of activities recorded in Guru (tracked or imported from GPX) rather than imported from another app. */
    const val GURU_SOURCE = "Guru"

    fun sourceLabel(source: String): String = if (source == GURU_SOURCE) "Recorded in Guru" else "From $source"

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
        healthStatus: (T) -> HealthStatus = { HealthStatus.NOT_SHARED },
        source: (T) -> String = { GURU_SOURCE },
    ): List<T> {
        if (!filter.isActive) return items
        val (first, last) = dateRange(filter, today)
        return items.filter { item ->
            val day = Instant.ofEpochMilli(startTime(item)).atZone(zone).toLocalDate()
            (filter.types.isEmpty() || type(item) in filter.types) &&
                (first == null || !day.isBefore(first)) &&
                (last == null || !day.isAfter(last)) &&
                (filter.gearIds.isEmpty() || gearIds(item).any { it in filter.gearIds }) &&
                (filter.healthStatuses.isEmpty() || healthStatus(item) in filter.healthStatuses) &&
                (filter.sources.isEmpty() || source(item) in filter.sources)
        }
    }
}
