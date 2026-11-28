package com.madeso.guru.domain

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/** What the user did with a plan event occurrence. Persisted by [name], so constants must not be renamed. */
enum class PlanEventStatus { DONE, SKIPPED }

/** Where an occurrence stands while following a plan. */
enum class OccurrenceState(val label: String) {
    DONE("Done"),
    SKIPPED("Skipped"),

    /** Its day (or week, for events without a day) has passed. */
    MISSED("Missed"),
    TODAY("Today"),

    /** An event without a day, in the current week. */
    DUE("This week"),
    UPCOMING("Upcoming"),
}

/** When an event happens within its week. */
sealed interface EventSchedule {
    /** On [day], optionally at [timeMinutes] after midnight. */
    data class OnDay(val day: DayOfWeek, val timeMinutes: Int? = null) : EventSchedule

    /** [times] times on any days of the week. */
    data class PerWeek(val times: Int) : EventSchedule
}

data class PlanEvent(
    val id: Long,
    val week: Int,
    val position: Int,
    val title: String?,
    val type: ActivityType,
    val schedule: EventSchedule,
    val intervalId: Long? = null,
)

/** Occurrence [occurrence] of plan event [eventId], e.g. the one an activity is tracked for. */
data class PlanEventRef(val eventId: Long, val occurrence: Int)

data class EventLog(val eventId: Long, val occurrence: Int, val status: PlanEventStatus, val activityId: Long? = null)

/**
 * One time an event is to be done: occurrence [index] of [count] (several for "N times a week"). [date] is the
 * day for events on a weekday; [weekStart], [date] and [state] are null when the plan isn't followed.
 */
data class Occurrence(
    val event: PlanEvent,
    val index: Int,
    val count: Int,
    val weekStart: LocalDate?,
    val date: LocalDate?,
    val state: OccurrenceState?,
    val activityId: Long?,
) {
    val isOpen: Boolean get() = state == OccurrenceState.TODAY || state == OccurrenceState.DUE || state == OccurrenceState.UPCOMING
}

object Plans {
    const val MAX_TIMES_PER_WEEK = 7

    /** The event's title, or e.g. "Monday run" (on a day) or "Run" (N times a week). */
    fun eventTitle(event: PlanEvent, locale: Locale): String = event.title?.takeIf { it.isNotBlank() } ?: when (val s = event.schedule) {
        is EventSchedule.OnDay -> s.day.getDisplayName(TextStyle.FULL, locale).replaceFirstChar { it.titlecase(locale) } +
            " " + event.type.label.lowercase(locale)
        is EventSchedule.PerWeek -> event.type.label
    }

    /** The title with "2/3" for events done several times a week. */
    fun occurrenceTitle(occurrence: Occurrence, locale: Locale): String =
        eventTitle(occurrence.event, locale) + if (occurrence.count > 1) " ${occurrence.index + 1}/${occurrence.count}" else ""

    /** E.g. "Monday", "Monday 07:30", "Once a week" or "3 times a week". */
    fun scheduleText(schedule: EventSchedule, locale: Locale): String = when (schedule) {
        is EventSchedule.OnDay -> schedule.day.getDisplayName(TextStyle.FULL, locale).replaceFirstChar { it.titlecase(locale) } +
            (schedule.timeMinutes?.let { " " + formatTime(it) } ?: "")
        is EventSchedule.PerWeek -> when (schedule.times) {
            1 -> "Once a week"
            2 -> "Twice a week"
            else -> "${schedule.times} times a week"
        }
    }

    fun formatTime(minutes: Int): String = String.format(Locale.ROOT, "%02d:%02d", minutes / 60, minutes % 60)

