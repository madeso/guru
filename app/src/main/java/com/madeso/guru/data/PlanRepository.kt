package com.madeso.guru.data

import com.madeso.guru.data.db.IntervalDao
import com.madeso.guru.data.db.IntervalProgramEntity
import com.madeso.guru.data.db.IntervalSectionEntity
import com.madeso.guru.data.db.IntervalTypeEntity
import com.madeso.guru.data.db.PlanDao
import com.madeso.guru.data.db.PlanEntity
import com.madeso.guru.data.db.PlanEventEntity
import com.madeso.guru.data.db.PlanEventLogEntity
import com.madeso.guru.data.db.PlanWithDetails
import com.madeso.guru.domain.ActivityType
import com.madeso.guru.domain.EventLog
import com.madeso.guru.domain.EventSchedule
import com.madeso.guru.domain.IntervalData
import com.madeso.guru.domain.Occurrence
import com.madeso.guru.domain.PlanEventData
import com.madeso.guru.domain.PlanPackage
import com.madeso.guru.domain.PlanTransfer
import com.madeso.guru.domain.SectionData
import com.madeso.guru.domain.SectionTypeData
import com.madeso.guru.domain.SectionTypeMatch
import com.madeso.guru.domain.PlanDays
import com.madeso.guru.domain.PlanEvent
import com.madeso.guru.domain.PlanEventStatus
import com.madeso.guru.domain.PlanTemplate
import com.madeso.guru.domain.Plans
import kotlinx.coroutines.flow.Flow
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.Locale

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

    /**
     * Starts following [planId] with week 1 beginning on [start] and suggested days moved as in [days], or stops
     * when [start] is null; earlier marks are cleared.
     */
    suspend fun follow(planId: Long, start: LocalDate?, days: Map<DayOfWeek, DayOfWeek> = emptyMap()) {
        val plan = dao.getPlan(planId)?.plan ?: return
        dao.deleteAllLogs(planId)
        dao.updatePlan(plan.copy(startEpochDay = start?.toEpochDay(), dayChoices = if (start == null) null else PlanDays.encode(days)))
    }

    /** Moves the suggested days while following, keeping the marks. */
    suspend fun setDays(planId: Long, days: Map<DayOfWeek, DayOfWeek>) {
        val plan = dao.getPlan(planId)?.plan ?: return
        dao.updatePlan(plan.copy(dayChoices = PlanDays.encode(days)))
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

    /** The plan as a [PlanPackage] for exporting, or null when it doesn't exist. */
    suspend fun export(planId: Long, now: Long = System.currentTimeMillis()): PlanPackage? {
        val details = dao.getPlan(planId) ?: return null
        val types = intervalDao.getTypes().associateBy { it.id }
        val events = details.events.sortedWith(compareBy({ it.week }, { it.position })).map { event ->
            val interval = event.intervalProgramId?.let { intervalDao.getProgram(it) }?.let { program ->
                IntervalData(
                    name = program.program.name,
                    description = program.program.description,
                    sections = program.sections.sortedBy { it.position }.map { s ->
                        SectionData(
                            type = s.typeId?.let(types::get)?.let { SectionTypeData(it.name, it.color, it.icon, it.prompt) },
                            durationMs = s.durationMs,
                            distanceMeters = s.distanceMeters,
                            minHeartRate = s.minHeartRate,
                            maxHeartRate = s.maxHeartRate,
                            minPace = s.minPace,
                            maxPace = s.maxPace,
                            paceAsSpeed = s.paceAsSpeed,
                        )
                    },
                )
            }
            PlanEventData(
                week = event.week,
                position = event.position,
                title = event.title,
                type = event.activityType,
                dayOfWeek = event.dayOfWeek,
                timeMinutes = event.timeMinutes,
                timesPerWeek = event.timesPerWeek,
                notes = event.notes,
                interval = interval,
            )
        }
        return PlanPackage(details.plan.name, details.plan.description, details.plan.weeks, events, now)
    }

    /** How the package's section types match the ones on this device. */
    suspend fun matchTypes(pkg: PlanPackage): List<SectionTypeMatch> =
        PlanTransfer.matchTypes(pkg, intervalDao.getTypes().map { it.id to it.name })

    /**
     * Adds [pkg] as a new plan that isn't followed. Each event gets its own hidden interval; section types are
     * reused by name, and missing ones are added.
     */
    suspend fun import(pkg: PlanPackage): Long {
        val typeIds = HashMap<String, Long>()
        for (match in matchTypes(pkg)) {
            val key = match.type.name.trim().lowercase(Locale.ROOT)
            typeIds[key] = match.existingId ?: intervalDao.upsertType(
                IntervalTypeEntity(name = match.type.name.trim(), color = match.type.color, icon = match.type.icon, prompt = match.type.prompt),
            )
        }
        val planId = dao.insertPlan(PlanEntity(name = pkg.name, description = pkg.description, weeks = pkg.weeks.coerceAtLeast(1)))
        for (event in pkg.events) {
            val intervalId = event.interval?.let { interval ->
                val sections = interval.sections.mapIndexed { i, s ->
                    IntervalSectionEntity(
                        position = i,
                        typeId = s.type?.let { typeIds[it.name.trim().lowercase(Locale.ROOT)] },
                        durationMs = s.durationMs,
                        distanceMeters = s.distanceMeters,
                        minHeartRate = s.minHeartRate,
                        maxHeartRate = s.maxHeartRate,
                        minPace = s.minPace,
                        maxPace = s.maxPace,
                        paceAsSpeed = s.paceAsSpeed,
                    )
                }
                intervalDao.saveProgram(IntervalProgramEntity(name = interval.name, description = interval.description, hidden = true), sections)
            }
            dao.insertEvent(
                PlanEventEntity(
                    planId = planId,
                    week = event.week,
                    position = event.position,
                    title = event.title,
                    activityType = event.type,
                    dayOfWeek = event.dayOfWeek,
                    timeMinutes = event.timeMinutes,
                    timesPerWeek = event.timesPerWeek,
                    intervalProgramId = intervalId,
                    notes = event.notes,
                ),
            )
        }
        return planId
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
        /** [event] with its suggested day moved as in [days]. */
        fun toDomain(event: PlanEventEntity, days: Map<DayOfWeek, DayOfWeek> = emptyMap()): PlanEvent = PlanEvent(
            id = event.id,
            week = event.week,
            position = event.position,
            title = event.title,
            type = ActivityType.fromName(event.activityType) ?: ActivityType.fallback,
            schedule = event.dayOfWeek?.takeIf { it in 1..7 }?.let {
                val suggested = DayOfWeek.of(it)
                EventSchedule.OnDay(PlanDays.dayFor(suggested, days), event.timeMinutes, suggested)
            } ?: EventSchedule.PerWeek(event.timesPerWeek.coerceIn(1, Plans.MAX_TIMES_PER_WEEK)),
            intervalId = event.intervalProgramId,
        )

        fun toDomain(log: PlanEventLogEntity): EventLog? =
            PlanEventStatus.entries.firstOrNull { it.name == log.status }?.let { EventLog(log.eventId, log.occurrence, it, log.activityId) }

        fun startOf(plan: PlanEntity): LocalDate? = plan.startEpochDay?.let(LocalDate::ofEpochDay)

        /** Where the plan's suggested days were moved; empty when not followed. */
        fun daysOf(plan: PlanEntity): Map<DayOfWeek, DayOfWeek> = if (plan.startEpochDay == null) emptyMap() else PlanDays.decode(plan.dayChoices)

        /** The plan's occurrences as of [today]. */
        fun occurrences(details: PlanWithDetails, today: LocalDate): List<Occurrence> {
            val days = daysOf(details.plan)
            return Plans.occurrences(
                details.events.map { toDomain(it, days) },
                details.logs.mapNotNull(::toDomain),
                startOf(details.plan),
                today,
            )
        }
    }
}
