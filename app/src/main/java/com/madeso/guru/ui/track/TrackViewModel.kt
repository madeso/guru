package com.madeso.guru.ui.track

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.madeso.guru.GuruApplication
import com.madeso.guru.data.db.RouteEntity
import com.madeso.guru.data.settings.AppSettings
import com.madeso.guru.domain.ActivityType
import com.madeso.guru.tracking.TrackingService
import com.madeso.guru.tracking.TrackingState
import com.madeso.guru.ui.common.guruViewModelFactory
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

class TrackViewModel(private val app: GuruApplication) : ViewModel() {
    val state: StateFlow<TrackingState> = app.container.trackingState.state

    val settings: StateFlow<AppSettings> = app.container.settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    val routes: StateFlow<List<RouteEntity>> = app.container.routeRepository.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun start(type: ActivityType, routeId: Long?) = TrackingService.start(app, type, routeId)
    fun pause() = TrackingService.pause(app)
    fun resume() = TrackingService.resume(app)
    fun stop() = TrackingService.stop(app)

    companion object {
        val Factory = guruViewModelFactory { app, _ -> TrackViewModel(app) }
    }
}
