package com.madeso.guru.ui.types

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.health.connect.client.records.ExerciseSessionRecord
import com.madeso.guru.GuruApplication
import com.madeso.guru.data.TypeUsage
import com.madeso.guru.domain.ActivityCategory
import com.madeso.guru.domain.ActivityTypeCatalog
import com.madeso.guru.domain.ActivityTypeInfo
import com.madeso.guru.domain.ActivityTypes
import com.madeso.guru.domain.EnergyFormula
import com.madeso.guru.ui.common.guruViewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The type list, categories and the Health Connect mapping. */
class ActivityTypesViewModel(app: GuruApplication) : ViewModel() {
    private val repository = app.container.activityTypes

    val catalog: StateFlow<ActivityTypeCatalog> = repository.catalog.filterNotNull()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ActivityTypes.catalog)

    fun moveType(key: String, delta: Int) {
        viewModelScope.launch { repository.moveType(key, delta) }
    }

    fun moveCategory(key: String, delta: Int) {
        viewModelScope.launch { repository.moveCategory(key, delta) }
    }

    fun saveCategory(category: ActivityCategory) {
        viewModelScope.launch { repository.saveCategory(category) }
    }

    fun deleteCategory(key: String, replacement: String) {
        viewModelScope.launch { repository.deleteCategory(key, replacement) }
    }

    fun restoreDefaults() {
        viewModelScope.launch { repository.restoreDefaults() }
    }

    fun setImportMapping(exerciseType: Int, typeKey: String?) {
        viewModelScope.launch { repository.setImportMapping(exerciseType, typeKey) }
    }

    fun setExportType(key: String, exerciseType: Int) {
        viewModelScope.launch { repository.setExportType(key, exerciseType) }
    }

    companion object {
        val Factory = guruViewModelFactory { app, _ -> ActivityTypesViewModel(app) }
    }
}

/** A type as typed in the editor. */
data class TypeDraft(
    val label: String,
    val categoryKey: String,
    val icon: String,
    val met: String,
    val showsSpeed: Boolean,
    val countsSteps: Boolean,
    val formula: EnergyFormula,
    val exerciseType: Int,
) {
    val parsedMet: Double? get() = met.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 && it < 30 }
    val valid: Boolean get() = label.isNotBlank() && parsedMet != null
}

/** Adds or edits one type; nothing is stored until [save]. Kept while the icon picker is shown. */
class ActivityTypeEditorViewModel(app: GuruApplication, handle: SavedStateHandle) : ViewModel() {
    private val repository = app.container.activityTypes

    /** Blank for a new type. */
    val key: String = handle.get<String>(ARG_KEY).orEmpty().takeIf { ActivityTypes.catalog.infos.any { info -> info.key == it } }.orEmpty()
    val isNew: Boolean get() = key.isEmpty()

    private val mutableDraft = MutableStateFlow(initialDraft())
    val draft: StateFlow<TypeDraft> = mutableDraft.asStateFlow()

    private fun initialDraft(): TypeDraft {
        val catalog = ActivityTypes.catalog
        val info = catalog.infos.firstOrNull { it.key == key }
        if (info != null) {
            return TypeDraft(info.label, info.categoryKey, info.icon, formatMet(info.met), info.showsSpeed, info.countsSteps, info.formula, info.exerciseType)
        }
        val category = catalog.categories.firstOrNull()
        return TypeDraft(
            label = "",
            categoryKey = category?.key.orEmpty(),
            icon = category?.icon ?: ActivityCategory.DEFAULT_ICON,
            met = "5",
            showsSpeed = false,
            countsSteps = true,
            formula = EnergyFormula.MET,
            exerciseType = ExerciseSessionRecord.EXERCISE_TYPE_OTHER_WORKOUT,
        )
    }

    fun update(change: (TypeDraft) -> TypeDraft) = mutableDraft.update(change)

    /** Stores the type; false when the draft isn't valid. */
    suspend fun save(): Boolean {
        val d = mutableDraft.value
        val met = d.parsedMet ?: return false
        if (d.label.isBlank()) return false
        repository.saveType(
            ActivityTypeInfo(key, d.label.trim(), d.categoryKey, d.icon, met, d.showsSpeed, d.countsSteps, d.formula, d.exerciseType),
        )
        return true
    }

    suspend fun usage(): TypeUsage = repository.usage(key)

    suspend fun delete(replacement: String) {
        if (!isNew) repository.deleteType(key, replacement)
    }

    companion object {
        const val ARG_KEY = "key"
        val Factory = guruViewModelFactory { app, handle -> ActivityTypeEditorViewModel(app, handle) }

        fun formatMet(met: Double): String =
            if (met == Math.floor(met)) met.toLong().toString() else met.toString()
    }
}