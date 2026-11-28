package com.madeso.guru.healthconnect

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.aggregate.AggregateMetric
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseRoute
import androidx.health.connect.client.records.ExerciseRouteResult
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.records.metadata.DataOrigin
import androidx.health.connect.client.records.metadata.Device
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.health.connect.client.units.Energy
import androidx.health.connect.client.units.Length
import androidx.room.withTransaction
import com.madeso.guru.data.ErrorLogRepository
import com.madeso.guru.data.db.ActivityEntity
import com.madeso.guru.data.db.GuruDatabase
import com.madeso.guru.data.db.HealthSyncEntity
import com.madeso.guru.data.db.HeartRateSampleEntity
import com.madeso.guru.data.db.TrackPointEntity
import com.madeso.guru.data.settings.SettingsRepository
import com.madeso.guru.domain.HealthDataType
import com.madeso.guru.domain.HealthSync
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.reflect.KClass

data class ImportResult(val imported: Int, val duplicates: Int)

/**
 * Opt-in sharing with Health Connect. Only data types the user enabled *and* granted are written, and
 * every written record has a stable client id so exporting again updates instead of duplicating.
 */
class HealthConnectManager(
    private val context: Context,
    private val database: GuruDatabase,
    private val settings: SettingsRepository,
    private val errorLog: ErrorLogRepository,
) {
    private val activityDao = database.activityDao()
    private val syncDao = database.healthSyncDao()
    private val client by lazy { HealthConnectClient.getOrCreate(context) }

    /** Serializes exports, removals and imports so they never race on the same activity. */
    private val mutex = Mutex()

    val isAvailable: Boolean
        get() = HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE

    fun observeStatus(activityId: Long): Flow<HealthSyncEntity?> = syncDao.observe(activityId)

    fun observePendingExport(): Flow<List<Long>> = syncDao.observePendingExport()

    fun observeExportedCount(): Flow<Int> = syncDao.observeExportedCount()

    suspend fun getStatus(activityId: Long): HealthSyncEntity? = syncDao.get(activityId)

    suspend fun grantedPermissions(): Set<String> {
        if (!isAvailable) return emptySet()
        return try {
            client.permissionController.getGrantedPermissions()
        } catch (e: Exception) {
            errorLog.record(SOURCE_PERMISSIONS, e)
            emptySet()
        }
    }

    /** Exports [activityId] if the user turned on automatic sync. */
    suspend fun onActivityFinished(activityId: Long) {
        val hc = settings.current().healthConnect
        if (hc.enabled && hc.autoSync && hc.writeTypes.isNotEmpty() && isAvailable) export(activityId)
    }

    /** Writes the activity to Health Connect; returns an error message or null on success. */
    suspend fun export(activityId: Long): String? = mutex.withLock { exportLocked(activityId) }

    /** Exports [ids] one by one; returns the number that failed. */
    suspend fun exportAll(ids: List<Long>, onProgress: (Int) -> Unit = {}): Int = mutex.withLock {
        var failed = 0
        ids.forEachIndexed { index, id ->
            if (exportLocked(id) != null) failed++
            onProgress(index + 1)
        }
        failed
    }

    /** Every failure is recorded in the error log, so failed syncs show up on the troubleshooting screen. */
    private suspend fun exportLocked(activityId: Long): String? {
        suspend fun fail(message: String): String {
            errorLog.record(SOURCE_EXPORT, message, details = "Activity $activityId")
            return message
        }
        val activity = activityDao.get(activityId) ?: return fail("Activity not found")
        val endTime = activity.endTime ?: return fail("Activity is still being tracked")
        val previous = syncDao.get(activityId)
        if (previous?.direction == HealthSyncEntity.IMPORTED) return fail("Imported activities are not exported")
        val hc = settings.current().healthConnect
        if (!hc.enabled || !isAvailable) return fail("Health Connect is turned off")
        val types = HealthSync.typesToWrite(hc.writeTypes, grantedTypes(grantedPermissions()))
        if (HealthDataType.SESSION !in types) return fail("Sharing of exercise sessions is off or not permitted")
        if (endTime <= activity.startTime) return fail("Activity is too short")

        return try {
            val points = if (HealthDataType.ROUTE in types) activityDao.getPoints(activityId) else emptyList()
            val heartRate = if (HealthDataType.HEART_RATE in types) activityDao.getHeartRate(activityId) else emptyList()
            val records = buildRecords(activity, endTime, types, points, heartRate)
            val ids = client.insertRecords(records.map { it.second }).recordIdsList
            val written = records.map { it.first }.zip(ids)
            // Records of types the user has since turned off (or surplus heart rate chunks) are removed.
            deleteRecordIds(parseRecordIds(previous?.recordIds).filter { it !in written })
            val session = records.first().second as ExerciseSessionRecord
            val writtenTypes = records.map { it.first }.toMutableSet()
            if (session.exerciseRouteResult is ExerciseRouteResult.Data) writtenTypes += HealthDataType.ROUTE
            val now = System.currentTimeMillis()
            syncDao.upsert(
                HealthSyncEntity(
                    activityId = activityId,
                    direction = HealthSyncEntity.EXPORTED,
                    status = HealthSyncEntity.SYNCED,
                    types = writtenTypes.sortedBy { it.ordinal }.joinToString(",") { it.name },
                    recordIds = written.joinToString(",") { "${it.first.name}:${it.second}" },
                    hcSessionId = written.first().second,
                    syncedAt = now,
                ),
            )
            settings.setHealthConnectLastSync(now)
            null
        } catch (e: Exception) {
            val message = e.message ?: e.javaClass.simpleName
            errorLog.record(SOURCE_EXPORT, e, details = "Activity $activityId, types ${types.joinToString(",") { it.name }}")
            syncDao.upsert(
                (previous ?: HealthSyncEntity(activityId, HealthSyncEntity.EXPORTED, HealthSyncEntity.FAILED, syncedAt = 0))
                    .copy(status = HealthSyncEntity.FAILED, error = message, syncedAt = System.currentTimeMillis()),
            )
            message
        }
    }

    /** Removes what Guru wrote for [activityId] from Health Connect; returns an error message or null. */
    suspend fun remove(activityId: Long): String? = mutex.withLock {
        val sync = syncDao.get(activityId) ?: return@withLock null
        if (sync.direction != HealthSyncEntity.EXPORTED) {
            return@withLock "Imported activities belong to ${sync.sourceApp ?: "another app"}"
        }
        try {
            deleteRecordIds(parseRecordIds(sync.recordIds))
            syncDao.delete(activityId)
            null
        } catch (e: Exception) {
            errorLog.record(SOURCE_REMOVE, e, details = "Activity $activityId")
            e.message ?: e.javaClass.simpleName
        }
    }

    /** Deletes every record Guru has written to Health Connect (Health Connect limits this to our own data). */
    suspend fun removeAll(): String? = mutex.withLock {
        val granted = grantedPermissions()
        try {
            for (recordClass in RECORD_CLASSES.values) {
                if (HealthPermission.getWritePermission(recordClass) in granted) {
                    client.deleteRecords(recordClass, TimeRangeFilter.after(Instant.EPOCH))
                }
            }
            syncDao.deleteExported()
            null
        } catch (e: Exception) {
            errorLog.record(SOURCE_REMOVE, e, details = "Removing all Guru data")
            e.message ?: e.javaClass.simpleName
        }
    }

    /**
     * Imports exercise sessions from Health Connect. Sessions overlapping an existing activity (including
     * those Guru exported) and sessions imported before are skipped.
     */
    suspend fun import(allHistory: Boolean): ImportResult = mutex.withLock {
        try {
            importLocked(allHistory)
        } catch (e: Exception) {
            errorLog.record(SOURCE_IMPORT, e, details = if (allHistory) "All history" else "Recent sessions")
            throw e
        }
    }

    private suspend fun importLocked(allHistory: Boolean): ImportResult {
        val granted = grantedPermissions()
        check(HealthPermission.getReadPermission(ExerciseSessionRecord::class) in granted) {
            "Permission to read exercise sessions was not granted"
        }
        val since = if (allHistory && HISTORY_PERMISSION in granted) {
            Instant.EPOCH
        } else {
            Instant.now().minus(Duration.ofDays(HealthSync.DEFAULT_IMPORT_DAYS))
        }
        val sessions = readAll(ExerciseSessionRecord::class, TimeRangeFilter.after(since))
        val knownIds = syncDao.knownSessionIds().toMutableSet()
        val existing = activityDao.getFinished().map { it.startTime to (it.endTime ?: it.startTime) }.toMutableList()
        var imported = 0
        var duplicates = 0
        for (session in sessions) {
            val start = session.startTime.toEpochMilli()
            val end = session.endTime.toEpochMilli()
            if (session.metadata.id in knownIds || end <= start || HealthSync.isDuplicate(start, end, existing)) {
                duplicates++
                continue
            }
            importSession(session, granted)
            knownIds += session.metadata.id
            existing += start to end
            imported++
        }
        return ImportResult(imported, duplicates)
    }

    /** Copies the latest Health Connect weight into the profile when the user enabled it. */
    suspend fun refreshWeight(): Double? {
        val hc = settings.current().healthConnect
        if (!hc.enabled || !hc.readWeight || !isAvailable) return null
        if (!grantedPermissions().containsAll(WEIGHT_PERMISSIONS)) return null
        val latest = try {
            client.readRecords(
                ReadRecordsRequest(
                    WeightRecord::class,
                    TimeRangeFilter.after(Instant.EPOCH),
                    ascendingOrder = false,
                    pageSize = 1,
                ),
            ).records.firstOrNull()
        } catch (e: Exception) {
            errorLog.record(SOURCE_WEIGHT, e)
            null
        } ?: return null
        val kg = latest.weight.inKilograms
        if (kg !in 20.0..400.0) return null
        settings.setWeightKg(kg)
        return kg
    }

    /** Intent that opens Health Connect's permission screen for Guru. */
    fun managePermissionsIntent(): Intent =
        Intent(ACTION_MANAGE_HEALTH_PERMISSIONS).putExtra(Intent.EXTRA_PACKAGE_NAME, context.packageName)

    private fun buildRecords(
        activity: ActivityEntity,
        endTime: Long,
        types: Set<HealthDataType>,
        points: List<TrackPointEntity>,
        heartRate: List<HeartRateSampleEntity>,
    ): List<Pair<HealthDataType, Record>> = buildList {
        val start = Instant.ofEpochMilli(activity.startTime)
        val end = Instant.ofEpochMilli(endTime)
        val startOffset = offset(start)
        val endOffset = offset(end)
        val version = System.currentTimeMillis()
        val device = Device(type = Device.TYPE_PHONE, manufacturer = Build.MANUFACTURER, model = Build.MODEL)
        fun metadata(kind: String, index: Int = 0) =
            Metadata.activelyRecorded(device, HealthSync.clientRecordId(activity.id, kind, index), version)

        val route = points
            .filter { it.time in activity.startTime..<endTime }
            .map {
                ExerciseRoute.Location(
                    time = Instant.ofEpochMilli(it.time),
                    latitude = it.latitude,
                    longitude = it.longitude,
                    horizontalAccuracy = it.accuracy?.let { a -> Length.meters(a.toDouble()) },
                    altitude = it.altitude?.let { a -> Length.meters(a) },
                )
            }
            .takeIf { it.isNotEmpty() }
            ?.let { ExerciseRoute(it) }
        // The session must come first; export() relies on it.
        add(
            HealthDataType.SESSION to ExerciseSessionRecord(
                startTime = start,
                startZoneOffset = startOffset,
                endTime = end,
                endZoneOffset = endOffset,
                metadata = metadata("session"),
                exerciseType = HealthSync.exerciseType(activity.type),
                title = activity.type.label,
                exerciseRoute = route,
            ),
        )
        if (HealthDataType.DISTANCE in types && activity.distanceMeters > 0) {
            add(
                HealthDataType.DISTANCE to DistanceRecord(
                    startTime = start,
                    startZoneOffset = startOffset,
                    endTime = end,
                    endZoneOffset = endOffset,
                    distance = Length.meters(activity.distanceMeters),
                    metadata = metadata("distance"),
                ),
            )
        }
        val steps = activity.steps
        if (HealthDataType.STEPS in types && steps != null && steps > 0) {
            add(
                HealthDataType.STEPS to StepsRecord(
                    startTime = start,
                    startZoneOffset = startOffset,
                    endTime = end,
                    endZoneOffset = endOffset,
                    count = steps.toLong(),
                    metadata = metadata("steps"),
                ),
            )
        }
        val calories = activity.calories
        if (HealthDataType.CALORIES in types && calories != null && calories > 0) {
            add(
                HealthDataType.CALORIES to ActiveCaloriesBurnedRecord(
                    startTime = start,
                    startZoneOffset = startOffset,
                    endTime = end,
                    endZoneOffset = endOffset,
                    energy = Energy.kilocalories(calories),
                    metadata = metadata("calories"),
                ),
            )
        }
        heartRate
            .filter { it.time in activity.startTime..endTime && it.bpm in 1..300 }
            .chunked(HealthSync.HEART_RATE_CHUNK)
            .forEachIndexed { index, chunk ->
                val chunkStart = Instant.ofEpochMilli(chunk.first().time)
                val chunkEnd = Instant.ofEpochMilli(chunk.last().time + 1)
                add(
                    HealthDataType.HEART_RATE to HeartRateRecord(
                        startTime = chunkStart,
                        startZoneOffset = offset(chunkStart),
                        endTime = chunkEnd,
                        endZoneOffset = offset(chunkEnd),
                        samples = chunk.map { HeartRateRecord.Sample(Instant.ofEpochMilli(it.time), it.bpm.toLong()) },
                        metadata = metadata("heart-rate", index),
                    ),
                )
            }
    }

    private suspend fun importSession(session: ExerciseSessionRecord, granted: Set<String>) {
        val packageName = session.metadata.dataOrigin.packageName
        val range = TimeRangeFilter.between(session.startTime, session.endTime)
        val origins = setOf(DataOrigin(packageName))
        suspend fun <T : Any> total(recordClass: KClass<out Record>, metric: AggregateMetric<T>): T? =
            if (HealthPermission.getReadPermission(recordClass) in granted) {
                try {
                    client.aggregate(AggregateRequest(setOf(metric), range, origins))[metric]
                } catch (e: Exception) {
                    errorLog.record(SOURCE_IMPORT, e, details = "Reading ${recordClass.simpleName} of session ${session.metadata.id}")
                    null
                }
            } else {
                null
            }

        val distance = total(DistanceRecord::class, DistanceRecord.DISTANCE_TOTAL)?.inMeters?.takeIf { it > 0 }
        val steps = total(StepsRecord::class, StepsRecord.COUNT_TOTAL)?.toInt()?.takeIf { it > 0 }
        val calories = total(ActiveCaloriesBurnedRecord::class, ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL)
            ?.inKilocalories?.takeIf { it > 0 }
        val heartRate = if (HealthPermission.getReadPermission(HeartRateRecord::class) in granted) {
            try {
                readAll(HeartRateRecord::class, range, origins)
            } catch (e: Exception) {
                errorLog.record(SOURCE_IMPORT, e, details = "Reading heart rate of session ${session.metadata.id}")
                emptyList()
            }
                .flatMap { it.samples }
                .filter { !it.time.isBefore(session.startTime) && !it.time.isAfter(session.endTime) }
                .sortedBy { it.time }
        } else {
            emptyList()
        }
        // Routes of other apps need READ_EXERCISE_ROUTES; without it the session is imported without a route.
        val route = (session.exerciseRouteResult as? ExerciseRouteResult.Data)?.exerciseRoute?.route.orEmpty()
        val start = session.startTime.toEpochMilli()
        val end = session.endTime.toEpochMilli()
        val importedTypes = buildList {
            add(HealthDataType.SESSION)
            if (route.isNotEmpty()) add(HealthDataType.ROUTE)
            if (distance != null) add(HealthDataType.DISTANCE)
            if (heartRate.isNotEmpty()) add(HealthDataType.HEART_RATE)
            if (steps != null) add(HealthDataType.STEPS)
            if (calories != null) add(HealthDataType.CALORIES)
        }

        database.withTransaction {
            val id = activityDao.insert(
                ActivityEntity(
                    type = HealthSync.activityType(session.exerciseType),
                    startTime = start,
                    endTime = end,
                    durationMs = end - start,
                    distanceMeters = distance ?: 0.0,
                    avgHeartRate = heartRate.takeIf { it.isNotEmpty() }?.map { it.beatsPerMinute }?.average()?.toInt(),
                    maxHeartRate = heartRate.maxOfOrNull { it.beatsPerMinute }?.toInt(),
                    steps = steps,
                    calories = calories,
                ),
            )
            activityDao.insertPoints(
                route.map {
                    TrackPointEntity(
                        activityId = id,
                        segment = 0,
                        time = it.time.toEpochMilli(),
                        latitude = it.latitude,
                        longitude = it.longitude,
                        altitude = it.altitude?.inMeters,
                        accuracy = it.horizontalAccuracy?.inMeters?.toFloat(),
                        speed = null,
                    )
                },
            )
            activityDao.insertHeartRates(
                heartRate.map {
                    HeartRateSampleEntity(activityId = id, time = it.time.toEpochMilli(), bpm = it.beatsPerMinute.toInt())
                },
            )
            syncDao.upsert(
                HealthSyncEntity(
                    activityId = id,
                    direction = HealthSyncEntity.IMPORTED,
                    status = HealthSyncEntity.SYNCED,
                    types = importedTypes.joinToString(",") { it.name },
                    hcSessionId = session.metadata.id,
                    sourceApp = appLabel(packageName),
                    syncedAt = System.currentTimeMillis(),
                ),
            )
        }
    }

    private suspend fun <T : Record> readAll(
        recordClass: KClass<T>,
        range: TimeRangeFilter,
        origins: Set<DataOrigin> = emptySet(),
    ): List<T> {
        val result = mutableListOf<T>()
        var token: String? = null
        do {
            val response = client.readRecords(
                ReadRecordsRequest(recordClass, range, origins, ascendingOrder = true, pageSize = 1000, pageToken = token),
            )
            result += response.records
            token = response.pageToken
        } while (token != null)
        return result
    }

    private suspend fun deleteRecordIds(ids: List<Pair<HealthDataType, String>>) {
        for ((type, typeIds) in ids.groupBy({ it.first }, { it.second })) {
            val recordClass = RECORD_CLASSES[type] ?: continue
            client.deleteRecords(recordClass, typeIds, emptyList())
        }
    }

    private fun parseRecordIds(value: String?): List<Pair<HealthDataType, String>> =
        value.orEmpty().split(',').filter { ':' in it }.mapNotNull { entry ->
            val type = HealthDataType.entries.firstOrNull { it.name == entry.substringBefore(':') }
            type?.let { it to entry.substringAfter(':') }
        }

    private fun appLabel(packageName: String): String = when (packageName) {
        context.packageName -> "Guru"
        else -> try {
            val pm = context.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0))).toString()
        } catch (_: PackageManager.NameNotFoundException) {
            packageName
        }
    }

    private fun offset(instant: Instant): ZoneOffset = ZoneId.systemDefault().rules.getOffset(instant)

    companion object {
        private const val SOURCE_EXPORT = "Health Connect export"
        private const val SOURCE_REMOVE = "Health Connect removal"
        private const val SOURCE_IMPORT = "Health Connect import"
        private const val SOURCE_WEIGHT = "Health Connect weight"
        private const val SOURCE_PERMISSIONS = "Health Connect permissions"
        const val ACTION_MANAGE_HEALTH_PERMISSIONS = "android.health.connect.action.MANAGE_HEALTH_PERMISSIONS"
        private const val PERMISSION_READ_EXERCISE_ROUTES = "android.permission.health.READ_EXERCISE_ROUTES"
        const val HISTORY_PERMISSION = HealthPermission.PERMISSION_READ_HEALTH_DATA_HISTORY

        private val RECORD_CLASSES: Map<HealthDataType, KClass<out Record>> = mapOf(
            HealthDataType.SESSION to ExerciseSessionRecord::class,
            HealthDataType.DISTANCE to DistanceRecord::class,
            HealthDataType.HEART_RATE to HeartRateRecord::class,
            HealthDataType.STEPS to StepsRecord::class,
            HealthDataType.CALORIES to ActiveCaloriesBurnedRecord::class,
        )

        /** Permissions needed to write [type]; everything is written as part of an exercise session. */
        fun writePermissions(type: HealthDataType): Set<String> = buildSet {
            add(HealthPermission.getWritePermission(ExerciseSessionRecord::class))
            when (type) {
                HealthDataType.SESSION -> Unit
                HealthDataType.ROUTE -> add(HealthPermission.PERMISSION_WRITE_EXERCISE_ROUTE)
                else -> add(HealthPermission.getWritePermission(RECORD_CLASSES.getValue(type)))
            }
        }

        fun grantedTypes(granted: Set<String>): Set<HealthDataType> =
            HealthDataType.entries.filter { granted.containsAll(writePermissions(it)) }.toSet()

        val WEIGHT_PERMISSIONS = setOf(HealthPermission.getReadPermission(WeightRecord::class))

        /** Import needs at least this; the other import permissions only add detail. */
        val IMPORT_REQUIRED = HealthPermission.getReadPermission(ExerciseSessionRecord::class)

        val IMPORT_PERMISSIONS = setOf(
            IMPORT_REQUIRED,
            HealthPermission.getReadPermission(DistanceRecord::class),
            HealthPermission.getReadPermission(HeartRateRecord::class),
            HealthPermission.getReadPermission(StepsRecord::class),
            HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class),
            PERMISSION_READ_EXERCISE_ROUTES,
        )
    }
}
