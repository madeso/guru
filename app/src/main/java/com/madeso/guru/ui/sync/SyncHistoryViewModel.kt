package com.madeso.guru.ui.sync

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.madeso.guru.data.db.SyncRunEntity
import com.madeso.guru.data.db.SyncRunItemEntity
import com.madeso.guru.data.db.SyncRunWithItems
import com.madeso.guru.domain.ActivityType
import com.madeso.guru.domain.HealthDataType
import com.madeso.guru.domain.SyncAction
import com.madeso.guru.domain.SyncHistory
import com.madeso.guru.domain.SyncItem
import com.madeso.guru.domain.SyncOperation
import com.madeso.guru.domain.SyncStatus
import com.madeso.guru.domain.SyncTrigger
import com.madeso.guru.healthconnect.HealthConnectManager
import com.madeso.guru.ui.common.guruViewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** A sync run decoded for display. */
data class SyncRunUi(
    val id: Long,
    val operation: SyncOperation,
    val trigger: SyncTrigger,
    val startedAt: Long,
    val finishedAt: Long,
    val status: SyncStatus,
    val summary: String,
    val error: String?,
    val revertOf: Long?,
    val revertedBy: Long?,
    val canRevert: Boolean,
    val items: List<SyncItemUi>,
)

data class SyncItemUi(
    val activityId: Long?,
    val activityType: ActivityType?,
    val activityStart: Long?,
    val action: SyncAction,
    val types: List<HealthDataType>,
    val message: String?,
    val warning: String? = null,
)

private fun SyncRunItemEntity.toUi() = SyncItemUi(
    activityId = activityId,
    activityType = ActivityType.entries.firstOrNull { it.name == activityType },
    activityStart = activityStart,
    action = SyncHistory.action(action),
    types = types.split(',').mapNotNull { name -> HealthDataType.entries.firstOrNull { it.name == name } },
    message = message,
    warning = warning,
)

fun SyncRunWithItems.toUi(): SyncRunUi {
    val r: SyncRunEntity = run
    val items = items.map { it.toUi() }
    val operation = SyncHistory.operation(r.operation)
    val actions = items.map { it.action }
    return SyncRunUi(
        id = r.id,
        operation = operation,
        trigger = SyncHistory.trigger(r.trigger),
        startedAt = r.startedAt,
        finishedAt = r.finishedAt,
        status = SyncHistory.status(actions, r.error, items.count { it.warning != null }),
        summary = SyncHistory.summary(actions, r.skipped, items.count { it.warning != null }),
        error = r.error,
        revertOf = r.revertOf,
        revertedBy = r.revertedBy,
        canRevert = SyncHistory.canRevert(operation, items.map { SyncItem(it.activityId, it.action) }, r.revertedBy),
        items = items,
    )
}

class SyncHistoryViewModel(manager: HealthConnectManager) : ViewModel() {
    /** Newest first; null until the first database load completes. */
    val runs: StateFlow<List<SyncRunUi>?> = manager.observeHistory()
        .map<List<SyncRunWithItems>, List<SyncRunUi>?> { list -> list.map { it.toUi() } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    companion object {
        val Factory = guruViewModelFactory { app, _ -> SyncHistoryViewModel(app.container.healthConnect) }
    }
}

class SyncRunViewModel(private val manager: HealthConnectManager, handle: SavedStateHandle) : ViewModel() {
    val runId: Long = checkNotNull(handle.get<Long>(ARG_ID))

    /** A run that is gone (e.g. pruned, or history cleared) is [RunState.Missing]. */
    val run: StateFlow<RunState> = manager.observeRun(runId)
        .map { it?.toUi()?.let(RunState::Loaded) ?: RunState.Missing }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RunState.Loading)

    private val _reverting = MutableStateFlow(false)
    val reverting: StateFlow<Boolean> = _reverting.asStateFlow()

    /** Returns a message for the user. */
    suspend fun revert(): String {
        _reverting.value = true
        return try {
            manager.revert(runId)?.let { "Revert incomplete: $it" } ?: "Reverted"
        } finally {
            _reverting.value = false
        }
    }

    sealed interface RunState {
        data object Loading : RunState
        data object Missing : RunState
        data class Loaded(val run: SyncRunUi) : RunState
    }

    companion object {
        const val ARG_ID = "id"
        val Factory = guruViewModelFactory { app, handle -> SyncRunViewModel(app.container.healthConnect, handle) }
    }
}
