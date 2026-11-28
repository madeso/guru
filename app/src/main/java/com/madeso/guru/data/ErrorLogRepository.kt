package com.madeso.guru.data

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.os.Build
import android.util.Log
import com.madeso.guru.data.db.ErrorLogDao
import com.madeso.guru.data.db.ErrorLogEntity
import com.madeso.guru.domain.ErrorEnvironment
import com.madeso.guru.domain.ErrorReport
import com.madeso.guru.domain.ErrorReports
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Records errors and exceptions for the troubleshooting screen and exports them as JSON. Recording never
 * throws: a failure to record is only logged, so reporting an error can't cause another one.
 */
class ErrorLogRepository(
    private val context: Context,
    private val dao: ErrorLogDao,
    private val scope: CoroutineScope,
) {
    fun observeAll(): Flow<List<ErrorReport>> = dao.observeAll().map { list -> list.map { it.toReport() } }

    fun observeCount(): Flow<Int> = dao.observeCount()

    /** Records an error without waiting; safe to call from anywhere. */
    fun report(source: String, throwable: Throwable, details: String? = null) {
        scope.launch { record(source, throwable, details) }
    }

    /** Records a failure that has no exception, such as a refused Health Connect export. */
    fun report(source: String, message: String, details: String? = null) {
        scope.launch { record(source, message, details = details) }
    }

    suspend fun record(source: String, throwable: Throwable, details: String? = null) = record(
        source = source,
        message = ErrorReports.message(throwable),
        exception = throwable.javaClass.name,
        stackTrace = ErrorReports.stackTrace(throwable),
        details = details,
    )

    suspend fun record(
        source: String,
        message: String,
        exception: String? = null,
        stackTrace: String? = null,
        details: String? = null,
    ) {
        Log.w(TAG, "$source: $message")
        try {
            dao.insert(
                ErrorLogEntity(
                    time = System.currentTimeMillis(),
                    source = source,
                    message = message,
                    exception = exception,
                    stackTrace = stackTrace,
                    details = details,
                ),
            )
            dao.prune(ErrorReports.MAX_ENTRIES)
        } catch (e: Exception) {
            Log.e(TAG, "Could not record error", e)
        }
    }

    suspend fun delete(id: Long) = dao.delete(id)

    suspend fun deleteAll() = dao.deleteAll()

    /** Writes [id], or every error when null, to [uri]; returns the number of exported errors or null on failure. */
    suspend fun export(contentResolver: ContentResolver, uri: Uri, id: Long? = null): Int? = withContext(Dispatchers.IO) {
        try {
            val reports = if (id == null) dao.getAll().map { it.toReport() } else listOfNotNull(dao.get(id)?.toReport())
            val json = ErrorReports.toJson(reports, environment(), System.currentTimeMillis())
            val stream = contentResolver.openOutputStream(uri, "wt") ?: return@withContext null
            stream.bufferedWriter().use { it.write(json) }
            reports.size
        } catch (e: Exception) {
            record("Error log export", e)
            null
        }
    }

    private fun environment(): ErrorEnvironment {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        return ErrorEnvironment(
            appId = context.packageName,
            versionName = info.versionName.orEmpty(),
            versionCode = info.longVersionCode,
            manufacturer = Build.MANUFACTURER,
            model = Build.MODEL,
            sdk = Build.VERSION.SDK_INT,
        )
    }

    private companion object {
        const val TAG = "ErrorLog"
    }
}
