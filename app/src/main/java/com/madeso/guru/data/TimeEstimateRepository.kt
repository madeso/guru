package com.madeso.guru.data

import com.madeso.guru.data.db.TimeEstimateBreakEntity
import com.madeso.guru.data.db.TimeEstimateDao
import com.madeso.guru.data.db.TimeEstimateProfileEntity
import com.madeso.guru.data.db.TimeEstimateProfileWithBreaks
import com.madeso.guru.domain.BreakBasis
import com.madeso.guru.domain.BreakRepeat
import com.madeso.guru.domain.PlannedBreak
import com.madeso.guru.domain.TimeEstimateProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** The user's time estimation profiles, sorted by name, with their breaks in order. */
class TimeEstimateRepository(private val dao: TimeEstimateDao) {
    fun observeAll(): Flow<List<TimeEstimateProfile>> = dao.observeAll().map { list -> list.map { it.toDomain() } }

    suspend fun get(id: Long): TimeEstimateProfile? = dao.get(id)?.toDomain()

    /** Inserts [profile] when its id is 0, otherwise updates it; its breaks replace the stored ones. Returns its id. */
    suspend fun save(profile: TimeEstimateProfile): Long =
        dao.save(
            TimeEstimateProfileEntity(profile.id, profile.name, profile.icon, profile.speedMetersPerSecond),
            profile.breaks.map { TimeEstimateBreakEntity(profileId = 0, position = 0, repeat = it.repeat.name, basis = it.basis.name, amount = it.amount, lengthSeconds = it.lengthSeconds) },
        )

    suspend fun addAll(profiles: List<TimeEstimateProfile>) = profiles.forEach { save(it.copy(id = 0)) }

    suspend fun delete(id: Long) = dao.delete(id)

    private fun TimeEstimateProfileWithBreaks.toDomain() = TimeEstimateProfile(
        id = profile.id,
        name = profile.name,
        icon = profile.icon,
        speedMetersPerSecond = profile.speedMetersPerSecond,
        breaks = breaks.sortedBy { it.position }.map { b ->
            PlannedBreak(
                repeat = BreakRepeat.entries.firstOrNull { it.name == b.repeat } ?: BreakRepeat.FIXED,
                basis = BreakBasis.entries.firstOrNull { it.name == b.basis } ?: BreakBasis.TIME,
                amount = b.amount,
                lengthSeconds = b.lengthSeconds,
            )
        },
    )
}
