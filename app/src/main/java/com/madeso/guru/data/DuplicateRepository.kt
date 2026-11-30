package com.madeso.guru.data

import androidx.room.withTransaction
import com.madeso.guru.data.db.ActivityDuplicateEntity
import com.madeso.guru.data.db.GuruDatabase
import com.madeso.guru.data.db.HealthSyncEntity
import com.madeso.guru.data.db.MergedSessionEntity
import com.madeso.guru.domain.MergePart
import com.madeso.guru.domain.MergeSide
import com.madeso.guru.healthconnect.HealthConnectManager
import kotlinx.coroutines.flow.Flow

/**
 * Potential duplicates: workouts imported from Health Connect that look like an activity already in Guru.
 * Nothing changes until the user compares them and either dismisses the mark or merges the two.
 */
class DuplicateRepository(
    private val database: GuruDatabase,
    private val healthConnect: HealthConnectManager,
    private val errorLog: ErrorLogRepository,
) {
    private val dao = database.duplicateDao()
    private val activityDao = database.activityDao()
    private val syncDao = database.healthSyncDao()

    fun observeAll(): Flow<List<ActivityDuplicateEntity>> = dao.observeAll()

    fun observeFor(activityId: Long): Flow<List<ActivityDuplicateEntity>> = dao.observeFor(activityId)

    /** "Not a duplicate": forgets the mark; both activities stay. */
    suspend fun dismiss(a: Long, b: Long) = dao.deletePair(a, b)

    /**
     * Merges [first] and [second] as [choice] says: the [MergePart.BASE] one is kept with the chosen data of
     * the other, which is deleted. Guru's Health Connect copy of the deleted one is removed first, and a
     * deleted import is remembered so importing again doesn't bring it back. Returns an error or null.
     */
    suspend fun merge(first: Long, second: Long, choice: Map<MergePart, MergeSide>): String? {
        val keep = choice[MergePart.BASE] ?: MergeSide.FIRST
        val keptId = if (keep == MergeSide.FIRST) first else second
        val otherId = if (keep == MergeSide.FIRST) second else first
        val kept = activityDao.get(keptId) ?: return "The activity to keep is gone"
        val other = activityDao.get(otherId) ?: return "The activity to merge is gone"
        val otherSync = syncDao.get(otherId)
        if (otherSync?.direction == HealthSyncEntity.EXPORTED) {
            healthConnect.remove(otherId)?.let { return "Couldn't remove the merged activity from Health Connect: $it" }
        }
        fun fromOther(part: MergePart) = (choice[part] ?: keep) != keep
        try {
            database.withTransaction {
                var merged = kept.copy(routeId = kept.routeId ?: other.routeId)
                if (fromOther(MergePart.ROUTE)) {
                    activityDao.deletePoints(keptId)
                    dao.movePoints(otherId, keptId)
                }
                if (fromOther(MergePart.HEART_RATE)) {
                    activityDao.deleteHeartRates(keptId)
                    dao.moveHeartRates(otherId, keptId)
                    merged = merged.copy(avgHeartRate = other.avgHeartRate, maxHeartRate = other.maxHeartRate)
                }
                if (fromOther(MergePart.DISTANCE)) merged = merged.copy(distanceMeters = other.distanceMeters)
                if (fromOther(MergePart.STEPS)) merged = merged.copy(steps = other.steps)
                if (fromOther(MergePart.CALORIES)) merged = merged.copy(calories = other.calories)
                if (fromOther(MergePart.SENSORS)) {
                    merged = merged.copy(ascentMeters = other.ascentMeters, avgCadence = other.avgCadence, maxCadence = other.maxCadence)
                }
                if (fromOther(MergePart.WEATHER)) {
                    dao.deleteWeather(keptId)
                    dao.moveWeather(otherId, keptId)
                }
                activityDao.update(merged)
                dao.copyGear(otherId, keptId)
                if (dao.intervalCount(keptId) == 0) dao.moveIntervals(otherId, keptId)
                if (dao.planLogCount(keptId) == 0) dao.movePlanLogs(otherId, keptId)
                dao.moveMergedSessions(otherId, keptId)
                if (otherSync?.direction == HealthSyncEntity.IMPORTED) {
                    val now = System.currentTimeMillis()
                    listOfNotNull(otherSync.hcSessionId, otherSync.routeSessionId).distinct().forEach {
                        dao.insertMergedSession(MergedSessionEntity(it, keptId, otherSync.sourceApp, now))
                    }
                }
                activityDao.delete(otherId)
            }
        } catch (e: Exception) {
            errorLog.record(SOURCE, e, details = "Merging activity $otherId into $keptId")
            return e.message ?: e.javaClass.simpleName
        }
        healthConnect.onActivityEdited(keptId)
        return null
    }

    private companion object {
        const val SOURCE = "Merge duplicates"
    }
}
