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

/** A filter option's state: no effect, keep only matching activities, or drop matching activities. */
enum class TriState {
    ANY,
    INCLUDE,
    EXCLUDE,
    ;

    /** The next state when the option is tapped. */
    fun next(): TriState = entries[(ordinal + 1) % entries.size]
}

/**
 * Include and exclude choices for one group of options. An activity passes when it has an included value (or
 * nothing is included) and no excluded value.
 */
data class TriFilter<T>(val include: Set<T> = emptySet(), val exclude: Set<T> = emptySet()) {
    val isActive: Boolean get() = include.isNotEmpty() || exclude.isNotEmpty()

    fun state(value: T): TriState = when (value) {
        in include -> TriState.INCLUDE
        in exclude -> TriState.EXCLUDE
        else -> TriState.ANY
    }

    fun with(value: T, state: TriState): TriFilter<T> = when (state) {
        TriState.ANY -> TriFilter(include - value, exclude - value)
        TriState.INCLUDE -> TriFilter(include + value, exclude - value)
        TriState.EXCLUDE -> TriFilter(include - value, exclude + value)
    }

    /** Moves [value] to its next state: don't care, include, exclude, don't care. */
    fun cycle(value: T): TriFilter<T> = with(value, state(value).next())

    fun matches(value: T): Boolean = (include.isEmpty() || value in include) && value !in exclude

    /** For items with several values (e.g. gear): any included value, and none excluded. */
    fun matchesAny(values: Set<T>): Boolean =
        (include.isEmpty() || values.any { it in include }) && values.none { it in exclude }
}

/**
 * What the activity list shows. [from] and [to] are the inclusive dates of a [FilterPeriod.CUSTOM] period,
 * either of which may be open. A source is the app a workout was imported from, or [ActivityFilters.GURU_SOURCE].
 */
data class ActivityFilter(
    val types: TriFilter<ActivityType> = TriFilter(),
    val period: FilterPeriod = FilterPeriod.ANY,
    val from: LocalDate? = null,
    val to: LocalDate? = null,
    val gearIds: TriFilter<Long> = TriFilter(),
    val healthStatuses: TriFilter<HealthStatus> = TriFilter(),
    val sources: TriFilter<String> = TriFilter(),
) {
    /** Number of filter groups in use, for the menu label. */
    val activeCount: Int
        get() = listOf(
            types.isActive,
            period != FilterPeriod.ANY,
            gearIds.isActive,
            healthStatuses.isActive,
            sources.isActive,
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

    /** The items matching [filter]. */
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
            filter.types.matches(type(item)) &&
                (first == null || !day.isBefore(first)) &&
                (last == null || !day.isAfter(last)) &&
                filter.gearIds.matchesAny(gearIds(item)) &&
                filter.healthStatuses.matches(healthStatus(item)) &&
                filter.sources.matches(source(item))
        }
    }
}
