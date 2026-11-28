package com.madeso.guru.data

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import com.madeso.guru.data.db.OfflineAreaDao
import com.madeso.guru.data.db.OfflineAreaEntity
import com.madeso.guru.domain.GeoBox
import com.madeso.guru.domain.OfflineMaps
import com.madeso.guru.domain.TileProvider
import com.madeso.guru.ui.map.tileSourceFor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.osmdroid.tileprovider.modules.SqliteArchiveTileWriter
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.util.MapTileIndex
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** A map file the user imported (.mbtiles or osmdroid .sqlite). */
data class MapFile(val name: String, val sizeBytes: Long, val file: File)

/**
 * Offline maps: map areas downloaded ahead of time, imported map files, and the cache of tiles viewed while
 * browsing. Areas and imports are archive files in [mapFolder], which osmdroid reads when a map is created
 * (an area only shows with the provider it was downloaded from; imported .mbtiles show with any provider).
 * They live in app storage, so unlike the browsing cache they aren't trimmed or cleared by the system.
 */
class OfflineMapRepository(
    private val dao: OfflineAreaDao,
    private val mapFolder: File,
    private val tileCacheFolder: File,
    private val errorLog: ErrorLogRepository,
    private val scope: CoroutineScope,
    private val userAgent: String,
) {
    private val jobs = mutableMapOf<Long, Job>()
    private val _mapFiles = MutableStateFlow<List<MapFile>>(emptyList())

    /** Imported map files. */
    val mapFiles: StateFlow<List<MapFile>> = _mapFiles.asStateFlow()

    init {
        mapFolder.mkdirs()
        refreshMapFiles()
        // Downloads stop with the app; mark them so they can be refreshed.
        scope.launch {
            dao.getDownloading().forEach { dao.update(it.copy(status = OfflineAreaEntity.CANCELLED)) }
        }
    }

    fun observeAreas(): Flow<List<OfflineAreaEntity>> = dao.observeAll()

    /** Starts downloading [box] from [provider] as a new area; returns an error message or null. */
    suspend fun download(name: String, provider: TileProvider, box: GeoBox, maxZoom: Int): String? {
        if (!provider.canDownloadAreas) return "${provider.name} doesn't allow downloading areas"
        val count = OfflineMaps.countTiles(box, MIN_ZOOM, maxZoom)
        if (count > OfflineMaps.MAX_TILES) return "That area is too large; zoom in or lower the detail"
        val now = System.currentTimeMillis()
        val id = dao.insert(
            OfflineAreaEntity(
                name = name.ifBlank { "Area" },
                providerId = provider.id,
                providerName = provider.name,
                tileUrl = provider.url,
                north = box.north,
                south = box.south,
                east = box.east,
                west = box.west,
                minZoom = MIN_ZOOM,
                maxZoom = maxZoom,
                tileCount = count,
                status = OfflineAreaEntity.DOWNLOADING,
                updatedAt = now,
                fileName = "area-$now.sqlite",
            ),
        )
        start(id)
        return null
    }

    /** Downloads an area again, e.g. to get map updates or to finish an interrupted download. */
    suspend fun refresh(id: Long) {
        val area = dao.get(id) ?: return
        if (jobs[id]?.isActive == true) return
        dao.update(area.copy(status = OfflineAreaEntity.DOWNLOADING, downloadedTiles = 0, failedTiles = 0, updatedAt = System.currentTimeMillis()))
        start(id)
    }

    fun cancel(id: Long) {
        jobs.remove(id)?.cancel()
        scope.launch { dao.get(id)?.let { dao.update(it.copy(status = OfflineAreaEntity.CANCELLED)) } }
    }

    suspend fun delete(id: Long) {
        jobs.remove(id)?.cancel()
        val area = dao.get(id) ?: return
        withContext(Dispatchers.IO) { File(mapFolder, area.fileName).delete() }
        dao.delete(id)
    }

    private fun start(id: Long) {
        jobs[id]?.cancel()
        jobs[id] = scope.launch(Dispatchers.IO) {
            val area = dao.get(id) ?: return@launch
            val box = GeoBox(area.north, area.south, area.east, area.west)
            // Own providers are URL templates, which are online tile sources.
            val source = tileSourceFor(area.tileUrl) as? OnlineTileSourceBase
            if (source == null) {
                dao.update(area.copy(status = OfflineAreaEntity.FAILED, updatedAt = System.currentTimeMillis()))
                jobs.remove(id)
                return@launch
            }
            // Written next to the old file and swapped in at the end, so a refresh never leaves a half area.
            val target = File(mapFolder, area.fileName)
            val partial = File(mapFolder, area.fileName + ".part")
            partial.delete()
            var downloaded = 0L
            var failed = 0L
            var writer: SqliteArchiveTileWriter? = null
            try {
                val out = SqliteArchiveTileWriter(partial.absolutePath)
                writer = out
                for ((zoom, x, y) in OfflineMaps.tiles(box, area.minZoom, area.maxZoom)) {
                    if (!isActive) break
                    val index = MapTileIndex.getTileIndex(zoom, x, y)
                    val ok = fetch(source.getTileURLString(index)) { stream ->
                        out.saveFile(source, index, stream, null)
                    }
                    if (ok) downloaded++ else failed++
                    if ((downloaded + failed) % PROGRESS_EVERY == 0L) {
                        dao.update(area.copy(downloadedTiles = downloaded, failedTiles = failed, updatedAt = System.currentTimeMillis()))
                    }
                }
                out.onDetach()
                writer = null
                if (!isActive) {
                    partial.delete()
                    return@launch
                }
                target.delete()
                partial.renameTo(target)
                dao.update(
                    area.copy(
                        downloadedTiles = downloaded,
                        failedTiles = failed,
                        sizeBytes = target.length(),
                        status = if (downloaded > 0) OfflineAreaEntity.COMPLETE else OfflineAreaEntity.FAILED,
                        updatedAt = System.currentTimeMillis(),
                    ),
                )
            } catch (e: Exception) {
                writer?.onDetach()
                partial.delete()
                errorLog.record("Offline maps", e, details = "Downloading area ${area.name}")
                dao.update(area.copy(downloadedTiles = downloaded, failedTiles = failed, status = OfflineAreaEntity.FAILED, updatedAt = System.currentTimeMillis()))
            } finally {
                jobs.remove(id)
            }
        }
    }

    /** Downloads one tile and hands it to [save]; false when it couldn't be downloaded or stored. */
    private fun fetch(url: String, save: (java.io.InputStream) -> Boolean): Boolean {
        val connection = URL(url).openConnection() as HttpURLConnection
        return try {
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.setRequestProperty("User-Agent", userAgent)
            connection.responseCode == HttpURLConnection.HTTP_OK && connection.inputStream.use(save)
        } catch (_: java.io.IOException) {
            false
        } finally {
            connection.disconnect()
        }
    }

    /** Copies a picked .mbtiles or osmdroid .sqlite file into the map folder; returns an error message or null. */
    suspend fun import(contentResolver: ContentResolver, uri: Uri): String? = withContext(Dispatchers.IO) {
        val name = displayName(contentResolver, uri) ?: "map"
        val extension = name.substringAfterLast('.', "").lowercase()
        if (extension !in IMPORT_EXTENSIONS) return@withContext "Choose an .mbtiles or osmdroid .sqlite map file"
        val safeName = "import-" + name.substringBeforeLast('.').replace(Regex("[^A-Za-z0-9._-]"), "_") + ".$extension"
        try {
            val target = File(mapFolder, safeName)
            contentResolver.openInputStream(uri)?.use { input -> target.outputStream().use { input.copyTo(it) } }
                ?: return@withContext "Could not open the file"
            refreshMapFiles()
            null
        } catch (e: Exception) {
            errorLog.record("Offline maps", e, details = "Importing $name")
            "Could not import the file: ${e.message}"
        }
    }

    suspend fun deleteMapFile(file: MapFile) = withContext(Dispatchers.IO) {
        file.file.delete()
        refreshMapFiles()
    }

    /** Size of the tiles cached while browsing maps. */
    suspend fun cacheSize(): Long = withContext(Dispatchers.IO) { tileCacheFolder.walk().filter { it.isFile }.sumOf { it.length() } }

    /** Deletes the browsing cache; downloaded areas and map files are kept. */
    suspend fun clearCache() = withContext(Dispatchers.IO) {
        tileCacheFolder.listFiles()?.forEach { it.deleteRecursively() }
    }

    private fun refreshMapFiles() {
        _mapFiles.value = mapFolder.listFiles().orEmpty()
            .filter { it.isFile && it.name.startsWith("import-") && it.extension.lowercase() in IMPORT_EXTENSIONS }
            .map { MapFile(it.name.removePrefix("import-"), it.length(), it) }
            .sortedBy { it.name.lowercase() }
    }

    private fun displayName(contentResolver: ContentResolver, uri: Uri): String? = runCatching {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull()

    private companion object {
        /** Zoomed out views of the area are cheap and make the map usable at every level. */
        const val MIN_ZOOM = 0
        const val PROGRESS_EVERY = 50L
        const val TIMEOUT_MS = 15_000
        val IMPORT_EXTENSIONS = setOf("mbtiles", "sqlite")
    }
}
