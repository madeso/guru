package com.madeso.guru.ui.routes

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.madeso.guru.GuruApplication
import com.madeso.guru.data.settings.AppSettings
import com.madeso.guru.domain.Geo
import com.madeso.guru.domain.LatLon
import com.madeso.guru.ui.common.guruViewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PlannerState(
    val loading: Boolean = false,
    val name: String = "",
    val points: List<LatLon> = emptyList(),
    val canUndo: Boolean = false,
    /** True when there are changes that have not been saved. */
    val dirty: Boolean = false,
) {
    val distanceMeters: Double get() = Geo.pathDistanceMeters(points)
    val canSave: Boolean get() = points.size >= 2
}

class RoutePlannerViewModel(app: GuruApplication, savedStateHandle: SavedStateHandle) : ViewModel() {
    private val repository = app.container.routeRepository

    /** Null when planning a new route. */
    private var routeId: Long? = savedStateHandle.get<Long>(ARG_ID)?.takeIf { it >= 0 }
    val isNew: Boolean get() = routeId == null

    private val mutableState = MutableStateFlow(PlannerState(loading = routeId != null))
    val state: StateFlow<PlannerState> = mutableState.asStateFlow()

    val settings: StateFlow<AppSettings> = app.container.settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    private val history = ArrayDeque<List<LatLon>>()

    init {
        routeId?.let { id ->
            viewModelScope.launch {
                val route = repository.get(id)
                if (route == null) {
                    routeId = null
                    mutableState.value = PlannerState()
                } else {
                    mutableState.value = PlannerState(name = route.name, points = route.points)
                }
            }
        }
    }

    fun setName(name: String) = mutableState.update { it.copy(name = name, dirty = true) }

    fun addPoints(points: List<LatLon>) {
        if (points.isEmpty()) return
        edit { it + points }
    }

    fun clear() {
        if (mutableState.value.points.isNotEmpty()) edit { emptyList() }
    }

    fun undo() {
        val previous = history.removeLastOrNull() ?: return
        mutableState.update { it.copy(points = previous, canUndo = history.isNotEmpty(), dirty = true) }
    }

    private fun edit(change: (List<LatLon>) -> List<LatLon>) {
        val current = mutableState.value
        history.addLast(current.points)
        if (history.size > MAX_UNDO) history.removeFirst()
        mutableState.value = current.copy(points = change(current.points), canUndo = true, dirty = true)
    }

    suspend fun save() {
        val s = mutableState.value
        if (!s.canSave) return
        routeId = repository.save(routeId, s.name, s.points)
        mutableState.update { it.copy(dirty = false) }
    }

    suspend fun delete() {
        routeId?.let { repository.delete(it) }
    }

    companion object {
        const val ARG_ID = "routeId"
        private const val MAX_UNDO = 100
        val Factory = guruViewModelFactory { app, handle -> RoutePlannerViewModel(app, handle) }
    }
}
