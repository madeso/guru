package com.madeso.guru.data

import com.madeso.guru.data.db.GearDao
import com.madeso.guru.data.db.GearEntity
import com.madeso.guru.data.db.GearUsage
import com.madeso.guru.domain.ActivityType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class GearRepository(private val dao: GearDao) {
    fun observeUsage(): Flow<List<GearUsage>> = dao.observeUsage()

    /** Gear ids used by each activity. */
    fun observeGearByActivity(): Flow<Map<Long, Set<Long>>> = dao.observeLinks()
        .map { links -> links.groupBy({ it.activityId }, { it.gearId }).mapValues { it.value.toSet() } }

    fun observeForActivity(activityId: Long): Flow<List<GearUsage>> = dao.observeUsageForActivity(activityId)

    suspend fun gearIdsFor(activityId: Long): List<Long> = dao.getGearIds(activityId)

    suspend fun lastUsedFor(type: ActivityType): List<Long> = dao.lastGearIdsForType(type.name)

    /** Inserts [gear] when its id is 0, otherwise updates it. */
    suspend fun save(gear: GearEntity): Long =
        if (gear.id == 0L) dao.insert(gear) else gear.id.also { dao.update(gear) }

    suspend fun setRetired(id: Long, retired: Boolean) = dao.setRetired(id, retired)

    suspend fun delete(id: Long) = dao.delete(id)

    suspend fun deleteAll() = dao.deleteAll()

    suspend fun setActivityGear(activityId: Long, gearIds: Collection<Long>) = dao.setActivityGear(activityId, gearIds)
}
