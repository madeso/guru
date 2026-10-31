package com.madeso.guru.ui.presets

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.madeso.guru.GuruApplication
import com.madeso.guru.data.db.GearUsage
import com.madeso.guru.data.db.RouteEntity
import com.madeso.guru.data.db.StartPresetEntity
import com.madeso.guru.data.settings.AppSettings
import com.madeso.guru.domain.ActivityType
import com.madeso.guru.domain.PresetIcon
import com.madeso.guru.domain.StartPresets
import com.madeso.guru.ui.common.guruViewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PresetDraft(
    val name: String = "",
    val icon: PresetIcon = PresetIcon.ACTIVITY,
    val type: ActivityType = ActivityType.RUN,
    val routeId: Long? = null,
    val gearIds: Set<Long> = emptySet(),
)

class PresetEditorViewModel(app: GuruApplication, handle: SavedStateHandle) : ViewModel() {
    private val container = app.container
    private val presetId: Long = handle.get<Long>(ARG_ID)?.takeIf { it > 0 } ?: 0L
    private var createdAt = System.currentTimeMillis()

    val isNew: Boolean = presetId == 0L

    private val _draft = MutableStateFlow(
        PresetDraft(
            type = handle.get<String>(ARG_TYPE)?.let { name -> ActivityType.entries.firstOrNull { it.name == name } }
                ?: ActivityType.RUN,
            routeId = handle.get<Long>(ARG_ROUTE)?.takeIf { it > 0 },
            gearIds = handle.get<String>(ARG_GEAR)?.let(StartPresets::decodeGearIds).orEmpty(),
        ),
    )
    val draft: StateFlow<PresetDraft> = _draft.asStateFlow()

    /** False while an existing preset is loading. */
    private val _loaded = MutableStateFlow(isNew)
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    val routes: StateFlow<List<RouteEntity>> = container.routeRepository.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Gear that isn't retired, plus retired gear the preset already uses so it can be removed. */
    val gear: StateFlow<List<GearUsage>> = combine(container.gearRepository.observeUsage(), _draft) { all, draft ->
        all.filter { !it.gear.retired || it.gear.id in draft.gearIds }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val settings: StateFlow<AppSettings> = container.settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    init {
        if (!isNew) {
            viewModelScope.launch {
                container.startPresetRepository.get(presetId)?.let { preset ->
                    createdAt = preset.createdAt
                    _draft.value = PresetDraft(
                        name = preset.name,
                        icon = PresetIcon.fromName(preset.icon),
                        type = preset.type,
                        routeId = preset.routeId,
                        gearIds = StartPresets.decodeGearIds(preset.gearIds),
                    )
                }
                _loaded.value = true
            }
        }
    }

    fun update(block: (PresetDraft) -> PresetDraft) = _draft.update(block)

    suspend fun save() {
        val draft = _draft.value
        container.startPresetRepository.save(
            StartPresetEntity(
                id = presetId,
                name = draft.name.trim(),
                icon = draft.icon.name,
                type = draft.type,
                routeId = draft.routeId,
                gearIds = StartPresets.encodeGearIds(draft.gearIds),
                createdAt = createdAt,
            ),
        )
    }

    companion object {
        const val ARG_ID = "presetId"
        const val ARG_TYPE = "type"
        const val ARG_ROUTE = "routeId"
        const val ARG_GEAR = "gear"

        val Factory = guruViewModelFactory { app, handle -> PresetEditorViewModel(app, handle) }
    }
}
