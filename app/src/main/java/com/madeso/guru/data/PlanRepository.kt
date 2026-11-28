package com.madeso.guru.data

import com.madeso.guru.data.db.IntervalDao
import com.madeso.guru.data.db.IntervalProgramEntity
import com.madeso.guru.data.db.IntervalSectionEntity
import com.madeso.guru.data.db.PlanDao
import com.madeso.guru.data.db.PlanEntity
import com.madeso.guru.data.db.PlanEventEntity
import com.madeso.guru.data.db.PlanEventLogEntity
import com.madeso.guru.data.db.PlanWithDetails
import com.madeso.guru.domain.ActivityType
import com.madeso.guru.domain.EventLog
import com.madeso.guru.domain.EventSchedule
import com.madeso.guru.domain.Occurrence
import com.madeso.guru.domain.PlanEvent
import com.madeso.guru.domain.PlanEventStatus
import com.madeso.guru.domain.PlanTemplate
import com.madeso.guru.domain.Plans
import kotlinx.coroutines.flow.Flow
import java.time.DayOfWeek
import java.time.LocalDate

/**
 * Training plans: weeks of events, each with its own hidden interval program, and what was done or skipped while
 * following one.
 */
class PlanRepository(private val dao: PlanDao, private val intervalDao: IntervalDao, private val intervals: IntervalRepository) {
    fun observePlans(): Flow<List<PlanWithDetails>> = dao.observePlans()

    fun observePlan(id: Long): Flow<PlanWithDetails?> = dao.observePlan(id)

    suspend fun getPlan(id: Long): PlanWithDetails? = dao.getPlan(id)

    suspend fun createPlan(name: String, description: String, weeks: Int = 1): Long =
        dao.insertPlan(PlanEntity(name = name, description = description, weeks = weeks.coerceAtLeast(1)))

    suspend fun updatePlan(plan: PlanEntity) = dao.updatePlan(plan)

    suspend fun deleteAll() {
        dao.deleteAllPlans()
        cleanupIntervals()
    }

    suspend fun deletePlan(id: Long) {
        dao.deletePlan(id)
        cleanupIntervals()
    }

    /** Starts following [planId] with week 1 beginning on [start], or stops when null; earlier marks are cleared. */
    suspend fun follow(planId: Long, start: LocalDate?) {
        val plan = dao.getPlan(planId)?.plan ?: return
        dao.deleteAllLogs(planId)
        dao.updatePlan(plan.copy(startEpochDay = start?.toEpochDay()))
    }

    /** Clears the marks of [week] and moves the plan so that week 1 begins on [newStart]. */
    suspend fun restartWeek(planId: Long, week: Int, newStart: LocalDate) {
        val details = dao.getPlan(planId) ?: return
        val ids = details.events.filter { it.week == week }.map { it.id }
        if (ids.isNotEmpty()) dao.deleteLogs(ids)
        dao.updatePlan(details.plan.copy(startEpochDay = newStart.toEpochDay()))
    }

    /** Marks an occurrence done or skipped, or clears the mark when [status] is null. */
    suspend fun setStatus(planId: Long, eventId: Long, occurrence: Int, status: PlanEventStatus?, activityId: Long? = null) {
        if (status == null) {
            dao.deleteLog(eventId, occurrence)
        } else {
            dao.upsertLog(
                PlanEventLogEntity(
                    planId = planId,
                    eventId = eventId,
                    occurrence = occurrence,
                    status = status.name,
                    activityId = activityId,
                    at = System.currentTimeMillis(),
                ),
            )
        }
    }

    /**
     * Links an already recorded activity to an occurrence and marks it done. An activity belongs to one occurrence,
     * so a link it had elsewhere moves here (that occurrence opens again).
     */
    suspend fun linkActivity(planId: Long, eventId: Long, occurrence: Int, activityId: Long) {
        dao.unlinkActivity(activityId)
        setStatus(planId, eventId, occurrence, PlanEventStatus.DONE, activityId)
    }

    /** Links a tracked activity to the occurrence it was started for. */
    suspend fun markDone(eventId: Long, occurrence: Int, activityId: Long) {
        val event = dao.getEvent(eventId) ?: return
        setStatus(event.planId, eventId, occurrence, PlanEventStatus.DONE, activityId)
    }

    fun observeLogForActivity(activityId: Long): Flow<PlanEventLogEntity?> = dao.observeLogForActivity(activityId)

    suspend fun getEvent(id: Long): PlanEventEntity? = dao.getEvent(id)

