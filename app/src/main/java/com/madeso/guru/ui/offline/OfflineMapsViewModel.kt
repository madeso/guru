package com.madeso.guru.ui.offline

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.madeso.guru.GuruApplication
import com.madeso.guru.data.MapFile
import com.madeso.guru.data.db.OfflineAreaEntity
import com.madeso.guru.data.settings.AppSettings
import com.madeso.guru.domain.GeoBox
import com.madeso.guru.domain.MapDataMode
import com.madeso.guru.ui.common.guruViewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Offline maps: downloaded areas, imported map files, the browsing cache and when maps may download. */
class OfflineMapsViewModel(private val app: GuruApplication) : ViewModel() {
    private val container = app.container
    private val repository = container.offlineMaps

    val settings: StateFlow<AppSettings> = container.settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    val areas: StateFlow<List<OfflineAreaEntity>?> = repository.observeAreas()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val mapFiles: StateFlow<List<MapFile>> = repository.mapFiles

    private val _cacheBytes = MutableStateFlow<Long?>(null)
    val cacheBytes: StateFlow<Long?> = _cacheBytes.asStateFlow()

    init {
        refreshCacheSize()
    }

    fun refreshCacheSize() {
        viewModelScope.launch { _cacheBytes.value = repository.cacheSize() }
    }

    fun setMapDataMode(mode: MapDataMode) {
        viewModelScope.launch { container.settingsRepository.setMapDataMode(mode) }
    }

    fun refresh(id: Long) {
        viewModelScope.launch { repository.refresh(id) }
    }

    fun cancel(id: Long) = repository.cancel(id)

    fun delete(id: Long) {
        viewModelScope.launch { repository.delete(id) }
    }

    suspend fun import(uri: Uri): String? = repository.import(app.contentResolver, uri)

    fun deleteMapFile(file: MapFile) {
        viewModelScope.launch { repository.deleteMapFile(file) }
    }

    fun clearCache() {
        viewModelScope.launch {
            repository.clearCache()
            refreshCacheSize()
        }
    }

    /** Starts downloading [box] from the selected provider; returns an error message or null. */
    suspend fun download(name: String, box: GeoBox, maxZoom: Int): String? =
        repository.download(name, container.settingsRepository.current().tileProvider, box, maxZoom)

    companion object {
        val Factory = guruViewModelFactory { app, _ -> OfflineMapsViewModel(app) }
    }
}
