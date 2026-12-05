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
import com.madeso.guru.data.IntervalRepository
import com.madeso.guru.domain.ActivityGoal
import com.madeso.guru.domain.ActivityGoals
import com.madeso.guru.domain.IntervalPlan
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
    /** A [com.madeso.guru.domain.DisplayIcon] id, or null for the activity type's icon. */
    val icon: String? = null,
    val type: ActivityType = ActivityType.RUN,
    val routeId: Long? = null,
    val gearIds: Set<Long> = emptySet(),
    val intervalId: Long? = null,
    val goal: ActivityGoal? = null,
    /** Null keeps the current countdown. */
    val countdownSeconds: Int? = null,
    /** Null keeps the current encouragement setting. */
    val encouragement: Boolean? = null,
    /** How often, with [encouragement] on; null keeps the current setting. */
    val encouragementDistanceMeters: Int? = null,
    val encouragementMinutes: Int? = null,
)

class PresetEditorViewModel(app: GuruApplication, handle: SavedStateHandle) : ViewModel() {
    private val container = app.container
    private val presetId: Long = handle.get<Long>(ARG_ID)?.takeIf { it > 0 } ?: 0L
    private var createdAt = System.currentTimeMillis()

    val isNew: Boolean = presetId == 0L

    private val _draft = MutableStateFlow(
        PresetDraft(
            type = handle.get<String>(ARG_TYPE)?.let { name -> ActivityType.fromName(name) }
                ?: ActivityType.defaultFor(),
            routeId = handle.get<Long>(ARG_ROUTE)?.takeIf { it > 0 },
            gearIds = handle.get<String>(ARG_GEAR)?.let(StartPresets::decodeGearIds).orEmpty(),
            intervalId = handle.get<Long>(ARG_INTERVAL)?.takeIf { it > 0 },
            goal = ActivityGoals.decode(handle.get<String>(ARG_GOAL)),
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

    /** Interval programs to pick from. */
    val intervals: StateFlow<List<IntervalPlan>> = combine(
        container.intervalRepository.observePrograms(),
        container.intervalRepository.observeTypes(),
    ) { programs, types ->
        val byId = types.associateBy { it.id }
        programs.map { IntervalRepository.toPlan(it, byId) }.filter { it.sections.isNotEmpty() }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val settings: StateFlow<AppSettings> = container.settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    init {
        // Save as preset on the Track screen (it passes the type) also takes the current encouragement.
        if (isNew && handle.contains(ARG_TYPE) && handle.get<String>(ARG_TYPE) != null) {
            viewModelScope.launch {
                val current = container.settingsRepository.current()
                _draft.update {
                    it.copy(
                        encouragement = current.encouragementEnabled,
                        encouragementDistanceMeters = current.encouragementDistanceMeters.takeIf { current.encouragementEnabled },
                        encouragementMinutes = current.encouragementMinutes.takeIf { current.encouragementEnabled },
                    )
                }
            }
        }
        if (!isNew) {
            viewModelScope.launch {
                container.startPresetRepository.get(presetId)?.let { preset ->
                    createdAt = preset.createdAt
                    _draft.value = PresetDraft(
                        name = preset.name,
                        icon = StartPresets.icon(preset.icon)?.id,
                        type = preset.type,
                        routeId = preset.routeId,
                        gearIds = StartPresets.decodeGearIds(preset.gearIds),
                        intervalId = preset.intervalId,
                        goal = ActivityGoals.decode(preset.goal),
                        countdownSeconds = preset.countdownSeconds,
                        encouragement = preset.encouragement,
                        encouragementDistanceMeters = preset.encouragementDistanceMeters,
                        encouragementMinutes = preset.encouragementMinutes,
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
                icon = draft.icon.orEmpty(),
                type = draft.type,
                routeId = draft.routeId,
                gearIds = StartPresets.encodeGearIds(draft.gearIds),
                createdAt = createdAt,
                intervalId = draft.intervalId,
                // A goal is only used without an interval.
                goal = draft.goal?.takeIf { it.isSet && draft.intervalId == null }?.let(ActivityGoals::encode).orEmpty(),
                countdownSeconds = draft.countdownSeconds,
                encouragement = draft.encouragement,
                encouragementDistanceMeters = draft.encouragementDistanceMeters.takeIf { draft.encouragement == true },
                encouragementMinutes = draft.encouragementMinutes.takeIf { draft.encouragement == true },
            ),
        )
    }

    companion object {
        const val ARG_ID = "presetId"
        const val ARG_TYPE = "type"
        const val ARG_ROUTE = "routeId"
        const val ARG_GEAR = "gear"
        const val ARG_INTERVAL = "interval"
        const val ARG_GOAL = "goal"

        val Factory = guruViewModelFactory { app, handle -> PresetEditorViewModel(app, handle) }
    }
}
