package com.madeso.guru.data

import com.madeso.guru.data.db.ActivityDao
import com.madeso.guru.data.db.ActivityEntity
import com.madeso.guru.data.db.HeartRateSampleEntity
import com.madeso.guru.data.db.TrackPointEntity
import com.madeso.guru.domain.ActivityTrim
import com.madeso.guru.domain.ActivityType
import com.madeso.guru.domain.BodyProfile
import com.madeso.guru.domain.Energy
import com.madeso.guru.domain.Geo
import com.madeso.guru.domain.RoutePoint
import com.madeso.guru.domain.SensorTotals
import com.madeso.guru.domain.TimedPoint
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

fun TrackPointEntity.toRoutePoint() = RoutePoint(latitude, longitude, segment)

/** [currentProfile] supplies body data for calorie estimates of activities recovered after a crash. */
class ActivityRepository(
    private val dao: ActivityDao,
    private val currentProfile: suspend () -> BodyProfile = { BodyProfile() },
) {
    private val lifecycleMutex = Mutex()

    fun observeFinished(): Flow<List<ActivityEntity>> = dao.observeFinished()

    fun observe(id: Long): Flow<ActivityEntity?> = dao.observe(id)

    fun observeForRoute(routeId: Long): Flow<List<ActivityEntity>> = dao.observeForRoute(routeId)

    /** How often each planned route was followed, by route id. */
    fun observeRouteFollowStats(): Flow<Map<Long, com.madeso.guru.domain.RouteFollowStats>> = dao.observeRouteFollowStats().map { rows ->
        rows.associate { it.routeId to com.madeso.guru.domain.RouteFollowStats(it.count, it.lastStart, it.fastestMs) }
    }

    fun observeIdsWithPoints(): Flow<Set<Long>> = dao.observeIdsWithPoints().map { it.toSet() }

    fun observePoints(id: Long): Flow<List<TrackPointEntity>> = dao.observePoints(id)

    suspend fun get(id: Long): ActivityEntity? = dao.get(id)

    suspend fun getPoints(id: Long): List<TrackPointEntity> = dao.getPoints(id)

    suspend fun getFinished(): List<ActivityEntity> = dao.getFinished()

    /** Marks [ids] as having followed [routeId], or no route when null. */
    suspend fun setRoute(ids: List<Long>, routeId: Long?) = dao.setRoute(ids, routeId)

    /** Finishes any orphaned activities (e.g. the process died while tracking) and starts a new one. */
    suspend fun startActivity(type: ActivityType, startTime: Long, routeId: Long? = null): Long = lifecycleMutex.withLock {
        finalizeOrphansLocked()
        dao.insert(
            ActivityEntity(
                type = type,
                startTime = startTime,
                endTime = null,
                durationMs = 0,
                distanceMeters = 0.0,
                routeId = routeId,
            ),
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
            val finished = activity.copy(
                endTime = end,
                distanceMeters = Geo.routeDistanceMeters(points.map { it.toRoutePoint() }),
                avgHeartRate = heartRate.avg,
                maxHeartRate = heartRate.max,
            )
            dao.update(finished.copy(calories = estimateCalories(finished, currentProfile())))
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

    suspend fun updateSteps(id: Long, steps: Int) = dao.updateSteps(id, steps)

    /** Changes the type of an activity being tracked; calories are estimated for it when it finishes. */
    suspend fun setTrackedType(id: Long, type: ActivityType) = dao.updateTypeOnly(id, type)

    /** Stores ascent and cadence so far; written during tracking so they survive the app being killed. */
    suspend fun updateSensorTotals(id: Long, totals: SensorTotals) =
        dao.updateSensorTotals(id, totals.ascentMeters, totals.avgCadence, totals.maxCadence)

    suspend fun finish(
        id: Long,
        endTime: Long,
        durationMs: Long,
        distanceMeters: Double,
        steps: Int?,
        profile: BodyProfile,
        sensors: SensorTotals = SensorTotals(),
    ) {
        val activity = dao.get(id) ?: return
        val heartRate = dao.heartRateSummary(id)
        val finished = activity.copy(
            endTime = endTime,
            durationMs = durationMs,
            distanceMeters = distanceMeters,
            avgHeartRate = heartRate.avg,
            maxHeartRate = heartRate.max,
            steps = steps ?: activity.steps,
            ascentMeters = sensors.ascentMeters ?: activity.ascentMeters,
            avgCadence = sensors.avgCadence ?: activity.avgCadence,
            maxCadence = sensors.maxCadence ?: activity.maxCadence,
        )
        dao.update(finished.copy(calories = estimateCalories(finished, profile)))
    }

    /** Calories for [activity] using its stored heart rate samples where available. */
    suspend fun estimateCalories(activity: ActivityEntity, profile: BodyProfile): Double {
        val samples = dao.getHeartRate(activity.id).map { it.time to it.bpm }
        return Energy.calories(
            activity.type,
            profile,
            activity.durationMs,
            activity.distanceMeters,
            Energy.heartRateEnergy(samples, profile),
        )
    }

    suspend fun delete(id: Long) = dao.delete(id)

    /**
     * Stores an edited GPS track. The distance is scaled by how the length of the drawn path changed, so it stays
     * consistent with how it was measured while tracking (jitter filtering); without an old path it is the new one.
     */
    suspend fun replaceTrack(id: Long, points: List<TrackPointEntity>) {
        val activity = dao.get(id) ?: return
        fun path(list: List<TrackPointEntity>) = ActivityTrim.pathMeters(list.map { TimedPoint(it.time, it.latitude, it.longitude, it.segment) })
        val oldPath = path(dao.getPoints(id))
        val newPath = path(points)
        val distance = if (oldPath > 0) activity.distanceMeters * newPath / oldPath else newPath
        dao.replaceTrack(activity.copy(distanceMeters = distance), points)
    }

    /**
     * Trims a finished activity to [from]..[to]: GPS points and heart rate samples outside are deleted, and
     * duration, distance and steps are scaled to what is kept (see [ActivityTrim]). Calories are estimated
     * again unless [keepCalories] (values from another app), which scales them instead. Returns false when
     * the activity isn't finished or the range is too short.
     */
    suspend fun trim(id: Long, from: Long, to: Long, keepCalories: Boolean): Boolean {
        val activity = dao.get(id) ?: return false
        val end = activity.endTime ?: return false
        val points = dao.getPoints(id).map { TimedPoint(it.time, it.latitude, it.longitude, it.segment) }
        val result = ActivityTrim.trim(activity.startTime, end, activity.durationMs, activity.distanceMeters, points, from, to)
        if (result.end - result.start < ActivityTrim.MIN_LENGTH_MS) return false
        val trimmed = dao.applyTrim(
            activity.copy(
                startTime = result.start,
                endTime = result.end,
                durationMs = result.durationMs,
                distanceMeters = result.distanceMeters,
                steps = activity.steps?.let { Math.round(it * result.activeFraction).toInt() },
                ascentMeters = activity.ascentMeters?.times(result.activeFraction),
                calories = if (keepCalories) activity.calories?.times(result.activeFraction) else activity.calories,
            ),
            result.start,
            result.end,
        )
        if (!keepCalories) dao.update(trimmed.copy(calories = estimateCalories(trimmed, currentProfile())))
        return true
    }

    /**
     * Changes the type of a finished activity. Calories are estimated again with the current profile unless
     * [keepCalories] (for values that came from another app).
     */
    suspend fun updateType(id: Long, type: ActivityType, keepCalories: Boolean) {
        val activity = dao.get(id) ?: return
        if (activity.type == type) return
        val changed = activity.copy(type = type)
        val calories = if (keepCalories) activity.calories else estimateCalories(changed, currentProfile())
        dao.update(changed.copy(calories = calories))
    }

    /** True when an activity starts within [toleranceMs] of [startTime], e.g. the same GPX imported twice. */
    suspend fun existsStartingAt(startTime: Long, toleranceMs: Long = 1_000): Boolean =
        dao.countStartingBetween(startTime - toleranceMs, startTime + toleranceMs) > 0

    /** Stores a finished activity recorded elsewhere; calories are estimated like for tracked ones. */
    suspend fun insertFinished(
        activity: ActivityEntity,
        points: List<TrackPointEntity>,
        heartRate: List<HeartRateSampleEntity>,
        profile: BodyProfile,
    ): Long {
        val bpm = heartRate.map { it.bpm }
        val withHeartRate = activity.copy(
            avgHeartRate = bpm.takeIf { it.isNotEmpty() }?.average()?.let { Math.round(it).toInt() },
            maxHeartRate = bpm.maxOrNull(),
        )
        val calories = Energy.calories(
            activity.type,
            profile,
            activity.durationMs,
            activity.distanceMeters,
            Energy.heartRateEnergy(heartRate.map { it.time to it.bpm }, profile),
        )
        return dao.insertComplete(withHeartRate.copy(calories = calories), points, heartRate)
    }

    suspend fun deleteAll() = dao.deleteAll()
}