    /** Parses "7:30" or "07:30" into minutes after midnight. */
    fun parseTime(text: String): Int? {
        val parts = text.trim().split(':', '.')
        if (parts.size != 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        return if (h in 0..23 && m in 0..59) h * 60 + m else null
    }

    fun weekStart(planStart: LocalDate, week: Int): LocalDate = planStart.plusWeeks((week - 1).toLong())

    /** The plan week containing [date]; below 1 before the plan starts, above the plan's weeks after it ends. */
    fun weekOf(planStart: LocalDate, date: LocalDate): Int = Math.floorDiv(ChronoUnit.DAYS.between(planStart, date), 7L).toInt() + 1

    /** The day of [day] in plan week [week]. */
    fun dateOf(planStart: LocalDate, week: Int, day: DayOfWeek): LocalDate {
        val start = weekStart(planStart, week)
        return start.plusDays(((day.value - start.dayOfWeek.value + 7) % 7).toLong())
    }

    fun isFinished(planStart: LocalDate, weeks: Int, today: LocalDate): Boolean = !today.isBefore(planStart.plusWeeks(weeks.toLong()))

    /** The first day of week 1 when following from this week or the next. */
    fun followStart(today: LocalDate, weekStart: WeekStart, nextWeek: Boolean): LocalDate =
        ActivityCalendar.weekStart(today, weekStart).plusWeeks(if (nextWeek) 1 else 0)

    /** The new start of a plan when restarting [week]: that week begins again this week, and later ones move with it. */
    fun restartWeek(week: Int, today: LocalDate, weekStart: WeekStart): LocalDate =
        ActivityCalendar.weekStart(today, weekStart).minusWeeks((week - 1).toLong())

    /** Every occurrence of [events], by week, then day (events without a day last), then position. */
    fun occurrences(events: List<PlanEvent>, logs: List<EventLog>, planStart: LocalDate?, today: LocalDate): List<Occurrence> {
        val byKey = logs.associateBy { it.eventId to it.occurrence }
        return events.flatMap { event ->
            val count = when (val s = event.schedule) {
                is EventSchedule.OnDay -> 1
                is EventSchedule.PerWeek -> s.times.coerceIn(1, MAX_TIMES_PER_WEEK)
            }
            (0 until count).map { index ->
                val log = byKey[event.id to index]
                if (planStart == null) {
                    Occurrence(event, index, count, null, null, null, log?.activityId)
                } else {
                    val weekStart = weekStart(planStart, event.week)
                    val date = (event.schedule as? EventSchedule.OnDay)?.let { dateOf(planStart, event.week, it.day) }
                    Occurrence(event, index, count, weekStart, date, state(log, weekStart, date, today), log?.activityId)
                }
            }
        }.sortedWith(
            compareBy<Occurrence>({ it.event.week })
                .thenBy { (it.event.schedule as? EventSchedule.OnDay)?.let { s -> dayIndex(s.day, it.weekStart) } ?: 7 }
                .thenBy { (it.event.schedule as? EventSchedule.OnDay)?.timeMinutes ?: 0 }
                .thenBy { it.event.position }
                .thenBy { it.index },
        )
    }

    private fun dayIndex(day: DayOfWeek, weekStart: LocalDate?): Int =
        if (weekStart == null) day.value - 1 else (day.value - weekStart.dayOfWeek.value + 7) % 7

    private fun state(log: EventLog?, weekStart: LocalDate, date: LocalDate?, today: LocalDate): OccurrenceState {
        when (log?.status) {
            PlanEventStatus.DONE -> return OccurrenceState.DONE
            PlanEventStatus.SKIPPED -> return OccurrenceState.SKIPPED
            null -> Unit
        }
        if (date != null) {
            return when {
                date.isBefore(today) -> OccurrenceState.MISSED
                date == today -> OccurrenceState.TODAY
                else -> OccurrenceState.UPCOMING
            }
        }
        val weekEnd = weekStart.plusDays(6)
        return when {
            weekEnd.isBefore(today) -> OccurrenceState.MISSED
            weekStart.isAfter(today) -> OccurrenceState.UPCOMING
            else -> OccurrenceState.DUE
        }
    }

    /**
     * Occurrences to offer as start presets today: events on today's weekday, and for events done N times a
     * week the next open occurrence this week.
     */
    fun dueToday(occurrences: List<Occurrence>): List<Occurrence> {
        val today = occurrences.filter { it.state == OccurrenceState.TODAY }
        val due = occurrences.filter { it.state == OccurrenceState.DUE }.groupBy { it.event.id }.values.map { list -> list.minBy { it.index } }
        return today + due
    }

    /**
     * Activities to offer when linking one to [occurrence]: only those in its plan week when [onlyItsWeek] (and the
     * plan is followed), the occurrence's activity type first, then closest to its planned day, then newest.
     */
    fun <T> linkCandidates(
        items: List<T>,
        occurrence: Occurrence,
        zone: ZoneId,
        onlyItsWeek: Boolean,
        type: (T) -> ActivityType,
        startTime: (T) -> Long,
    ): List<T> {
        fun date(item: T): LocalDate = Instant.ofEpochMilli(startTime(item)).atZone(zone).toLocalDate()
        val weekStart = occurrence.weekStart
        val inWeek = if (onlyItsWeek && weekStart != null) {
            items.filter { !date(it).isBefore(weekStart) && !date(it).isAfter(weekStart.plusDays(6)) }
        } else {
            items
        }
        val planned = occurrence.date
        return inWeek.sortedWith(
            compareByDescending<T> { type(it) == occurrence.event.type }
                .thenBy { item -> planned?.let { Math.abs(ChronoUnit.DAYS.between(it, date(item))) } ?: 0L }
                .thenByDescending(startTime),
        )
    }

    /** Done and total occurrences of [week]. */
    fun weekProgress(occurrences: List<Occurrence>, week: Int): Pair<Int, Int> {
        val list = occurrences.filter { it.event.week == week }
        return list.count { it.state == OccurrenceState.DONE } to list.size
    }
}

/** A followed plan, for the calendar. */
data class FollowedPlan(val id: Long, val name: String, val weeks: Int, val start: LocalDate, val occurrences: List<Occurrence>)

/** A planned occurrence on a calendar day. */
data class PlannedDay(val planId: Long, val planName: String, val occurrence: Occurrence)

/** The plan week a calendar week falls in, with its progress. */
data class PlanWeekLabel(val planId: Long, val planName: String, val week: Int, val weeks: Int, val done: Int, val total: Int)

object PlanCalendar {
    /**
     * Planned occurrences by day, and plan week labels by calendar week start, for the calendar [weeks]. Events
     * done N times a week only count in the label. Occurrences done with a tracked activity are left out of the
     * days, since the activity is shown.
     */
    fun build(plans: List<FollowedPlan>, weeks: List<LocalDate>): Pair<Map<LocalDate, List<PlannedDay>>, Map<LocalDate, List<PlanWeekLabel>>> {
        val days = mutableMapOf<LocalDate, MutableList<PlannedDay>>()
        val labels = mutableMapOf<LocalDate, MutableList<PlanWeekLabel>>()
        for (weekStart in weeks) {
            val weekEnd = weekStart.plusDays(6)
            for (plan in plans) {
                // The middle of the calendar week decides, in case the week start setting changed since following.
                val week = Plans.weekOf(plan.start, weekStart.plusDays(3))
                if (week in 1..plan.weeks) {
                    val (done, total) = Plans.weekProgress(plan.occurrences, week)
                    labels.getOrPut(weekStart) { mutableListOf() }.add(PlanWeekLabel(plan.id, plan.name, week, plan.weeks, done, total))
                }
                for (occurrence in plan.occurrences) {
                    val date = occurrence.date ?: continue
                    if (date.isBefore(weekStart) || date.isAfter(weekEnd)) continue
                    if (occurrence.state == OccurrenceState.DONE && occurrence.activityId != null) continue
                    days.getOrPut(date) { mutableListOf() }.add(PlannedDay(plan.id, plan.name, occurrence))
                }
            }
        }
        return days to labels
    }
}
