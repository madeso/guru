package com.madeso.guru.data

import androidx.room.withTransaction
import com.madeso.guru.data.db.ActivityIntervalEntity
import com.madeso.guru.data.db.ActivityWeatherEntity
import com.madeso.guru.data.db.GearEntity
import com.madeso.guru.data.db.GuruDatabase
import com.madeso.guru.data.db.HeartRateSampleEntity
import com.madeso.guru.data.db.RouteEntity
import com.madeso.guru.data.db.TrackPointEntity
import com.madeso.guru.domain.ActivityImportPlan
import com.madeso.guru.domain.ActivityPackage
import com.madeso.guru.domain.ActivityTransfer
import com.madeso.guru.domain.ExistingGear
import com.madeso.guru.domain.ExistingRoute
import com.madeso.guru.domain.Geo
import com.madeso.guru.domain.LatLon
import com.madeso.guru.domain.RouteSegments
import com.madeso.guru.domain.TransferActivity
import com.madeso.guru.domain.TransferGear
import com.madeso.guru.domain.TransferHeartRate
import com.madeso.guru.domain.TransferInterval
import com.madeso.guru.domain.TransferPoint
import com.madeso.guru.domain.TransferRoute
import com.madeso.guru.domain.TransferWeather
import com.madeso.guru.data.db.ActivityEntity
import kotlinx.coroutines.flow.first

