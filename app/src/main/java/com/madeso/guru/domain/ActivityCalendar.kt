package com.madeso.guru.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/** How the activity calendar is laid out. Persisted by [name]. */
enum class CalendarMode(val label: String) {
    WEEK("Week"),

    /** The last few weeks, this week and the next few. */
    RECENT("Recent weeks"),
    MONTH("Month"),
}

/**
 * Which "ghost" activities the calendar shows: last week's activities repeated faded on the same weekday of the
 * current and upcoming weeks, as a reminder of the routine. Persisted by [name].
 */
enum class GhostMode(val label: String) { ALL("All"), SOME("Some"), NONE("None") }

/** Whether a ghost of an activity of [type] is shown. */
fun GhostMode.shows(type: ActivityType, hiddenTypes: Set<ActivityType>): Boolean = when (this) {
    GhostMode.ALL -> true
    GhostMode.SOME -> type !in hiddenTypes
    GhostMode.NONE -> false
}

/** A week's sums for the calendar's summary column. */
data class WeekTotals(val count: Int = 0, val distanceMeters: Double = 0.0, val durationMs: Long = 0)

data class CalendarDay<T>(
    val date: LocalDate,
    val activities: List<T>,
    /** Last week's activities on this weekday, shown faded (only from today on). */
    val ghosts: List<T>,
    /** False for days of another month in month view, which are drawn dimmed. */
    val inPeriod: Boolean,
    val isToday: Boolean,
)

data class CalendarWeek<T>(
    val start: LocalDate,
    val days: List<CalendarDay<T>>,
    val totals: WeekTotals,
    /** The week before, to show the change; null when the week has no activity. */
    val previous: WeekTotals?,
)

object ActivityCalendar {
    const val DEFAULT_PAST_WEEKS = 3
    const val DEFAULT_FUTURE_WEEKS = 1
    val PAST_WEEK_OPTIONS = listOf(1, 2, 3, 4, 6, 8)
    val FUTURE_WEEK_OPTIONS = listOf(0, 1, 2, 3, 4)

    fun weekStart(date: LocalDate, weekStart: WeekStart): LocalDate =
        date.with(TemporalAdjusters.previousOrSame(weekStart.firstDay))

    /**
     * The weeks to show, by their first day, for [mode] moved [offset] steps (weeks, or months in month view)
     * from the one containing [today], with the period's first and last day.
     */
    fun period(
        mode: CalendarMode,
        today: LocalDate,
        offset: Int,
        weekStart: WeekStart,
        pastWeeks: Int,
        futureWeeks: Int,
    ): Pair<List<LocalDate>, ClosedRange<LocalDate>> {
        val thisWeek = weekStart(today, weekStart)
        return when (mode) {
            CalendarMode.WEEK -> {
                val start = thisWeek.plusWeeks(offset.toLong())
                listOf(start) to (start..start.plusDays(6))
            }
            CalendarMode.RECENT -> {
                val first = thisWeek.plusWeeks((offset - pastWeeks).toLong())
                val weeks = List(pastWeeks + 1 + futureWeeks) { first.plusWeeks(it.toLong()) }
                weeks to (weeks.first()..weeks.last().plusDays(6))
            }
            CalendarMode.MONTH -> {
                val firstOfMonth = today.withDayOfMonth(1).plusMonths(offset.toLong())
                val lastOfMonth = firstOfMonth.with(TemporalAdjusters.lastDayOfMonth())
                val first = weekStart(firstOfMonth, weekStart)
                val weeks = generateSequence(first) { it.plusWeeks(1) }.takeWhile { !it.isAfter(lastOfMonth) }.toList()
                weeks to (firstOfMonth..lastOfMonth)
            }
        }
    }

    /**
     * Lays [items] out on [weeks]. Ghosts are last week's activities on the same weekday, shown on days from
     * [today] on that fall in this or a later week, unless [showGhost] says no or a real activity of the same
     * type already happened that day.
     */
    fun <T> build(
        items: List<T>,
        weeks: List<LocalDate>,
        period: ClosedRange<LocalDate>,
        today: LocalDate,
        weekStart: WeekStart,
        zone: ZoneId,
        type: (T) -> ActivityType,
        startTime: (T) -> Long,
        distanceMeters: (T) -> Double,
        durationMs: (T) -> Long,
        showGhost: (ActivityType) -> Boolean,
    ): List<CalendarWeek<T>> {
        val byDay = items.groupBy { Instant.ofEpochMilli(startTime(it)).atZone(zone).toLocalDate() }
        fun totals(start: LocalDate): WeekTotals {
            val list = (0L..6L).flatMap { byDay[start.plusDays(it)].orEmpty() }
            return WeekTotals(list.size, list.sumOf(distanceMeters), list.sumOf(durationMs))
        }
        val thisWeek = weekStart(today, weekStart)
        val lastWeek = thisWeek.minusWeeks(1)
        return weeks.map { start ->
            val days = (0L..6L).map { offset ->
                val date = start.plusDays(offset)
                val real = byDay[date].orEmpty()
                val ghosts = if (!date.isBefore(today) && !start.isBefore(thisWeek)) {
                    // Last week's activity on this weekday, unless that type already happened today.
                    byDay[lastWeek.plusDays(offset)].orEmpty()
                        .filter { showGhost(type(it)) && real.none { r -> type(r) == type(it) } }
                } else {
                    emptyList()
                }
                CalendarDay(date, real, ghosts, inPeriod = date in period, isToday = date == today)
            }
            val weekTotals = totals(start)
            CalendarWeek(start, days, weekTotals, previous = totals(start.minusWeeks(1)).takeIf { weekTotals.count > 0 })
        }
    }
}
