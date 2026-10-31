package com.madeso.guru.ui.presets

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.madeso.guru.GuruApplication
import com.madeso.guru.data.db.StartPresetEntity
import com.madeso.guru.domain.PresetIcon
import com.madeso.guru.domain.StartPresets
import com.madeso.guru.tracking.TrackingState
import com.madeso.guru.ui.common.guruViewModelFactory
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** A preset with the names of its route and usable gear, and what no longer exists. */
data class PresetItem(
    val preset: StartPresetEntity,
    val icon: PresetIcon,
    val routeName: String?,
    val routeMissing: Boolean,
    val gearNames: List<String>,
    val unavailableGear: Int,
)

class PresetsViewModel(app: GuruApplication) : ViewModel() {
    private val container = app.container

    /** Null until the first database load completes. */
    val presets: StateFlow<List<PresetItem>?> = combine(
        container.startPresetRepository.observeAll(),
        container.routeRepository.observeAll(),
        container.gearRepository.observeUsage(),
    ) { presets, routes, gear ->
        val routeNames = routes.associate { it.id to it.name }
        val usableGear = gear.filterNot { it.gear.retired }.associate { it.gear.id to it.gear.name }
        presets.map { preset ->
            val gearIds = StartPresets.decodeGearIds(preset.gearIds)
            val gearNames = gearIds.mapNotNull { usableGear[it] }.sorted()
            PresetItem(
                preset = preset,
                icon = PresetIcon.fromName(preset.icon),
                routeName = preset.routeId?.let { routeNames[it] },
                routeMissing = preset.routeId != null && preset.routeId !in routeNames,
                gearNames = gearNames,
                unavailableGear = gearIds.size - gearNames.size,
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Presets can't be used while an activity is being tracked. */
    val tracking: StateFlow<Boolean> = container.trackingState.state
        .map { it is TrackingState.Active }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun use(id: Long) = container.startPresetRepository.requestUse(id)

    fun delete(id: Long) {
        viewModelScope.launch { container.startPresetRepository.delete(id) }
    }

    companion object {
        val Factory = guruViewModelFactory { app, _ -> PresetsViewModel(app) }
    }
}
