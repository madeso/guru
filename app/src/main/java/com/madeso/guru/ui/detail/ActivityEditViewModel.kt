package com.madeso.guru.ui.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.madeso.guru.GuruApplication
import com.madeso.guru.data.db.ActivityEntity
import com.madeso.guru.data.db.GearUsage
import com.madeso.guru.data.db.HealthSyncEntity
import com.madeso.guru.data.settings.AppSettings
import com.madeso.guru.domain.ActivityType
import com.madeso.guru.ui.common.guruViewModelFactory
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Edits a finished activity's type and gear. The draft lives in [handle] so it survives process death. */
class ActivityEditViewModel(app: GuruApplication, private val handle: SavedStateHandle) : ViewModel() {
    private val container = app.container
    val activityId: Long = checkNotNull(handle.get<Long>(DetailViewModel.ARG_ID))

    val activity: StateFlow<ActivityEntity?> = container.activityRepository.observe(activityId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val settings: StateFlow<AppSettings> = container.settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    private val linkedGear = container.gearRepository.observeForActivity(activityId)

    /** Gear offered: everything not retired plus whatever is already linked. */
    val selectableGear: StateFlow<List<GearUsage>> = combine(container.gearRepository.observeUsage(), linkedGear) { all, used ->
        val usedIds = used.map { it.gear.id }.toSet()
        all.filter { !it.gear.retired || it.gear.id in usedIds }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Null until the stored values have been loaded into the draft. */
    val type: StateFlow<String?> = handle.getStateFlow(KEY_TYPE, null)
    val gearIds: StateFlow<LongArray?> = handle.getStateFlow(KEY_GEAR, null)

    init {
        if (handle.get<String>(KEY_TYPE) == null) {
            viewModelScope.launch {
                val stored = container.activityRepository.get(activityId) ?: return@launch
                handle[KEY_GEAR] = linkedGear.first().map { it.gear.id }.toLongArray()
                handle[KEY_TYPE] = stored.type.name
            }
        }
    }

    fun selectType(type: ActivityType) {
        handle[KEY_TYPE] = type.name
    }

    fun selectGear(ids: Set<Long>) {
        handle[KEY_GEAR] = ids.toLongArray()
    }

    suspend fun save() {
        val type = ActivityType.entries.firstOrNull { it.name == type.value } ?: return
        // Calories of activities imported from Health Connect came from the other app; keep them.
        val imported = container.healthConnect.getStatus(activityId)?.direction == HealthSyncEntity.IMPORTED
        container.activityRepository.updateType(activityId, type, keepCalories = imported)
        container.gearRepository.setActivityGear(activityId, gearIds.value?.toSet().orEmpty())
        // Not tied to this screen, which closes right after saving.
        container.appScope.launch { container.healthConnect.onActivityEdited(activityId) }
    }

    companion object {
        private const val KEY_TYPE = "edit_type"
        private const val KEY_GEAR = "edit_gear"
        val Factory = guruViewModelFactory { app, handle -> ActivityEditViewModel(app, handle) }
    }
}
