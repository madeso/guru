package com.madeso.guru.ui.health

import com.madeso.guru.domain.ExistingMatch
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.madeso.guru.GuruApplication
import com.madeso.guru.data.db.HealthSyncEntity
import com.madeso.guru.data.settings.AppSettings
import com.madeso.guru.domain.DuplicateRules
import com.madeso.guru.domain.HealthDataType
import com.madeso.guru.domain.HealthDeleteBehavior
import com.madeso.guru.healthconnect.HealthConnectManager
import com.madeso.guru.ui.common.guruViewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class HealthConnectViewModel(app: GuruApplication) : ViewModel() {
    private val container = app.container
    private val repo = container.settingsRepository
    val manager: HealthConnectManager = container.healthConnect
    val isAvailable: Boolean = manager.isAvailable

    val settings: StateFlow<AppSettings> =
        repo.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    private val _granted = MutableStateFlow<Set<String>>(emptySet())
    val granted: StateFlow<Set<String>> = _granted.asStateFlow()

    val pendingExport: StateFlow<List<Long>> = manager.observePendingExport()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val exportedCount: StateFlow<Int> = manager.observeExportedCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    /** Progress text of a running export, import or removal; null when idle. */
    private val _busy = MutableStateFlow<String?>(null)
    val busy: StateFlow<String?> = _busy.asStateFlow()

    fun refreshPermissions() {
        viewModelScope.launch { refreshPermissionsNow() }
    }

    suspend fun refreshPermissionsNow(): Set<String> = manager.grantedPermissions().also { _granted.value = it }

    fun setEnabled(value: Boolean) = update { repo.setHealthConnectEnabled(value) }

    /** Apps that imported workouts came from, to prefer one when several recorded the same workout. */
    val sourceApps: StateFlow<List<String>> = manager.observeAllStatus()
        .map { rows ->
            rows.values.filter { it.direction == HealthSyncEntity.IMPORTED }.mapNotNull { it.sourceApp }.distinct().sortedBy { it.lowercase() }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun setPreferredSourceApp(app: String?) = update { repo.setHealthConnectPreferredApp(app) }

    fun setDuplicateRules(rules: DuplicateRules) = update { repo.setHealthConnectDuplicateRules(rules) }

    fun setExistingMatch(value: ExistingMatch) = update { repo.setHealthConnectExistingMatch(value) }

    fun setAppSkipped(packageName: String, skipped: Boolean) = update { repo.setHealthConnectAppSkipped(packageName, skipped) }

    fun appLabel(packageName: String): String = manager.appLabel(packageName)

    val importedCount: StateFlow<Int> = manager.observeImportedCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    suspend fun deleteImported(): String = runBusy("Deleting imported activities…") {
        val count = importedCount.value
        val failed = manager.deleteImported()
        if (failed == 0) "Deleted $count imported activities" else "Deleted ${count - failed}, $failed failed"
    }

    suspend fun storedWriteTypes(): Set<HealthDataType> = repo.current().healthConnect.writeTypes

    suspend fun setWriteTypes(types: Set<HealthDataType>) = repo.setHealthConnectWriteTypes(types)

    fun setAutoSync(value: Boolean) = update { repo.setHealthConnectAutoSync(value) }

    fun setReadWeight(value: Boolean) = update {
        repo.setHealthConnectReadWeight(value)
        if (value) manager.refreshWeight()
    }

    fun setDeleteBehavior(value: HealthDeleteBehavior) = update { repo.setHealthConnectDeleteBehavior(value) }

    suspend fun exportPending(): String {
        val ids = pendingExport.value
        if (ids.isEmpty()) return "Nothing to export"
        return runBusy("Exporting…") {
            val failed = manager.exportAll(ids) { done -> _busy.value = "Exporting $done of ${ids.size}…" }
            if (failed == 0) "Exported ${ids.size} activities" else "Exported ${ids.size - failed}, $failed failed"
        }
    }

    suspend fun removeAll(): String = runBusy("Removing…") {
        manager.removeAll()?.let { "Could not remove: $it" } ?: "Removed Guru data from Health Connect"
    }

    private suspend fun runBusy(label: String, block: suspend () -> String): String {
        _busy.value = label
        return try {
            block()
        } finally {
            _busy.value = null
        }
    }

    private fun update(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }

    companion object {
        val Factory = guruViewModelFactory { app, _ -> HealthConnectViewModel(app) }
    }
}
