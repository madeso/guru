package com.madeso.guru.domain

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import java.time.temporal.WeekFields

/** The first day of a statistics week. Persisted by [name]. */
enum class WeekStart(val label: String, val firstDay: DayOfWeek) {
    SUNDAY("Sunday", DayOfWeek.SUNDAY),
    MONDAY("Monday", DayOfWeek.MONDAY),
    ;

    val lastDay: DayOfWeek get() = firstDay.minus(1)

    /**
     * Week numbering that goes with the start day: ISO 8601 for Monday (week 1 has the year's first Thursday),
     * and the North American scheme for Sunday (week 1 contains 1 January).
     */
    val weekFields: WeekFields
        get() = if (this == MONDAY) WeekFields.ISO else WeekFields.of(DayOfWeek.SUNDAY, 1)

    /** Week number and the year it belongs to (which can differ from the date's year around New Year). */
    fun weekNumber(date: LocalDate): Pair<Int, Int> =
        date.get(weekFields.weekOfWeekBasedYear()) to date.get(weekFields.weekBasedYear())

    companion object {
        /** The choice closest to a region whose weeks start on [firstDayOfWeek]: Sunday, or Monday for any other day. */
        fun forFirstDay(firstDayOfWeek: DayOfWeek): WeekStart = if (firstDayOfWeek == DayOfWeek.SUNDAY) SUNDAY else MONDAY
    }
}

enum class StatsPeriod(val label: String) { WEEK("Week"), MONTH("Month"), YEAR("Year"), ALL("All time") }

/** The parts of a finished activity that usage statistics are built from. */
data class StatsEntry(
    val type: ActivityType,
    val startTime: Long,
    val durationMs: Long,
    val distanceMeters: Double,
    val steps: Int? = null,
    val calories: Double? = null,
)

/** Local dates from [start] (inclusive) to [endExclusive]. */
data class DateRange(val start: LocalDate, val endExclusive: LocalDate) {
    val endInclusive: LocalDate get() = endExclusive.minusDays(1)
    operator fun contains(date: LocalDate): Boolean = !date.isBefore(start) && date.isBefore(endExclusive)
}

data class StatsTotals(
    val activities: Int = 0,
    val distanceMeters: Double = 0.0,
    val durationMs: Long = 0,
    /** Only activities tracked with the step counter contribute steps. */
    val steps: Long = 0,
    val calories: Double = 0.0,
    val activitiesWithSteps: Int = 0,
) {
    operator fun plus(entry: StatsEntry) = StatsTotals(
        activities = activities + 1,
        distanceMeters = distanceMeters + entry.distanceMeters,
        durationMs = durationMs + entry.durationMs,
        steps = steps + (entry.steps ?: 0),
        calories = calories + (entry.calories ?: 0.0),
        activitiesWithSteps = activitiesWithSteps + if (entry.steps != null) 1 else 0,
    )
}

data class TypeStats(val type: ActivityType, val totals: StatsTotals)

data class UsageStats(
    val totals: StatsTotals,
    /** Activity types used in the period, longest distance first (then longest time). */
    val byType: List<TypeStats>,
    /** Local date of the earliest activity in the period, null when there are none. */
    val firstDate: LocalDate?,
)

object UsageStatistics {
    /**
     * The calendar [period] containing [today], moved [offset] periods back (negative) or forward.
     * Null for [StatsPeriod.ALL], which is unbounded.
     */
    fun range(period: StatsPeriod, today: LocalDate, offset: Int, firstDayOfWeek: DayOfWeek): DateRange? = when (period) {
        StatsPeriod.WEEK -> {
            val start = today.with(TemporalAdjusters.previousOrSame(firstDayOfWeek)).plusWeeks(offset.toLong())
            DateRange(start, start.plusWeeks(1))
        }
        StatsPeriod.MONTH -> {
            val start = today.withDayOfMonth(1).plusMonths(offset.toLong())
            DateRange(start, start.plusMonths(1))
        }
        StatsPeriod.YEAR -> {
            val start = today.withDayOfYear(1).plusYears(offset.toLong())
            DateRange(start, start.plusYears(1))
        }
        StatsPeriod.ALL -> null
    }

    /** Sums the entries that started (in [zone]) within [range], or all of them when it is null. */
    fun compute(entries: List<StatsEntry>, range: DateRange?, zone: ZoneId): UsageStats {
        val dated = entries.map { it to Instant.ofEpochMilli(it.startTime).atZone(zone).toLocalDate() }
        val inRange = if (range == null) dated else dated.filter { (_, date) -> date in range }
        val byType = inRange.groupBy { (entry, _) -> entry.type }
            .map { (type, list) -> TypeStats(type, list.fold(StatsTotals()) { acc, (entry, _) -> acc + entry }) }
            .sortedWith(
                compareByDescending<TypeStats> { it.totals.distanceMeters }
                    .thenByDescending { it.totals.durationMs }
                    .thenBy { ActivityType.entries.indexOf(it.type).let { index -> if (index < 0) Int.MAX_VALUE else index } },
            )
        return UsageStats(
            totals = inRange.fold(StatsTotals()) { acc, (entry, _) -> acc + entry },
            byType = byType,
            firstDate = inRange.minOfOrNull { (_, date) -> date },
        )
    }
}
