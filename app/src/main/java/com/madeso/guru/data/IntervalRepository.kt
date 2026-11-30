package com.madeso.guru.data

import com.madeso.guru.data.db.ActivityIntervalEntity
import com.madeso.guru.data.db.IntervalDao
import com.madeso.guru.data.db.IntervalProgramEntity
import com.madeso.guru.data.db.IntervalProgramWithSections
import com.madeso.guru.data.db.IntervalSectionEntity
import com.madeso.guru.data.db.IntervalTypeEntity
import com.madeso.guru.domain.IntervalPlan
import com.madeso.guru.domain.PlannedSection
import com.madeso.guru.domain.SectionGoal
import com.madeso.guru.domain.TargetRange
import kotlinx.coroutines.flow.Flow

/** Interval programs, their section types, and the sections done during activities. */
class IntervalRepository(private val dao: IntervalDao) {
    fun observeTypes(): Flow<List<IntervalTypeEntity>> = dao.observeTypes()

    fun observePrograms(): Flow<List<IntervalProgramWithSections>> = dao.observePrograms()

    /** Adds a few common section types the first time intervals are used. */
    suspend fun seedDefaults() {
        if (dao.getTypes().isNotEmpty()) return
        dao.insertTypes(
            listOf(
                IntervalTypeEntity(name = "Warm-up", color = 0xFFFBC02D.toInt(), icon = "directions_walk", prompt = "Warm up"),
                IntervalTypeEntity(name = "Run", color = 0xFFD32F2F.toInt(), icon = "directions_run", prompt = "Run"),
                IntervalTypeEntity(name = "Walk", color = 0xFF7CB342.toInt(), icon = "directions_walk", prompt = "Walk"),
                IntervalTypeEntity(name = "Cool-down", color = 0xFF1976D2.toInt(), icon = "self_improvement", prompt = "Cool down"),
            ),
        )
    }

    suspend fun saveType(type: IntervalTypeEntity): Long = dao.upsertType(type)

    /** Sections of a deleted type keep their place and show as "Section". */
    suspend fun deleteType(id: Long) = dao.deleteType(id)

    suspend fun getProgram(id: Long): IntervalProgramWithSections? = dao.getProgram(id)

    suspend fun saveProgram(program: IntervalProgramEntity, sections: List<IntervalSectionEntity>): Long = dao.saveProgram(program, sections)

    suspend fun deleteProgram(id: Long) = dao.deleteProgram(id)

    /** Removes every interval and section type; the default types come back the next time intervals are used. */
    suspend fun deleteAll() {
        dao.deleteAllPrograms()
        dao.deleteAllTypes()
    }

    /** The interval [id] ready for tracking, with its sections' names, colors and prompts. */
    suspend fun plan(id: Long): IntervalPlan? {
        val program = dao.getProgram(id) ?: return null
        val types = dao.getTypes().associateBy { it.id }
        return toPlan(program, types)
    }

    fun observeActivityIntervals(activityId: Long): Flow<List<ActivityIntervalEntity>> = dao.observeActivityIntervals(activityId)

    suspend fun record(interval: ActivityIntervalEntity) = dao.insertActivityInterval(interval)

    companion object {
        const val UNKNOWN_COLOR = 0xFF9E9E9E.toInt()

        fun goal(section: IntervalSectionEntity): SectionGoal =
            section.distanceMeters?.let { SectionGoal.Distance(it) } ?: SectionGoal.Time(section.durationMs ?: 0)

        fun toPlan(program: IntervalProgramWithSections, types: Map<Long, IntervalTypeEntity>): IntervalPlan = IntervalPlan(
            id = program.program.id,
            name = program.program.name,
            sections = program.sections.sortedBy { it.position }.map { section ->
                val type = section.typeId?.let { types[it] }
                PlannedSection(
                    name = type?.name ?: "Section",
                    color = type?.color ?: UNKNOWN_COLOR,
                    prompt = type?.prompt,
                    goal = goal(section),
                    heartRate = TargetRange(section.minHeartRate?.toDouble(), section.maxHeartRate?.toDouble()),
                    pace = TargetRange(section.minPace, section.maxPace),
                    paceAsSpeed = section.paceAsSpeed,
                )
            },
        )
    }
}
