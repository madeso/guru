package com.madeso.guru.ui.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.madeso.guru.data.db.ActivityEntity
import com.madeso.guru.data.settings.AppSettings
import com.madeso.guru.domain.DateRange
import com.madeso.guru.domain.StatsEntry
import com.madeso.guru.domain.StatsPeriod
import com.madeso.guru.domain.UnitSystem
import com.madeso.guru.domain.UsageStatistics
import com.madeso.guru.domain.UsageStats
import com.madeso.guru.ui.common.guruViewModelFactory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.WeekFields
import java.util.Locale

data class StatsUiState(
    val period: StatsPeriod,
    /** 0 is the current period, -1 the one before and so on. */
    val offset: Int,
    /** Null for all time. */
    val range: DateRange?,
    val stats: UsageStats,
    val units: UnitSystem,
)

class StatsViewModel(activities: Flow<List<ActivityEntity>>, settings: Flow<AppSettings>) : ViewModel() {
    private val selection = MutableStateFlow(StatsPeriod.WEEK to 0)

    /** Null until the first database load completes. */
    val state: StateFlow<StatsUiState?> = combine(activities, settings, selection) { list, appSettings, (period, offset) ->
        val zone = ZoneId.systemDefault()
        val range = UsageStatistics.range(
            period,
            LocalDate.now(zone),
            offset,
            WeekFields.of(Locale.getDefault()).firstDayOfWeek,
        )
        StatsUiState(period, offset, range, UsageStatistics.compute(list.map { it.toStatsEntry() }, range, zone), appSettings.units)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun selectPeriod(period: StatsPeriod) {
        selection.value = period to 0
    }

    fun previous() {
        selection.value = selection.value.let { (period, offset) -> period to offset - 1 }
    }

    fun next() {
        selection.value = selection.value.let { (period, offset) -> period to minOf(offset + 1, 0) }
    }

    companion object {
        val Factory = guruViewModelFactory { app, _ ->
            StatsViewModel(app.container.activityRepository.observeFinished(), app.container.settingsRepository.settings)
        }
    }
}

private fun ActivityEntity.toStatsEntry() = StatsEntry(type, startTime, durationMs, distanceMeters, steps, calories)
