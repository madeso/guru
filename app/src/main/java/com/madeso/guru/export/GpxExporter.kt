package com.madeso.guru.export

import android.content.ContentResolver
import android.net.Uri
import com.madeso.guru.data.ActivityRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Writes activities as GPX to a document the user picked via the Storage Access Framework. */
class GpxExporter(
    private val contentResolver: ContentResolver,
    private val repository: ActivityRepository,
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
        runCatching {
            val stream = contentResolver.openOutputStream(uri, "wt") ?: return@runCatching false
            stream.bufferedWriter().use { GpxWriter.write(activities, it) }
            true
        }.getOrDefault(false)
    }
}
