package com.madeso.guru.data

import com.madeso.guru.data.db.TimeEstimateDao
import com.madeso.guru.data.db.TimeEstimateProfileEntity
import com.madeso.guru.domain.TimeEstimateProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** The user's time estimation profiles, sorted by name. */
class TimeEstimateRepository(private val dao: TimeEstimateDao) {
    fun observeAll(): Flow<List<TimeEstimateProfile>> = dao.observeAll().map { list -> list.map { it.toDomain() } }

    /** Inserts [profile] when its id is 0, otherwise updates it. */
    suspend fun save(profile: TimeEstimateProfile) {
        dao.upsert(profile.toEntity())
    }

    suspend fun addAll(profiles: List<TimeEstimateProfile>) = dao.insertAll(profiles.map { it.copy(id = 0).toEntity() })

    suspend fun delete(id: Long) = dao.delete(id)

    private fun TimeEstimateProfileEntity.toDomain() = TimeEstimateProfile(
        id, name, icon, speedMetersPerSecond, breakEveryMinutes, timeBreakSeconds,
        breakEveryMeters, distanceBreakSeconds, fixedBreaks, fixedBreakSeconds,
    )

    private fun TimeEstimateProfile.toEntity() = TimeEstimateProfileEntity(
        id, name, icon, speedMetersPerSecond, breakEveryMinutes, timeBreakSeconds,
        breakEveryMeters, distanceBreakSeconds, fixedBreaks, fixedBreakSeconds,
    )
}
