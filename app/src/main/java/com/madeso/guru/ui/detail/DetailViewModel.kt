package com.madeso.guru.ui.detail

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.madeso.guru.GuruApplication
import com.madeso.guru.data.RouteRepository
import com.madeso.guru.data.db.ActivityEntity
import com.madeso.guru.data.db.GearUsage
import com.madeso.guru.data.db.HealthSyncEntity
import com.madeso.guru.data.db.HeartRateSampleEntity
import com.madeso.guru.data.settings.AppSettings
import com.madeso.guru.data.toRoutePoint
import com.madeso.guru.domain.PlannedRoute
import com.madeso.guru.domain.RoutePoint
import com.madeso.guru.domain.SyncTrigger
import com.madeso.guru.ui.common.guruViewModelFactory
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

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

    /** Gear used during this activity with each item's total distance. */
    val gear: StateFlow<List<GearUsage>> = container.gearRepository.observeForActivity(activityId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Gear offered when editing: everything not retired plus whatever is already linked. */
    val selectableGear: StateFlow<List<GearUsage>> = combine(container.gearRepository.observeUsage(), gear) { all, used ->
        val usedIds = used.map { it.gear.id }.toSet()
        all.filter { !it.gear.retired || it.gear.id in usedIds }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun setGear(ids: Set<Long>) {
        viewModelScope.launch { container.gearRepository.setActivityGear(activityId, ids) }
    }

    /** Saves the recorded track as a planned route and returns its id. */
    suspend fun saveAsRoute(name: String): Long? {
        val track = RouteRepository.fromTrack(container.activityRepository.getPoints(activityId).map { it.toRoutePoint() })
        if (track.line.size < 2) return null
        return container.routeRepository.save(null, name, listOf(track))
    }

    val healthConnectAvailable: Boolean = container.healthConnect.isAvailable

    val healthSync: StateFlow<HealthSyncEntity?> = container.healthConnect.observeStatus(activityId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Returns an error message, or null when the activity was written to Health Connect. */
    suspend fun syncToHealthConnect(): String? = container.healthConnect.export(activityId)

    suspend fun removeFromHealthConnect(): String? = container.healthConnect.remove(activityId)

    /** Deletes the activity, first removing it from Health Connect if asked; returns an error message on failure. */
    suspend fun delete(alsoFromHealthConnect: Boolean): String? {
        if (alsoFromHealthConnect) {
            container.healthConnect.remove(activityId, SyncTrigger.ACTIVITY_DELETED)?.let { return "Could not remove from Health Connect: $it" }
        }
        container.activityRepository.delete(activityId)
        return null
    }

    suspend fun export(uri: Uri): Boolean = container.gpxExporter.exportActivity(activityId, uri)

    companion object {
        const val ARG_ID = "id"
        val Factory = guruViewModelFactory { app, handle -> DetailViewModel(app, handle) }
    }
}
