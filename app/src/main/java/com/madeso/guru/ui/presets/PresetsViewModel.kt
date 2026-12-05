package com.madeso.guru.ui.presets

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.madeso.guru.GuruApplication
import com.madeso.guru.data.IntervalRepository
import com.madeso.guru.data.PlanRepository
import com.madeso.guru.data.db.PlanWithDetails
import com.madeso.guru.data.db.StartPresetEntity
import com.madeso.guru.domain.ActivityType
import com.madeso.guru.domain.IntervalPlan
import com.madeso.guru.domain.PlanEventRef
import com.madeso.guru.domain.Plans
import com.madeso.guru.domain.ActivityGoal
import com.madeso.guru.domain.ActivityGoals
import com.madeso.guru.domain.DisplayIcon
import com.madeso.guru.domain.StartPresets
import com.madeso.guru.domain.UnitSystem
import com.madeso.guru.tracking.TrackingState
import com.madeso.guru.ui.common.guruViewModelFactory
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** A preset with the names of its route and usable gear, and what no longer exists. */
data class PresetItem(
    val preset: StartPresetEntity,
    /** Null for the activity type's icon. */
    val icon: DisplayIcon?,
    val routeName: String?,
    val routeMissing: Boolean,
    val gearNames: List<String>,
    val unavailableGear: Int,
    val interval: IntervalPlan? = null,
    val intervalMissing: Boolean = false,
    val goal: ActivityGoal? = null,
)

/** A plan event due today, offered as a start preset, e.g. "Monday run" from "Beginner 5K", week 2. */
data class PlanPreset(
    val ref: PlanEventRef,
    val planId: Long,
    val title: String,
    val planName: String,
    val week: Int,
    val type: ActivityType,
    val interval: IntervalPlan?,
)

class PresetsViewModel(app: GuruApplication) : ViewModel() {
    private val container = app.container

    /** Today's events of followed plans that offer start presets. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val planPresets: StateFlow<List<PlanPreset>> = container.planRepository.observePlans()
        .mapLatest { plans -> todaysPlanPresets(plans) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private suspend fun todaysPlanPresets(plans: List<PlanWithDetails>): List<PlanPreset> {
        val today = LocalDate.now()
        val locale = Locale.getDefault()
        return plans.filter { it.plan.autoPresets && it.plan.startEpochDay != null }.flatMap { details ->
            Plans.dueToday(PlanRepository.occurrences(details, today)).map { occurrence ->
                PlanPreset(
                    ref = PlanEventRef(occurrence.event.id, occurrence.index),
                    planId = details.plan.id,
                    title = Plans.occurrenceTitle(occurrence, locale),
                    planName = details.plan.name,
                    week = occurrence.event.week,
                    type = occurrence.event.type,
                    interval = occurrence.event.intervalId?.let { container.intervalRepository.plan(it) },
                )
            }
        }
    }

    fun usePlanEvent(ref: PlanEventRef) = container.startPresetRepository.requestPlanUse(ref)

    /** Null until the first database load completes. */
    val presets: StateFlow<List<PresetItem>?> = combine(
        container.startPresetRepository.observeAll(),
        container.routeRepository.observeAll(),
        container.gearRepository.observeUsage(),
        container.intervalRepository.observePrograms(),
        container.intervalRepository.observeTypes(),
    ) { presets, routes, gear, programs, types ->
        val typesById = types.associateBy { it.id }
        val intervals = programs.associate { it.program.id to IntervalRepository.toPlan(it, typesById) }
        val routeNames = routes.associate { it.id to it.name }
        val usableGear = gear.filterNot { it.gear.retired }.associate { it.gear.id to it.gear.name }
        presets.map { preset ->
            val gearIds = StartPresets.decodeGearIds(preset.gearIds)
            val gearNames = gearIds.mapNotNull { usableGear[it] }.sorted()
            PresetItem(
                preset = preset,
                icon = StartPresets.icon(preset.icon),
                routeName = preset.routeId?.let { routeNames[it] },
                routeMissing = preset.routeId != null && preset.routeId !in routeNames,
                gearNames = gearNames,
                unavailableGear = gearIds.size - gearNames.size,
                interval = preset.intervalId?.let { intervals[it] },
                intervalMissing = preset.intervalId != null && preset.intervalId !in intervals,
                goal = ActivityGoals.decode(preset.goal),
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val units: StateFlow<UnitSystem> = container.settingsRepository.settings.map { it.units }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UnitSystem.METRIC)

    /** Presets can't be used while an activity is being tracked or counted down to. */
    val tracking: StateFlow<Boolean> = container.trackingState.state
        .map { it !is TrackingState.Idle }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun use(id: Long) = container.startPresetRepository.requestUse(id)

    fun delete(id: Long) {
        viewModelScope.launch { container.startPresetRepository.delete(id) }
    }

    companion object {
        val Factory = guruViewModelFactory { app, _ -> PresetsViewModel(app) }
    }
}
