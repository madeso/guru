package com.madeso.guru.healthconnect

import com.madeso.guru.data.db.ActivityDuplicateEntity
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
import com.madeso.guru.data.db.SyncRunEntity
import com.madeso.guru.data.db.SyncRunItemEntity
import com.madeso.guru.data.db.SyncRunWithItems
import com.madeso.guru.data.db.HeartRateSampleEntity
import com.madeso.guru.data.db.TrackPointEntity
import com.madeso.guru.data.settings.SettingsRepository
import com.madeso.guru.domain.ExistingActivity
import com.madeso.guru.domain.HealthDataType
import com.madeso.guru.domain.HealthImport
import com.madeso.guru.domain.HealthSync
import com.madeso.guru.domain.ImportSession
import com.madeso.guru.domain.ImportSource
import com.madeso.guru.domain.MergeCandidate
import com.madeso.guru.domain.MergeChoice
import com.madeso.guru.domain.RouteAvailability
import com.madeso.guru.domain.SessionCandidate
import com.madeso.guru.domain.SyncAction
import com.madeso.guru.domain.SyncHistory
import com.madeso.guru.domain.SyncItem
import com.madeso.guru.domain.SyncOperation
import com.madeso.guru.domain.SyncTrigger
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.reflect.KClass

/** [routesNeedingConsent]: imported workouts whose route Health Connect only shares after the user agrees. */
data class ImportResult(val imported: Int, val skipped: Int, val routesNeedingConsent: Int = 0)