/** Reads a whole activity into an [ActivityPackage] and stores packages as new activities. */
class ActivityTransferRepository(
    private val database: GuruDatabase,
    private val routes: RouteRepository,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val activityDao = database.activityDao()
    private val gearDao = database.gearDao()
    private val intervalDao = database.intervalDao()
    private val weatherDao = database.weatherDao()
    private val routeDao = database.routeDao()

    /** Everything stored for [activityId]; null when it doesn't exist or is still being tracked. */
    suspend fun load(activityId: Long): ActivityPackage? {
        val a = activityDao.get(activityId) ?: return null
        val endTime = a.endTime ?: return null
        val gearIds = gearDao.getGearIds(activityId).toSet()
        val gear = if (gearIds.isEmpty()) emptyList() else gearDao.observeUsage().first().map { it.gear }.filter { it.id in gearIds }
        val route = a.routeId?.let { id ->
            routes.get(id)?.let { planned -> TransferRoute(planned.name, routes.getSegments(id)) }
        }
        return ActivityPackage(
            activity = TransferActivity(
                type = a.type,
                startTime = a.startTime,
                endTime = endTime,
                durationMs = a.durationMs,
                distanceMeters = a.distanceMeters,
                avgHeartRate = a.avgHeartRate,
                maxHeartRate = a.maxHeartRate,
                steps = a.steps,
                calories = a.calories,
                ascentMeters = a.ascentMeters,
                avgCadence = a.avgCadence,
                maxCadence = a.maxCadence,
            ),
            points = activityDao.getPoints(activityId).map {
                TransferPoint(it.segment, it.time, it.latitude, it.longitude, it.altitude, it.accuracy, it.speed)
            },
            heartRate = activityDao.getHeartRate(activityId).map { TransferHeartRate(it.time, it.bpm) },
            intervals = intervalDao.observeActivityIntervals(activityId).first().map {
                TransferInterval(it.position, it.name, it.color, it.startTime, it.durationMs, it.distanceMeters, it.avgHeartRate, it.completed)
            },
            weather = weatherDao.observe(activityId).first()?.let {
                TransferWeather(it.weatherCode, it.temperatureC, it.feelsLikeC, it.windSpeedMps, it.windGustMps, it.windDirectionDegrees, it.source, it.updatedAt)
            },
            gear = gear.map { TransferGear(it.name, it.kind, it.icon, it.startDistanceMeters, it.retireAtMeters, it.retired) },
            route = route?.takeIf { it.line.isNotEmpty() },
            exportedAt = clock(),
        )
    }

    /** How [pkg] would be stored here: which gear and route already exist, and whether it looks like a duplicate. */
    suspend fun plan(pkg: ActivityPackage): ActivityImportPlan {
        val gear = gearDao.observeUsage().first().map { ExistingGear(it.gear.id, it.gear.name, it.gear.kind) }
        val routeName = pkg.route?.name?.trim()
        val candidates = if (routeName == null) {
            emptyList()
        } else {
            routeDao.observeAll().first()
                .filter { it.name.trim().equals(routeName, ignoreCase = true) }
                .map { r -> ExistingRoute(r.id, r.name, routeDao.getPoints(r.id).map { LatLon(it.latitude, it.longitude) }) }
        }
        val start = pkg.activity.startTime
        val duplicate = activityDao.countStartingBetween(start - DUPLICATE_TOLERANCE_MS, start + DUPLICATE_TOLERANCE_MS) > 0
        return ActivityTransfer.plan(pkg, gear, candidates, duplicate)
    }

    /**
     * Stores [pkg] (already reduced to the parts to import) as a new activity in one transaction, creating gear
     * and the route where [plan] found no match. Returns the new activity id.
     */
    suspend fun import(pkg: ActivityPackage, plan: ActivityImportPlan): Long = database.withTransaction {
        val now = clock()
        val routeId = pkg.route?.let { route ->
            plan.existingRouteId ?: run {
                val line = route.line
                routeDao.save(
                    RouteEntity(
                        name = route.name.trim().ifEmpty { RouteRepository.DEFAULT_NAME },
                        updatedAt = now,
                        distanceMeters = Geo.pathDistanceMeters(line),
                    ),
                    RouteSegments.flatten(route.segments),
                    route.segments,
                )
            }
        }
        val a = pkg.activity
        val id = activityDao.insertComplete(
            ActivityEntity(
                type = a.type,
                startTime = a.startTime,
                endTime = a.endTime,
                durationMs = a.durationMs,
                distanceMeters = a.distanceMeters,
                avgHeartRate = a.avgHeartRate,
                maxHeartRate = a.maxHeartRate,
                steps = a.steps,
                calories = a.calories,
                routeId = routeId,
                ascentMeters = a.ascentMeters,
                avgCadence = a.avgCadence,
                maxCadence = a.maxCadence,
            ),
            pkg.points.map {
                TrackPointEntity(
                    activityId = 0,
                    segment = it.segment,
                    time = it.time,
                    latitude = it.latitude,
                    longitude = it.longitude,
                    altitude = it.altitude,
                    accuracy = it.accuracy,
                    speed = it.speed,
                )
            },
            pkg.heartRate.map { HeartRateSampleEntity(activityId = 0, time = it.time, bpm = it.bpm) },
        )
        pkg.intervals.forEach {
            intervalDao.insertActivityInterval(
                ActivityIntervalEntity(
                    activityId = id,
                    position = it.position,
                    name = it.name,
                    color = it.color,
                    startTime = it.startTime,
                    durationMs = it.durationMs,
                    distanceMeters = it.distanceMeters,
                    avgHeartRate = it.avgHeartRate,
                    completed = it.completed,
                ),
            )
        }
        pkg.weather?.let {
            weatherDao.upsert(
                ActivityWeatherEntity(
                    activityId = id,
                    weatherCode = it.code,
                    temperatureC = it.temperatureC,
                    feelsLikeC = it.feelsLikeC,
                    windSpeedMps = it.windSpeedMps,
                    windGustMps = it.windGustMps,
                    windDirectionDegrees = it.windDirectionDegrees,
                    source = it.source,
                    updatedAt = it.updatedAt,
                ),
            )
        }
        if (pkg.gear.isNotEmpty()) {
            val gearIds = plan.gear.filter { match -> pkg.gear.contains(match.gear) }.map { match ->
                match.existingId ?: gearDao.insert(
                    GearEntity(
                        name = match.gear.name,
                        kind = match.gear.kind,
                        startDistanceMeters = match.gear.startDistanceMeters,
                        retireAtMeters = match.gear.retireAtMeters,
                        retired = match.gear.retired,
                        createdAt = now,
                        icon = match.gear.icon,
                    ),
                )
            }
            gearDao.setActivityGear(id, gearIds)
        }
        id
    }

    companion object {
        const val DUPLICATE_TOLERANCE_MS = 1_000L
    }
}
