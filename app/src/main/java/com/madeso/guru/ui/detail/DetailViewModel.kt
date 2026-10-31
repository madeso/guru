package com.madeso.guru.ui.detail

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.madeso.guru.GuruApplication
import com.madeso.guru.data.RouteRepository
import com.madeso.guru.data.db.ActivityEntity
import com.madeso.guru.data.db.HeartRateSampleEntity
import com.madeso.guru.data.settings.AppSettings
import com.madeso.guru.data.toRoutePoint
import com.madeso.guru.domain.PlannedRoute
import com.madeso.guru.domain.RoutePoint
import com.madeso.guru.ui.common.guruViewModelFactory
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class DetailViewModel(app: GuruApplication, savedStateHandle: SavedStateHandle) : ViewModel() {
    private val container = app.container
    val activityId: Long = checkNotNull(savedStateHandle.get<Long>(ARG_ID))

    val activity: StateFlow<ActivityEntity?> = container.activityRepository.observe(activityId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val points: StateFlow<List<RoutePoint>> = container.activityRepository.observePoints(activityId)
        .map { points -> points.map { it.toRoutePoint() } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val settings: StateFlow<AppSettings> = container.settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    val heartRate: StateFlow<List<HeartRateSampleEntity>> = container.activityRepository.observeHeartRate(activityId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** The planned route followed during the activity, if it still exists. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val followedRoute: StateFlow<PlannedRoute?> = activity
        .map { it?.routeId }
        .distinctUntilChanged()
        .mapLatest { id -> id?.let { container.routeRepository.get(it) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Saves the recorded track as a planned route and returns its id. */
    suspend fun saveAsRoute(name: String): Long? {
        val track = RouteRepository.fromTrack(container.activityRepository.getPoints(activityId).map { it.toRoutePoint() })
        if (track.line.size < 2) return null
        return container.routeRepository.save(null, name, listOf(track))
    }

    suspend fun delete() = container.activityRepository.delete(activityId)

    suspend fun export(uri: Uri): Boolean = container.gpxExporter.exportActivity(activityId, uri)

    companion object {
        const val ARG_ID = "id"
        val Factory = guruViewModelFactory { app, handle -> DetailViewModel(app, handle) }
    }
}
