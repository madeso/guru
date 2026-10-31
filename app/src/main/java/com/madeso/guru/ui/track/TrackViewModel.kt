package com.madeso.guru.ui.track

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.madeso.guru.GuruApplication
import com.madeso.guru.data.db.GearUsage
import com.madeso.guru.data.db.RouteEntity
import com.madeso.guru.data.settings.AppSettings
import com.madeso.guru.domain.ActivityType
import com.madeso.guru.tracking.TrackingService
import com.madeso.guru.tracking.TrackingState
import com.madeso.guru.ui.common.guruViewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class TrackViewModel(private val app: GuruApplication) : ViewModel() {
    val state: StateFlow<TrackingState> = app.container.trackingState.state

    val settings: StateFlow<AppSettings> = app.container.settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    val routes: StateFlow<List<RouteEntity>> = app.container.routeRepository.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Gear that can be picked when starting, i.e. everything not retired. */
    val gear: StateFlow<List<GearUsage>> = app.container.gearRepository.observeUsage()
        .map { list -> list.filterNot { it.gear.retired } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _selectedGear = MutableStateFlow<Set<Long>>(emptySet())
    val selectedGear: StateFlow<Set<Long>> = _selectedGear.asStateFlow()
    private var gearDefaultsType: ActivityType? = null

    /** Preselects the gear used on the latest activity of [type] whenever the type changes. */
    fun onTypeSelected(type: ActivityType) {
        if (type == gearDefaultsType) return
        gearDefaultsType = type
        viewModelScope.launch {
            val ids = app.container.gearRepository.lastUsedFor(type).toSet()
            if (gearDefaultsType == type) _selectedGear.value = ids
        }
    }

    fun setSelectedGear(ids: Set<Long>) {
        _selectedGear.value = ids
    }

    fun start(type: ActivityType, routeId: Long?) {
        val available = gear.value.map { it.gear.id }.toSet()
        TrackingService.start(app, type, routeId, _selectedGear.value.filter { it in available })
    }
    fun pause() = TrackingService.pause(app)
    fun resume() = TrackingService.resume(app)
    fun stop() = TrackingService.stop(app)

    companion object {
        val Factory = guruViewModelFactory { app, _ -> TrackViewModel(app) }
    }
}
