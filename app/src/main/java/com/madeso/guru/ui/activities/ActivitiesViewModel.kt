package com.madeso.guru.ui.activities

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.madeso.guru.data.ErrorLogRepository
import com.madeso.guru.data.db.ActivityEntity
import com.madeso.guru.data.settings.AppSettings
import com.madeso.guru.domain.ActivityType
import com.madeso.guru.export.GpxDocument
import com.madeso.guru.export.GpxImporter
import com.madeso.guru.ui.common.ImportEvent
import com.madeso.guru.ui.common.guruViewModelFactory
import com.madeso.guru.ui.common.plural
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ActivitiesViewModel(
    activities: Flow<List<ActivityEntity>>,
    settings: Flow<AppSettings>,
    private val importer: GpxImporter,
    private val errorLog: ErrorLogRepository,
) : ViewModel() {
    /** Null until the first database load completes. */
    val activities: StateFlow<List<ActivityEntity>?> = activities
        .map<List<ActivityEntity>, List<ActivityEntity>?> { it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val settings: StateFlow<AppSettings> =
        settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    private val _pendingImport = MutableStateFlow<GpxDocument?>(null)

    /** A picked GPX file waiting for the user to confirm the import. */
    val pendingImport: StateFlow<GpxDocument?> = _pendingImport.asStateFlow()

    private val _importEvent = MutableStateFlow<ImportEvent?>(null)
    val importEvent: StateFlow<ImportEvent?> = _importEvent.asStateFlow()

    fun readGpx(uri: Uri) = viewModelScope.launch {
        runCatching { importer.read(uri) }
            .onSuccess { document ->
                if (document.tracks.isEmpty()) {
                    _importEvent.value = ImportEvent("No tracks found in ${document.fileName}")
                } else {
                    _pendingImport.value = document
                }
            }
            .onFailure {
                errorLog.report("GPX import", it, details = uri.toString())
                _importEvent.value = ImportEvent(it.message ?: "Import failed")
            }
    }

    fun cancelImport() {
        _pendingImport.value = null
    }

    fun importActivities(fallbackType: ActivityType) {
        val document = _pendingImport.value ?: return
        _pendingImport.value = null
        viewModelScope.launch {
            val result = runCatching { importer.importActivities(document, fallbackType) }.getOrElse {
                errorLog.report("GPX import", it, details = "Activities from ${document.fileName}")
                _importEvent.value = ImportEvent("Import failed")
                return@launch
            }
            val message = buildList {
                add("Imported " + plural(result.imported.size, "activity", "activities"))
                if (result.duplicates > 0) add(plural(result.duplicates, "was", "were") + " already imported")
                if (result.untimed > 0) add(plural(result.untimed, "track", "tracks") + " without timestamps skipped")
            }.joinToString(", ")
            _importEvent.value = ImportEvent(message, result.imported.singleOrNull())
        }
    }

    fun importAsRoutes() {
        val document = _pendingImport.value ?: return
        _pendingImport.value = null
        viewModelScope.launch {
            val ids = runCatching { importer.importRoutes(document) }.getOrElse {
                errorLog.report("GPX import", it, details = "Routes from ${document.fileName}")
                _importEvent.value = ImportEvent("Import failed")
                return@launch
            }
            _importEvent.value = ImportEvent("Imported " + plural(ids.size, "route", "routes") + ", see Routes")
        }
    }

    fun importEventHandled() {
        _importEvent.value = null
    }

    companion object {
        val Factory = guruViewModelFactory { app, _ ->
            ActivitiesViewModel(
                app.container.activityRepository.observeFinished(),
                app.container.settingsRepository.settings,
                app.container.gpxImporter,
                app.container.errorLog,
            )
        }
    }
}
