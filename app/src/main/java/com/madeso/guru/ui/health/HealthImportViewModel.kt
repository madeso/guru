package com.madeso.guru.ui.health

import com.madeso.guru.domain.ExistingMatch
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.madeso.guru.GuruApplication
import com.madeso.guru.data.settings.HealthConnectSettings
import com.madeso.guru.domain.DuplicateRules
import com.madeso.guru.domain.HealthImport
import com.madeso.guru.domain.ImportApp
import com.madeso.guru.domain.ImportPlanItem
import com.madeso.guru.domain.ImportSource
import com.madeso.guru.ui.common.guruViewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What an import would do with the current settings; recomputed whenever they change. */
data class ImportPreview(
    val loading: Boolean = true,
    val error: String? = null,
    val plan: List<ImportPlanItem> = emptyList(),
    val apps: List<ImportApp> = emptyList(),
    val settings: HealthConnectSettings = HealthConnectSettings(),
) {
    val toImport: List<ImportPlanItem> get() = plan.filter { it.decision.imports }
}

/**
 * Reads Health Connect once and shows how [HealthImport.plan] treats every workout; settings edited here are
 * stored right away and the plan follows them. Import then stores exactly the planned workouts.
 */
class HealthImportViewModel(app: GuruApplication, handle: SavedStateHandle) : ViewModel() {
    private val repo = app.container.settingsRepository
    private val manager = app.container.healthConnect
    val allHistory: Boolean = handle.get<Boolean>(ARG_ALL) ?: false

    private val source = MutableStateFlow<Result<ImportSource>?>(null)

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    val preview: StateFlow<ImportPreview> = combine(source, repo.settings.map { it.healthConnect }) { result, hc ->
        when {
            result == null -> ImportPreview(settings = hc)
            result.isFailure -> ImportPreview(loading = false, error = result.exceptionOrNull()?.message ?: "Could not read Health Connect", settings = hc)
            else -> {
                val data = result.getOrThrow()
                ImportPreview(
                    loading = false,
                    plan = HealthImport.plan(data, hc.duplicateRules, hc.preferredSourceApp, hc.skippedApps, hc.existingMatch),
                    apps = HealthImport.apps(data, hc.skippedApps),
                    settings = hc,
                )
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ImportPreview())

    init {
        reload()
    }

    fun reload() {
        source.value = null
        viewModelScope.launch { source.value = runCatching { manager.previewImport(allHistory) } }
    }

    fun setDuplicateRules(rules: DuplicateRules) = update { repo.setHealthConnectDuplicateRules(rules) }

    fun setPreferredSourceApp(app: String?) = update { repo.setHealthConnectPreferredApp(app) }

    fun setExistingMatch(value: ExistingMatch) = update { repo.setHealthConnectExistingMatch(value) }

    fun setAppSkipped(packageName: String, skipped: Boolean) = update { repo.setHealthConnectAppSkipped(packageName, skipped) }

    /** Imports the workouts the preview shows as imported; returns a message for the user. */
    suspend fun import(): String {
        val ids = preview.value.toImport.map { it.session.id }.toSet()
        if (ids.isEmpty()) return "Nothing to import"
        _busy.value = true
        return try {
            val result = manager.import(allHistory, only = ids)
            buildString {
                append("Imported ${result.imported} activities")
                if (result.skipped > 0) append(", skipped ${result.skipped}")
                if (result.routesNeedingConsent > 0) {
                    append(". ${result.routesNeedingConsent} routes need your consent: open the activity and tap Get route")
                }
            }
        } catch (e: Exception) {
            "Import failed: ${e.message}"
        } finally {
            _busy.value = false
        }
    }

    private fun update(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }

    companion object {
        const val ARG_ALL = "all"
        val Factory = guruViewModelFactory { app, handle -> HealthImportViewModel(app, handle) }
    }
}