    /** Inserts [event] when its id is 0, otherwise updates it; returns its id. Replaced intervals are removed. */
    suspend fun saveEvent(event: PlanEventEntity): Long {
        val id = if (event.id == 0L) dao.insertEvent(event) else event.id.also { dao.updateEvent(event) }
        cleanupIntervals()
        return id
    }

    suspend fun deleteEvent(id: Long) {
        dao.deleteEvent(id)
        cleanupIntervals()
    }

    suspend fun addWeek(planId: Long) {
        val plan = dao.getPlan(planId)?.plan ?: return
        dao.updatePlan(plan.copy(weeks = plan.weeks + 1))
    }

    /** Removes [week] and its events; later weeks move up. */
    suspend fun deleteWeek(planId: Long, week: Int) {
        val plan = dao.getPlan(planId)?.plan ?: return
        if (plan.weeks <= 1) return
        dao.deleteWeekEvents(planId, week)
        dao.shiftWeeks(planId, week, -1)
        dao.updatePlan(plan.copy(weeks = plan.weeks - 1))
        cleanupIntervals()
    }

    /** Inserts a copy of [week] (with copies of its intervals) right after it. */
    suspend fun duplicateWeek(planId: Long, week: Int) {
        val details = dao.getPlan(planId) ?: return
        dao.shiftWeeks(planId, week, 1)
        for (event in details.events.filter { it.week == week }) {
            dao.insertEvent(event.copy(id = 0, week = week + 1, intervalProgramId = event.intervalProgramId?.let { copyInterval(it) }))
        }
        dao.updatePlan(details.plan.copy(weeks = details.plan.weeks + 1))
    }

    /** A hidden copy of interval [programId] for an event; null when it doesn't exist. */
    suspend fun copyInterval(programId: Long): Long? {
        val program = intervalDao.getProgram(programId) ?: return null
        return intervalDao.saveProgram(program.program.copy(id = 0, hidden = true), program.sections)
    }

    /** Removes event intervals no event uses, e.g. after an event editor was left without saving. */
    suspend fun cleanupIntervals() {
        val orphans = dao.orphanIntervalIds()
        if (orphans.isNotEmpty()) dao.deleteIntervals(orphans)
    }

    /** Creates a plan from [template], with section types looked up by name (missing ones show as "Section"). */
    suspend fun createFromTemplate(template: PlanTemplate): Long {
        intervals.seedDefaults()
        val types = intervalDao.getTypes().associateBy { it.name.lowercase() }
        val planId = createPlan(template.name, template.description, template.weeks.size)
        template.weeks.forEachIndexed { weekIndex, events ->
            events.forEachIndexed { position, event ->
                val sections = event.sections.map {
                    IntervalSectionEntity(position = 0, typeId = types[it.type.lowercase()]?.id, durationMs = it.seconds * 1000L)
                }
                val name = "Week ${weekIndex + 1}" + (event.title?.let { " $it" } ?: "")
                val intervalId = intervalDao.saveProgram(IntervalProgramEntity(name = name, hidden = true), sections)
                dao.insertEvent(
                    PlanEventEntity(
                        planId = planId,
                        week = weekIndex + 1,
                        position = position,
                        title = event.title,
                        activityType = ActivityType.RUN.name,
                        timesPerWeek = event.timesPerWeek,
                        intervalProgramId = intervalId,
                    ),
                )
            }
        }
        return planId
    }

    companion object {
        fun toDomain(event: PlanEventEntity): PlanEvent = PlanEvent(
            id = event.id,
            week = event.week,
            position = event.position,
            title = event.title,
            type = ActivityType.fromName(event.activityType) ?: ActivityType.OTHER,
            schedule = event.dayOfWeek?.takeIf { it in 1..7 }?.let { EventSchedule.OnDay(DayOfWeek.of(it), event.timeMinutes) }
                ?: EventSchedule.PerWeek(event.timesPerWeek.coerceIn(1, Plans.MAX_TIMES_PER_WEEK)),
            intervalId = event.intervalProgramId,
        )

        fun toDomain(log: PlanEventLogEntity): EventLog? =
            PlanEventStatus.entries.firstOrNull { it.name == log.status }?.let { EventLog(log.eventId, log.occurrence, it, log.activityId) }

        fun startOf(plan: PlanEntity): LocalDate? = plan.startEpochDay?.let(LocalDate::ofEpochDay)

        /** The plan's occurrences as of [today]. */
        fun occurrences(details: PlanWithDetails, today: LocalDate): List<Occurrence> = Plans.occurrences(
            details.events.map(::toDomain),
            details.logs.mapNotNull(::toDomain),
            startOf(details.plan),
            today,
        )
    }
}
