package com.madeso.guru.export

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import com.madeso.guru.data.ActivityRepository
import com.madeso.guru.data.RouteRepository
import com.madeso.guru.data.db.ActivityEntity
import com.madeso.guru.data.db.HeartRateSampleEntity
import com.madeso.guru.data.db.TrackPointEntity
import com.madeso.guru.data.settings.SettingsRepository
import com.madeso.guru.domain.ActivityType
import com.madeso.guru.domain.RoutePoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A GPX file the user picked, parsed but not yet imported. */
data class GpxDocument(val fileName: String, val tracks: List<GpxTrack>) {
    val timedTracks: List<GpxTrack> get() = tracks.filter { it.isTimed }

    /** True when some timed track has no recognizable activity type, so the user must choose one. */
    val needsType: Boolean get() = timedTracks.any { GpxImport.activityType(it.type) == null }

    /** The type used in the file, if any track names one; a sensible default for the type picker. */
    val detectedType: ActivityType? get() = timedTracks.firstNotNullOfOrNull { GpxImport.activityType(it.type) }
}

data class ActivityImportResult(val imported: List<Long>, val duplicates: Int, val untimed: Int)

/** Imports GPX files picked via the Storage Access Framework as activities or planned routes. */
class GpxImporter(
    private val contentResolver: ContentResolver,
    private val activities: ActivityRepository,
    private val routes: RouteRepository,
    private val settings: SettingsRepository,
) {
    /** Throws [GpxFormatException] when the file can't be read or isn't GPX. */
    suspend fun read(uri: Uri): GpxDocument = withContext(Dispatchers.IO) {
        val tracks = try {
            contentResolver.openInputStream(uri)?.use { GpxReader.read(it.buffered()) }
                ?: throw GpxFormatException("Could not open the file")
        } catch (e: GpxFormatException) {
            throw e
        } catch (e: Exception) {
            throw GpxFormatException("Could not read the file", e)
        }
        GpxDocument(displayName(uri), tracks)
    }

    suspend fun importActivities(document: GpxDocument, fallbackType: ActivityType): ActivityImportResult {
        val profile = settings.current().profile()
        val imported = mutableListOf<Long>()
        var duplicates = 0
        var untimed = 0
        for (track in document.tracks) {
            val activity = GpxImport.toActivity(track, fallbackType)
            if (activity == null) {
                untimed++
                continue
            }
            if (activities.existsStartingAt(activity.startTime)) {
                duplicates++
                continue
            }
            val points = activity.points.map { (segment, p) ->
                TrackPointEntity(
                    activityId = 0,
                    segment = segment,
                    time = p.time!!,
                    latitude = p.latitude,
                    longitude = p.longitude,
                    altitude = p.elevation,
                    accuracy = null,
                    speed = null,
                )
            }
            val heartRate = activity.points.mapNotNull { (_, p) ->
                p.heartRate?.let { HeartRateSampleEntity(activityId = 0, time = p.time!!, bpm = it) }
            }
            imported += activities.insertFinished(
                ActivityEntity(
                    type = activity.type,
                    startTime = activity.startTime,
                    endTime = activity.endTime,
                    durationMs = activity.durationMs,
                    distanceMeters = activity.distanceMeters,
                ),
                points,
                heartRate,
                profile,
            )
        }
        return ActivityImportResult(imported, duplicates, untimed)
    }

    /** Each track or route becomes a planned route; the original points are kept as its input. */
    suspend fun importRoutes(document: GpxDocument): List<Long> = document.tracks.mapIndexed { index, track ->
        val name = track.name
            ?: document.fileName.substringBeforeLast('.').ifBlank { RouteRepository.DEFAULT_NAME }
                .let { if (document.tracks.size > 1) "$it ${index + 1}" else it }
        routes.save(
            id = null,
            name = name,
            segments = track.segments.map { segment ->
                RouteRepository.fromTrack(segment.map { RoutePoint(it.latitude, it.longitude, 0) })
            },
        )
    }

    private fun displayName(uri: Uri): String = runCatching {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/') ?: "GPX file"
}
