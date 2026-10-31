package com.madeso.guru.ui.activities

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.madeso.guru.data.db.ActivityEntity
import com.madeso.guru.data.settings.AppSettings
import com.madeso.guru.ui.common.guruViewModelFactory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class ActivitiesViewModel(
    activities: Flow<List<ActivityEntity>>,
    settings: Flow<AppSettings>,
) : ViewModel() {
    /** Null until the first database load completes. */
    val activities: StateFlow<List<ActivityEntity>?> = activities
        .map<List<ActivityEntity>, List<ActivityEntity>?> { it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val settings: StateFlow<AppSettings> =
        settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    companion object {
        val Factory = guruViewModelFactory { app, _ ->
            ActivitiesViewModel(
                app.container.activityRepository.observeFinished(),
                app.container.settingsRepository.settings,
            )
        }
    }
}
