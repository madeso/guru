package com.madeso.guru.ui.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.madeso.guru.GuruApplication
import com.madeso.guru.data.settings.AppSettings
import com.madeso.guru.data.settings.GpsAccuracy
import com.madeso.guru.data.settings.HeartRateSensor
import com.madeso.guru.data.settings.LocationProviderType
import com.madeso.guru.data.settings.MapStyle
import com.madeso.guru.data.settings.ThemeMode
import com.madeso.guru.domain.UnitSystem
import com.madeso.guru.heartrate.FoundSensor
import com.madeso.guru.tracking.TrackingState
import com.madeso.guru.ui.common.guruViewModelFactory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(app: GuruApplication) : ViewModel() {
    private val container = app.container
    private val repo = container.settingsRepository

    val settings: StateFlow<AppSettings> =
        repo.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    val isTracking: StateFlow<Boolean> = container.trackingState.state
        .map { it is TrackingState.Active }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val playServicesAvailable: Boolean = container.locationSourceFactory.isPlayServicesAvailable()

    fun setUnits(value: UnitSystem) = update { repo.setUnits(value) }
    fun setThemeMode(value: ThemeMode) = update { repo.setThemeMode(value) }
    fun setLocationProvider(value: LocationProviderType) = update { repo.setLocationProvider(value) }
    fun setMapStyle(value: MapStyle) = update { repo.setMapStyle(value) }
    fun setGpsAccuracy(value: GpsAccuracy) = update { repo.setGpsAccuracy(value) }
    fun setGpsIntervalSeconds(value: Int) = update { repo.setGpsIntervalSeconds(value) }
    fun setKeepScreenOn(value: Boolean) = update { repo.setKeepScreenOn(value) }
    fun setHeartRateSensor(value: HeartRateSensor?) = update { repo.setHeartRateSensor(value) }

    val heartRateSupported: Boolean = container.heartRateSensors.isSupported

    fun isBluetoothEnabled(): Boolean = container.heartRateSensors.isEnabled

    fun scanHeartRateSensors(): Flow<List<FoundSensor>> = container.heartRateSensors.scan()

    suspend fun exportAll(uri: Uri): Int? = container.gpxExporter.exportAll(uri)

    suspend fun deleteAll() = container.activityRepository.deleteAll()

    private fun update(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }

    companion object {
        val Factory = guruViewModelFactory { app, _ -> SettingsViewModel(app) }
    }
}
