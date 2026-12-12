package com.madeso.guru.ui.routes

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.madeso.guru.GuruApplication
import com.madeso.guru.data.db.ActivityEntity
import com.madeso.guru.data.db.RouteEntity
import com.madeso.guru.data.settings.AppSettings
import com.madeso.guru.domain.PlannedRoute
import com.madeso.guru.domain.RouteDetails
import com.madeso.guru.domain.RouteRun
import com.madeso.guru.domain.RouteShape
import com.madeso.guru.domain.TimeEstimateProfile
import com.madeso.guru.ui.common.guruViewModelFactory
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn

/** A planned route shown read-only, with its line and summary. */
data class RoutePreview(val route: PlannedRoute, val entity: RouteEntity, val shape: RouteShape)

class RoutePreviewViewModel(app: GuruApplication, handle: SavedStateHandle) : ViewModel() {
    private val repository = app.container.routeRepository
    val routeId: Long = checkNotNull(handle.get<Long>(ARG_ID))

    /** Reloaded whenever routes change, so edits made in the planner show up when coming back. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<State> = repository.observeAll()
        .mapLatest { all ->
            val entity = all.firstOrNull { it.id == routeId }
            val route = entity?.let { repository.get(routeId) }
            if (entity == null || route == null) {
                State.Missing
            } else {
                State.Loaded(RoutePreview(route, entity, RouteDetails.shape(route.points, repository.getSegments(routeId))))
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), State.Loading)

    /** Activities that followed this route, newest first. */
    val followed: StateFlow<List<RouteRun>> = app.container.activityRepository.observeForRoute(routeId)
        .map { list -> list.map { it.toRun() } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Profiles to estimate the route's time with. */
    val timeEstimates: StateFlow<List<TimeEstimateProfile>> = app.container.timeEstimates.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val settings: StateFlow<AppSettings> = app.container.settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    suspend fun delete() = repository.delete(routeId)

    sealed interface State {
        data object Loading : State
        data object Missing : State
        data class Loaded(val preview: RoutePreview) : State
    }

    private fun ActivityEntity.toRun() = RouteRun(id, type, startTime, durationMs, distanceMeters)

    companion object {
        const val ARG_ID = "id"
        val Factory = guruViewModelFactory { app, handle -> RoutePreviewViewModel(app, handle) }
    }
}