/** A session added to Guru by an import. */
private class ImportedSession(val activity: ActivityEntity, val types: List<HealthDataType>, val note: String, val routeNeedsConsent: Boolean)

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
    private val runDao = database.syncRunDao()
    private val duplicateDao = database.duplicateDao()
    private val client by lazy { HealthConnectClient.getOrCreate(context) }

    /** Serializes exports, removals and imports so they never race on the same activity. */
    private val mutex = Mutex()

    val isAvailable: Boolean
        get() = HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE

    fun observeStatus(activityId: Long): Flow<HealthSyncEntity?> = syncDao.observe(activityId)

    /** Sync state of every linked activity, by activity id. */
    fun observeAllStatus(): Flow<Map<Long, HealthSyncEntity>> = syncDao.observeAll().map { list -> list.associateBy { it.activityId } }

    /** Remembers that the user asked for [activityId]'s route, whether or not Health Connect shared it. */
    suspend fun markRouteRequested(activityId: Long) = syncDao.setRouteRequested(activityId, System.currentTimeMillis())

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

    fun observeHistory(): Flow<List<SyncRunWithItems>> = runDao.observeAll()

    fun observeRun(id: Long): Flow<SyncRunWithItems?> = runDao.observe(id)

    suspend fun clearHistory() = runDao.deleteAll()

    /** Exports [activityId] if the user turned on automatic sync. */
    suspend fun onActivityFinished(activityId: Long) {
        val hc = settings.current().healthConnect
        if (hc.enabled && hc.autoSync && hc.writeTypes.isNotEmpty() && isAvailable) export(activityId, SyncTrigger.AUTO)
    }

    /** Updates the Health Connect copy of an edited activity if it was exported and automatic sync is on. */
    suspend fun onActivityEdited(activityId: Long) {
        if (syncDao.get(activityId)?.direction != HealthSyncEntity.EXPORTED) return
        onActivityFinished(activityId)
    }

    /** Writes the activity to Health Connect; returns an error message or null on success. */
    suspend fun export(activityId: Long, trigger: SyncTrigger = SyncTrigger.MANUAL): String? = mutex.withLock {
        val run = RunRecorder(SyncOperation.EXPORT, trigger)
        exportLocked(activityId, run).also { save(run) }
    }

    /** Exports [ids] one by one as a single run; returns the number that failed. */
    suspend fun exportAll(ids: List<Long>, onProgress: (Int) -> Unit = {}): Int = mutex.withLock {
        val run = RunRecorder(SyncOperation.EXPORT, SyncTrigger.MANUAL)
        var failed = 0
        ids.forEachIndexed { index, id ->
            if (exportLocked(id, run) != null) failed++
            onProgress(index + 1)
        }
        save(run)
        failed
    }

    /**
     * Every outcome is added to [run]; failures are also recorded in the error log, so failed syncs show up on
     * the troubleshooting screen.
     */
    private suspend fun exportLocked(activityId: Long, run: RunRecorder): String? {
        val activity = activityDao.get(activityId)
        suspend fun fail(message: String): String {
            errorLog.record(SOURCE_EXPORT, message, details = "Activity $activityId")
            run.add(activityId, activity, SyncAction.FAILED, message = message)
            return message
        }
        if (activity == null) return fail("Activity not found")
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
            // A failed export keeps the record ids of an earlier one, so those are updates too.
            val action = if (previous?.recordIds.isNullOrEmpty()) SyncAction.EXPORTED else SyncAction.UPDATED
            run.add(activityId, activity, action, writtenTypes)
            null
        } catch (e: Exception) {
            val message = e.message ?: e.javaClass.simpleName
            errorLog.record(SOURCE_EXPORT, e, details = "Activity $activityId, types ${types.joinToString(",") { it.name }}")
            run.add(activityId, activity, SyncAction.FAILED, types, message)
            syncDao.upsert(
                (previous ?: HealthSyncEntity(activityId, HealthSyncEntity.EXPORTED, HealthSyncEntity.FAILED, syncedAt = 0))
                    .copy(status = HealthSyncEntity.FAILED, error = message, syncedAt = System.currentTimeMillis()),
            )
            message
        }
    }

    /**
     * Forgets that [activityId] is linked to Health Connect without touching Health Connect. An exported
     * activity becomes pending again (exporting it updates the old copy); an imported one becomes a
     * plain Guru activity.
     */
    suspend fun unlink(activityId: Long, trigger: SyncTrigger = SyncTrigger.MANUAL) = mutex.withLock {
        val sync = syncDao.get(activityId) ?: return@withLock
        val run = RunRecorder(SyncOperation.UNLINK, trigger)
        syncDao.delete(activityId)
        run.add(activityId, activityDao.get(activityId), SyncAction.UNLINKED, parseTypes(sync.types))
        save(run)
    }

    /** Removes what Guru wrote for [activityId] from Health Connect; returns an error message or null. */
    suspend fun remove(activityId: Long, trigger: SyncTrigger = SyncTrigger.MANUAL): String? = mutex.withLock {
        // Nothing was shared, so there is nothing to remove or record.
        if (syncDao.get(activityId) == null) return@withLock null
        val run = RunRecorder(SyncOperation.REMOVE, trigger)
        removeLocked(activityId, run).also { save(run) }
    }

    private suspend fun removeLocked(activityId: Long, run: RunRecorder): String? {
        val activity = activityDao.get(activityId)
        val sync = syncDao.get(activityId)
        if (sync == null) {
            run.add(activityId, activity, SyncAction.SKIPPED, message = "Not in Health Connect")
            return null
        }
        val types = parseTypes(sync.types)
        if (sync.direction != HealthSyncEntity.EXPORTED) {
            val message = "Imported activities belong to ${sync.sourceApp ?: "another app"}"
            errorLog.record(SOURCE_REMOVE, message, details = "Activity $activityId")
            run.add(activityId, activity, SyncAction.FAILED, types, message)
            return message
        }
        return try {
            deleteRecordIds(parseRecordIds(sync.recordIds))
            syncDao.delete(activityId)
            run.add(activityId, activity, SyncAction.REMOVED, types)
            null
        } catch (e: Exception) {
            errorLog.record(SOURCE_REMOVE, e, details = "Activity $activityId")
            val message = e.message ?: e.javaClass.simpleName
            run.add(activityId, activity, SyncAction.FAILED, types, message)
            message
        }
    }

    /** Deletes every record Guru has written to Health Connect (Health Connect limits this to our own data). */
    suspend fun removeAll(trigger: SyncTrigger = SyncTrigger.MANUAL): String? = mutex.withLock {
        val run = RunRecorder(SyncOperation.REMOVE, trigger)
        val granted = grantedPermissions()
        val exported = syncDao.getExported()
        val result = try {
            for (recordClass in RECORD_CLASSES.values) {
                if (HealthPermission.getWritePermission(recordClass) in granted) {
                    client.deleteRecords(recordClass, TimeRangeFilter.after(Instant.EPOCH))
                }
            }
            syncDao.deleteExported()
            for (sync in exported) {
                run.add(sync.activityId, activityDao.get(sync.activityId), SyncAction.REMOVED, parseTypes(sync.types))
            }
            null
        } catch (e: Exception) {
            errorLog.record(SOURCE_REMOVE, e, details = "Removing all Guru data")
            (e.message ?: e.javaClass.simpleName).also { run.error = it }
        }
        save(run)
        result
    }

    /**
     * Reads what an import from Health Connect would work with, for the import preview; see [HealthImport.plan].
     */
    suspend fun previewImport(allHistory: Boolean): ImportSource = readImportSource(allHistory, grantedPermissions()).first

    /**
     * Imports exercise sessions from Health Connect as planned by [HealthImport.plan] with the current settings,
     * or exactly the sessions in [only] (as shown in the import preview) when given; sessions Guru already has
     * are skipped either way.
     */
    suspend fun import(allHistory: Boolean, only: Set<String>? = null): ImportResult = mutex.withLock {
        val run = RunRecorder(SyncOperation.IMPORT, SyncTrigger.MANUAL)
        try {
            importLocked(allHistory, only, run)
        } catch (e: Exception) {
            errorLog.record(SOURCE_IMPORT, e, details = if (allHistory) "All history" else "Recent sessions")
            run.error = e.message ?: e.javaClass.simpleName
            throw e
        } finally {
            save(run)
        }
    }

    private suspend fun readImportSource(allHistory: Boolean, granted: Set<String>): Pair<ImportSource, Map<String, ExerciseSessionRecord>> {
        check(HealthPermission.getReadPermission(ExerciseSessionRecord::class) in granted) {
            "Permission to read exercise sessions was not granted"
        }
        val since = if (allHistory && HISTORY_PERMISSION in granted) {
            Instant.EPOCH
        } else {
            Instant.now().minus(Duration.ofDays(HealthSync.DEFAULT_IMPORT_DAYS))
        }
        val records = readAll(ExerciseSessionRecord::class, TimeRangeFilter.after(since))
        val importedFrom = syncDao.getImported().associate { it.activityId to it.sourceApp.orEmpty() }
        val existing = activityDao.getFinished().map {
            ExistingActivity(it.id, it.type, it.startTime, it.endTime ?: it.startTime, importedFrom[it.id] ?: HealthImport.GURU_APP)
        }
        val sessions = records.map { record ->
            ImportSession(
                id = record.metadata.id,
                packageName = record.metadata.dataOrigin.packageName,
                app = appLabel(record.metadata.dataOrigin.packageName),
                device = deviceLabel(record),
                exerciseType = record.exerciseType,
                title = record.title?.takeIf { it.isNotBlank() },
                start = record.startTime.toEpochMilli(),
                end = record.endTime.toEpochMilli(),
                route = routeAvailability(record),
            )
        }
        val source = ImportSource(sessions, existing, syncDao.knownSessionIds().toSet(), context.packageName)
        return source to records.associateBy { it.metadata.id }
    }

    private suspend fun importLocked(allHistory: Boolean, only: Set<String>?, run: RunRecorder): ImportResult {
        val granted = grantedPermissions()
        val (source, records) = readImportSource(allHistory, granted)
        val hc = settings.current().healthConnect
        val plan = HealthImport.plan(source, hc.duplicateRules, hc.preferredSourceApp, hc.skippedApps, hc.existingMatch)
            .associateBy { it.session.id }
        val chosen = if (only != null) {
            source.sessions.filter { it.id in only && it.id !in source.knownIds && it.end > it.start }.map { it.id }.toSet()
        } else {
            plan.values.filter { it.decision.imports }.map { it.session.id }.toSet()
        }
        var imported = 0
        var routesNeedingConsent = 0
        for (session in source.sessions.sortedBy { it.start }) {
            if (session.id !in chosen) continue
            val record = records.getValue(session.id)
            val result = storeSession(readSession(record, granted))
            val duplicate = HealthImport.duplicateOf(plan.getValue(session.id), source, hc.duplicateRules)
            if (duplicate != null) {
                try {
                    duplicateDao.insert(
                        ActivityDuplicateEntity(result.activity.id, duplicate.activity.id, duplicate.overlapPercent, System.currentTimeMillis()),
                    )
                } catch (e: Exception) {
                    // E.g. the other activity was deleted meanwhile; the import itself is fine.
                    errorLog.record(SOURCE_IMPORT, e, details = "Marking activity  as a potential duplicate")
                }
            }
            run.add(
                result.activity.id,
                result.activity,
                SyncAction.IMPORTED,
                result.types,
                if (duplicate == null) result.note else " • potential duplicate (% overlap)",
                warning = HealthSync.importWarning(record.exerciseType),
            )
            if (result.routeNeedsConsent) routesNeedingConsent++
            imported++
        }
        val skipped = source.sessions.size - imported
        run.skipped = skipped
        return ImportResult(imported, skipped, routesNeedingConsent)
    }

    fun observeImportedCount(): Flow<Int> = syncDao.observeImportedCount()

    /**
     * Deletes every activity imported from Health Connect from Guru (Health Connect keeps them), as one sync run;
     * returns how many could not be deleted.
     */
    suspend fun deleteImported(): Int = mutex.withLock {
        val run = RunRecorder(SyncOperation.UNDO_IMPORT, SyncTrigger.MANUAL)
        var failed = 0
        for (sync in syncDao.getImported()) {
            val activity = activityDao.get(sync.activityId)
            try {
                activityDao.delete(sync.activityId)
                run.add(sync.activityId, activity, SyncAction.DELETED, parseTypes(sync.types))
            } catch (e: Exception) {
                errorLog.record(SOURCE_IMPORT, e, details = "Deleting imported activity ${sync.activityId}")
                run.add(sync.activityId, activity, SyncAction.FAILED, message = e.message ?: e.javaClass.simpleName)
                failed++
            }
        }
        save(run)
        failed
    }

    /**
     * Stores [route], which the user agreed to share through [androidx.health.connect.client.contracts.ExerciseRouteRequestContract],
     * as the track of imported activity [activityId]. Returns the number of points stored.
     */
    suspend fun saveImportedRoute(activityId: Long, route: ExerciseRoute): Int = mutex.withLock {
        val activity = activityDao.get(activityId) ?: return@withLock 0
        val points = route.route.map {
            TrackPointEntity(
                activityId = activityId,
                segment = 0,
                time = it.time.toEpochMilli(),
                latitude = it.latitude,
                longitude = it.longitude,
                altitude = it.altitude?.inMeters,
                accuracy = it.horizontalAccuracy?.inMeters?.toFloat(),
                speed = null,
            )
        }
        if (points.isEmpty()) return@withLock 0
        database.withTransaction {
            activityDao.insertPoints(points)
            // Without a distance record, the route gives the distance.
            if (activity.distanceMeters <= 0.0) {
                val meters = route.route.zipWithNext().sumOf { (a, b) ->
                    com.madeso.guru.domain.Geo.distanceMeters(a.latitude, a.longitude, b.latitude, b.longitude)
                }
                activityDao.update(activity.copy(distanceMeters = meters))
            }
            syncDao.get(activityId)?.let { sync ->
                val types = (parseTypes(sync.types) + HealthDataType.ROUTE).distinct().sortedBy { it.ordinal }
                syncDao.upsert(sync.copy(types = types.joinToString(",") { it.name }))
            }
        }
        points.size
    }

    /**
     * Undoes sync run [runId] (see [SyncHistory.revertDescription]) as a new run; returns an error message or
     * null. The run is only marked as reverted when nothing failed, so a partly failed revert can be retried.
     */
    suspend fun revert(runId: Long): String? = mutex.withLock {
        val original = runDao.get(runId) ?: return@withLock "Sync not found"
        val operation = SyncHistory.operation(original.run.operation)
        val items = original.items.map { SyncItem(it.activityId, SyncHistory.action(it.action)) }
        val inverse = SyncHistory.revertOperation(operation)
        if (inverse == null || !SyncHistory.canRevert(operation, items, original.run.revertedBy)) {
            return@withLock "This sync can't be reverted"
        }
        val run = RunRecorder(inverse, SyncTrigger.REVERT, revertOf = runId)
        for (activityId in SyncHistory.revertableItems(operation, items)) {
            when (operation) {
                SyncOperation.EXPORT -> removeLocked(activityId, run)
                SyncOperation.REMOVE -> if (activityDao.get(activityId) == null) {
                    run.add(activityId, null, SyncAction.SKIPPED, message = "No longer in Guru")
                } else {
                    exportLocked(activityId, run)
                }
                SyncOperation.IMPORT -> undoImportLocked(activityId, original.items, run)
                SyncOperation.UNDO_IMPORT, SyncOperation.UNLINK, SyncOperation.REPLACE_SOURCE, SyncOperation.REIMPORT -> Unit
            }
        }
        val newId = save(run)
        val failed = run.items.count { SyncHistory.action(it.action).failed }
        when {
            failed > 0 -> "$failed of ${run.items.size} could not be reverted"
            newId == null -> "Could not save the sync history"
            else -> {
                runDao.markReverted(runId, newId)
                if (run.items.all { SyncHistory.action(it.action) == SyncAction.SKIPPED }) {
                    "Nothing left to revert"
                } else {
                    null
                }
            }
        }
    }

    private suspend fun undoImportLocked(activityId: Long, originalItems: List<SyncRunItemEntity>, run: RunRecorder) {
        val activity = activityDao.get(activityId)
        val sync = syncDao.get(activityId)
        val recorded = originalItems.firstOrNull { it.activityId == activityId }
        // Ids are reused after deletion, so make sure this is still the activity that was imported.
        if (activity == null || sync?.direction != HealthSyncEntity.IMPORTED || activity.startTime != recorded?.activityStart) {
            run.add(activityId, activity, SyncAction.SKIPPED, message = "No longer in Guru")
            return
        }
        try {
            activityDao.delete(activityId)
            run.add(activityId, activity, SyncAction.DELETED, parseTypes(sync.types))
        } catch (e: Exception) {
            errorLog.record(SOURCE_REVERT, e, details = "Deleting imported activity $activityId")
            run.add(activityId, activity, SyncAction.FAILED, message = e.message ?: e.javaClass.simpleName)
        }
    }

    /** Collects what a sync run does; [save] stores it in the sync history. */
    private class RunRecorder(val operation: SyncOperation, val trigger: SyncTrigger, val revertOf: Long? = null) {
        val startedAt = System.currentTimeMillis()
        val items = mutableListOf<SyncRunItemEntity>()
        var error: String? = null
        var skipped = 0

        fun add(
            activityId: Long?,
            activity: ActivityEntity?,
            action: SyncAction,
            types: Collection<HealthDataType> = emptyList(),
            message: String? = null,
            warning: String? = null,
        ) {
            items += SyncRunItemEntity(
                activityId = activityId,
                activityType = activity?.type?.name,
                activityStart = activity?.startTime,
                action = action.name,
                types = types.sortedBy { it.ordinal }.joinToString(",") { it.name },
                message = message,
                warning = warning,
            )
        }
    }

    /** Stores [run]; returns its id, or null if it couldn't be stored (which is only logged). */
    private suspend fun save(run: RunRecorder): Long? = try {
        database.withTransaction {
            val id = runDao.insertRun(
                SyncRunEntity(
                    operation = run.operation.name,
                    trigger = run.trigger.name,
                    startedAt = run.startedAt,
                    finishedAt = System.currentTimeMillis(),
                    error = run.error,
                    skipped = run.skipped,
                    revertOf = run.revertOf,
                ),
            )
            runDao.insertItems(run.items.map { it.copy(runId = id) })
            runDao.prune(SyncHistory.MAX_RUNS)
            id
        }
    } catch (e: Exception) {
        errorLog.record("Sync history", e)
        null
    }

    private fun parseTypes(value: String): List<HealthDataType> =
        value.split(',').mapNotNull { name -> HealthDataType.entries.firstOrNull { it.name == name } }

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

    /** What Health Connect has for one session, read before it is stored. */
    private data class SessionData(
        val session: ExerciseSessionRecord,
        val packageName: String,
        val distance: Double?,
        val steps: Int?,
        val calories: Double?,
        val heartRate: List<HeartRateRecord.Sample>,
        val route: List<ExerciseRoute.Location>,
        val routeNeedsConsent: Boolean,
        val types: List<HealthDataType>,
        val device: String?,
    )

    private fun deviceLabel(session: ExerciseSessionRecord): String? = session.metadata.let {
        HealthImport.deviceLabel(it.device?.type, it.device?.manufacturer, it.device?.model, it.recordingMethod)
    }

    private fun routeAvailability(session: ExerciseSessionRecord): RouteAvailability = when (val result = session.exerciseRouteResult) {
        is ExerciseRouteResult.Data -> if (result.exerciseRoute.route.isNotEmpty()) RouteAvailability.POINTS else RouteAvailability.NONE
        is ExerciseRouteResult.ConsentRequired -> RouteAvailability.NEEDS_CONSENT
        else -> RouteAvailability.NONE
    }

    private suspend fun readSession(session: ExerciseSessionRecord, granted: Set<String>): SessionData {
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
        // Routes of other apps come only with "Always allow" for routes in Health Connect's settings; otherwise
        // the user has to agree per workout (Get route on the activity), so the session is stored without one.
        val routeResult = session.exerciseRouteResult
        val route = (routeResult as? ExerciseRouteResult.Data)?.exerciseRoute?.route.orEmpty()
        return SessionData(
            session = session,
            packageName = packageName,
            distance = distance,
            steps = steps,
            calories = calories,
            heartRate = heartRate,
            route = route,
            routeNeedsConsent = routeResult is ExerciseRouteResult.ConsentRequired,
            device = deviceLabel(session),
            types = buildList {
                add(HealthDataType.SESSION)
                if (route.isNotEmpty()) add(HealthDataType.ROUTE)
                if (distance != null) add(HealthDataType.DISTANCE)
                if (heartRate.isNotEmpty()) add(HealthDataType.HEART_RATE)
                if (steps != null) add(HealthDataType.STEPS)
                if (calories != null) add(HealthDataType.CALORIES)
            },
        )
    }

    /**
     * Stores [data] as a new activity, or in place of [replaceId]'s data (its track, heart rate and Health
     * Connect link), keeping that activity's id so its gear, weather and followed route stay attached.
     */
    private suspend fun storeSession(
        data: SessionData,
        replaceId: Long? = null,
        routeSessionId: String? = null,
        parts: Map<HealthDataType, String> = emptyMap(),
    ): ImportedSession {
        val session = data.session
        val start = session.startTime.toEpochMilli()
        val end = session.endTime.toEpochMilli()
        val previous = replaceId?.let { activityDao.get(it) }
        val entity = ActivityEntity(
            id = previous?.id ?: 0,
            type = HealthSync.activityType(session.exerciseType),
            startTime = start,
            endTime = end,
            durationMs = end - start,
            distanceMeters = data.distance ?: 0.0,
            avgHeartRate = data.heartRate.takeIf { it.isNotEmpty() }?.map { it.beatsPerMinute }?.average()?.toInt(),
            maxHeartRate = data.heartRate.maxOfOrNull { it.beatsPerMinute }?.toInt(),
            steps = data.steps,
            calories = data.calories,
            routeId = previous?.routeId,
        )
        val id = database.withTransaction {
            val id = if (previous != null) {
                activityDao.update(entity)
                activityDao.deletePoints(previous.id)
                activityDao.deleteHeartRates(previous.id)
                previous.id
            } else {
                activityDao.insert(entity)
            }
            activityDao.insertPoints(
                data.route.map {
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
                data.heartRate.map {
                    HeartRateSampleEntity(activityId = id, time = it.time.toEpochMilli(), bpm = it.beatsPerMinute.toInt())
                },
            )
            syncDao.upsert(
                HealthSyncEntity(
                    activityId = id,
                    direction = HealthSyncEntity.IMPORTED,
                    status = HealthSyncEntity.SYNCED,
                    types = data.types.joinToString(",") { it.name },
                    hcSessionId = session.metadata.id,
                    sourceApp = appLabel(data.packageName),
                    syncedAt = System.currentTimeMillis(),
                    sourceExerciseType = session.exerciseType,
                    sourceTitle = session.title?.takeIf { it.isNotBlank() },
                    routeSessionId = routeSessionId?.takeIf { it != session.metadata.id },
                    sourceParts = parts.takeIf { it.isNotEmpty() }?.let(HealthSync::encodeParts),
                    sourceDevice = data.device,
                ),
            )
            id
        }
        // Recorded in the sync history, so it's visible how each workout was understood.
        val note = buildString {
            append(HealthSync.exerciseTypeName(session.exerciseType))
            append(" from ").append(appLabel(data.packageName))
            data.device?.let { append(" (").append(it).append(")") }
            append(" • route: ")
            append(
                when {
                    data.route.isNotEmpty() -> "${data.route.size} points"
                    data.routeNeedsConsent -> "needs your consent"
                    else -> "none"
                },
            )
        }
        return ImportedSession(entity.copy(id = id), data.types, note, data.routeNeedsConsent)
    }

    /**
     * Imports imported activity [activityId] again from Health Connect, picking up data the source app added
     * since, such as a route or heart rate synced later. Uses the same workout, and the same copy for the route
     * if it came from another one. Like [replaceSource], edits such as a changed type or trimming are replaced.
     */
    suspend fun reimport(activityId: Long): String? {
        val sync = syncDao.get(activityId) ?: return "This activity isn't linked to Health Connect"
        val session = sync.hcSessionId ?: return "Health Connect didn't give this workout an id"
        val choice = MergeChoice(
            session,
            MergeChoice.MERGEABLE.associateWith { type -> if (type == HealthDataType.ROUTE) sync.routeSessionId ?: session else session },
        )
        return replaceSource(activityId, choice, SyncOperation.REIMPORT)
    }

    /** One app's version of the workout behind an imported activity, for [alternatives]. */
    data class SessionAlternative(
        val sessionId: String,
        val app: String,
        val exerciseType: String,
        val start: Long,
        val end: Long,
        val route: RouteAvailability,
        val current: Boolean,
        /** Device and recording method, see [HealthImport.deviceLabel]. */
        val device: String?,
        /** Kinds of data this copy has; [HealthDataType.ROUTE] also when the route needs consent. */
        val types: Set<HealthDataType>,
    ) {
        fun toCandidate() = MergeCandidate(sessionId, app, types, route)
    }

    /**
     * Every other app's version of the workout behind imported activity [activityId] (sessions in Health Connect
     * that are the same workout by the duplicate rules, even when detection is off for import), best first, with
     * the copy in use. Guru's own exports, skipped apps and other sessions of the current app are left out.
     */
    suspend fun alternatives(activityId: Long): List<SessionAlternative> {
        val activity = activityDao.get(activityId) ?: return emptyList()
        val end = activity.endTime ?: return emptyList()
        val sync = syncDao.get(activityId)
        val current = sync?.hcSessionId
        val hc = settings.current().healthConnect
        val rules = hc.duplicateRules.copy(enabled = true)
        val margin = Duration.ofHours(12)
        val sessions = readAll(
            ExerciseSessionRecord::class,
            TimeRangeFilter.between(Instant.ofEpochMilli(activity.startTime).minus(margin), Instant.ofEpochMilli(end).plus(margin)),
        ).filter {
            val pkg = it.metadata.dataOrigin.packageName
            it.metadata.id == current || (
                pkg != context.packageName && pkg !in hc.skippedApps && appLabel(pkg) != sync?.sourceApp &&
                    rules.matches(it.startTime.toEpochMilli(), it.endTime.toEpochMilli(), activity.startTime, end)
                )
        }
        val order = HealthSync.candidateOrder(hc.preferredSourceApp)
        val granted = grantedPermissions()
        return sessions
            .map { session ->
                val route = routeAvailability(session)
                val data = readSession(session, granted)
                SessionAlternative(
                    sessionId = session.metadata.id,
                    app = appLabel(session.metadata.dataOrigin.packageName),
                    exerciseType = HealthSync.exerciseTypeName(session.exerciseType),
                    start = session.startTime.toEpochMilli(),
                    end = session.endTime.toEpochMilli(),
                    route = route,
                    current = session.metadata.id == current,
                    device = data.device,
                    types = data.types.toSet() + if (route != RouteAvailability.NONE) setOf(HealthDataType.ROUTE) else emptySet(),
                )
            }
            .sortedWith { a, b ->
                order.compare(SessionCandidate(a.sessionId, a.start, a.end, a.app, a.route), SessionCandidate(b.sessionId, b.start, b.end, b.app, b.route))
            }
    }

    /**
     * Replaces imported activity [activityId]'s data with other copies of the workout: the activity type and
     * times from [choice]'s base, and each kind of data from the copy chosen for it (see [MergeChoice]). The
     * activity keeps its id, gear, weather and followed route. Returns an error message or null.
     */
    suspend fun replaceSource(
        activityId: Long,
        choice: MergeChoice,
        operation: SyncOperation = SyncOperation.REPLACE_SOURCE,
    ): String? = mutex.withLock {
        val sync = syncDao.get(activityId)
        if (sync?.direction != HealthSyncEntity.IMPORTED) return@withLock "Only imported activities can change their source"
        val run = RunRecorder(operation, SyncTrigger.MANUAL)
        val result = try {
            val granted = grantedPermissions()
            val ids = (listOf(choice.base) + choice.sources.values.filterNotNull()).distinct()
            val copies = ids.associateWith { readSession(client.readRecord(ExerciseSessionRecord::class, it).record, granted) }
            val base = copies.getValue(choice.base)
            fun from(type: HealthDataType) = choice.sources[type]?.let { copies[it] }
            val route = from(HealthDataType.ROUTE)
            val heartRate = from(HealthDataType.HEART_RATE)
            val merged = SessionData(
                session = base.session,
                packageName = base.packageName,
                distance = from(HealthDataType.DISTANCE)?.distance,
                steps = from(HealthDataType.STEPS)?.steps,
                calories = from(HealthDataType.CALORIES)?.calories,
                heartRate = heartRate?.heartRate.orEmpty(),
                route = route?.route.orEmpty(),
                routeNeedsConsent = route?.routeNeedsConsent == true,
                types = emptyList(),
                device = base.device,
            ).let { data ->
                data.copy(
                    types = buildList {
                        add(HealthDataType.SESSION)
                        if (data.route.isNotEmpty()) add(HealthDataType.ROUTE)
                        if (data.distance != null) add(HealthDataType.DISTANCE)
                        if (data.heartRate.isNotEmpty()) add(HealthDataType.HEART_RATE)
                        if (data.steps != null) add(HealthDataType.STEPS)
                        if (data.calories != null) add(HealthDataType.CALORIES)
                    },
                )
            }
            // Only data from another app than the workout's is worth pointing out.
            val parts = choice.sources.mapNotNull { (type, id) ->
                val copy = id?.let { copies[it] }
                if (copy == null || id == choice.base) null else type to appLabel(copy.packageName)
            }.toMap()
            val stored = storeSession(merged, replaceId = activityId, routeSessionId = choice.sources[HealthDataType.ROUTE], parts = parts)
            run.add(
                activityId,
                stored.activity,
                SyncAction.UPDATED,
                stored.types,
                buildString {
                    append(stored.note)
                    if (parts.isNotEmpty()) append(" • ").append(HealthSync.describeParts(parts))
                    append(" (was ").append(sync.sourceApp ?: "another app").append(")")
                },
                warning = HealthSync.importWarning(base.session.exerciseType),
            )
            null
        } catch (e: Exception) {
            errorLog.record(SOURCE_IMPORT, e, details = "Changing the source of activity $activityId")
            val message = e.message ?: e.javaClass.simpleName
            run.add(activityId, activityDao.get(activityId), SyncAction.FAILED, message = message)
            message
        }
        save(run)
        result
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

    /** Name of the app with [packageName], or the package name when it isn't installed. */
    fun appLabel(packageName: String): String = when (packageName) {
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
        private const val SOURCE_REVERT = "Health Connect revert"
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
