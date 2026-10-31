package com.madeso.guru.data

import com.madeso.guru.data.db.ActivityDao
import com.madeso.guru.data.db.ActivityEntity
import com.madeso.guru.data.db.HeartRateSampleEntity
import com.madeso.guru.data.db.TrackPointEntity
import com.madeso.guru.domain.ActivityType
import com.madeso.guru.domain.Geo
import com.madeso.guru.domain.RoutePoint
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

fun TrackPointEntity.toRoutePoint() = RoutePoint(latitude, longitude, segment)

class ActivityRepository(private val dao: ActivityDao) {
    private val lifecycleMutex = Mutex()

    fun observeFinished(): Flow<List<ActivityEntity>> = dao.observeFinished()

    fun observe(id: Long): Flow<ActivityEntity?> = dao.observe(id)

    fun observePoints(id: Long): Flow<List<TrackPointEntity>> = dao.observePoints(id)

    suspend fun get(id: Long): ActivityEntity? = dao.get(id)

    suspend fun getPoints(id: Long): List<TrackPointEntity> = dao.getPoints(id)

    suspend fun getFinished(): List<ActivityEntity> = dao.getFinished()

    /** Finishes any orphaned activities (e.g. the process died while tracking) and starts a new one. */
    suspend fun startActivity(type: ActivityType, startTime: Long): Long = lifecycleMutex.withLock {
        finalizeOrphansLocked()
        dao.insert(
            ActivityEntity(type = type, startTime = startTime, endTime = null, durationMs = 0, distanceMeters = 0.0),
        )
    }

    suspend fun finalizeOrphans() = lifecycleMutex.withLock { finalizeOrphansLocked() }

    private suspend fun finalizeOrphansLocked() {
        for (activity in dao.getUnfinished()) {
            val points = dao.getPoints(activity.id)
            val lastHeartRate = dao.getHeartRate(activity.id).lastOrNull()?.time
            val end = maxOf(
                points.lastOrNull()?.time ?: activity.startTime,
                lastHeartRate ?: activity.startTime,
                activity.startTime + activity.durationMs,
            )
            val heartRate = dao.heartRateSummary(activity.id)
            dao.update(
                activity.copy(
                    endTime = end,
                    distanceMeters = Geo.routeDistanceMeters(points.map { it.toRoutePoint() }),
                    avgHeartRate = heartRate.avg,
                    maxHeartRate = heartRate.max,
                ),
            )
        }
    }

    suspend fun addPoint(point: TrackPointEntity) {
        dao.insertPoint(point)
    }

    suspend fun addHeartRate(sample: HeartRateSampleEntity) {
        dao.insertHeartRate(sample)
    }

    fun observeHeartRate(id: Long): Flow<List<HeartRateSampleEntity>> = dao.observeHeartRate(id)

    suspend fun getHeartRate(id: Long): List<HeartRateSampleEntity> = dao.getHeartRate(id)

    suspend fun updateProgress(id: Long, durationMs: Long, distanceMeters: Double) =
        dao.updateProgress(id, durationMs, distanceMeters)

    suspend fun finish(id: Long, endTime: Long, durationMs: Long, distanceMeters: Double) {
        val activity = dao.get(id) ?: return
        val heartRate = dao.heartRateSummary(id)
        dao.update(
            activity.copy(
                endTime = endTime,
                durationMs = durationMs,
                distanceMeters = distanceMeters,
                avgHeartRate = heartRate.avg,
                maxHeartRate = heartRate.max,
            ),
        )
    }

    suspend fun delete(id: Long) = dao.delete(id)

    suspend fun deleteAll() = dao.deleteAll()
}
