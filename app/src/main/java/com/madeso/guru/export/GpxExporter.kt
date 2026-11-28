package com.madeso.guru.export

import android.content.ContentResolver
import android.net.Uri
import com.madeso.guru.data.ActivityRepository
import com.madeso.guru.data.ErrorLogRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Writes activities as GPX to a document the user picked via the Storage Access Framework. */
class GpxExporter(
    private val contentResolver: ContentResolver,
    private val repository: ActivityRepository,
    private val errorLog: ErrorLogRepository,
) {
    suspend fun exportActivity(id: Long, uri: Uri): Boolean {
        val activity = repository.get(id) ?: return false
        return write(uri, listOf(ActivityWithPoints(activity, repository.getPoints(id), repository.getHeartRate(id))))
    }

    /** Returns the number of exported activities, or null on failure. */
    suspend fun exportAll(uri: Uri): Int? {
        val all = repository.getFinished().map {
            ActivityWithPoints(it, repository.getPoints(it.id), repository.getHeartRate(it.id))
        }
        return if (write(uri, all)) all.size else null
    }

    private suspend fun write(uri: Uri, activities: List<ActivityWithPoints>): Boolean = withContext(Dispatchers.IO) {
        try {
            val stream = contentResolver.openOutputStream(uri, "wt")
            if (stream == null) {
                errorLog.record("GPX export", "Could not open the file for writing")
                return@withContext false
            }
            stream.bufferedWriter().use { GpxWriter.write(activities, it) }
            true
        } catch (e: Exception) {
            errorLog.record("GPX export", e, details = "${activities.size} activities")
            false
        }
    }
}
