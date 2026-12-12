package com.madeso.guru.ui.settings

import com.madeso.guru.domain.SoundKind
import com.madeso.guru.domain.SoundUse
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.madeso.guru.domain.GoalReachedAction
import com.madeso.guru.domain.SpeechPart
import com.madeso.guru.GuruApplication
import com.madeso.guru.data.settings.AppSettings
import com.madeso.guru.data.settings.CollectionView
import com.madeso.guru.data.settings.GpsAccuracy
import com.madeso.guru.data.settings.HeartRateSensor
import com.madeso.guru.data.settings.LocationProviderType
import com.madeso.guru.data.settings.MapStyle
import com.madeso.guru.data.settings.StartScreen
import com.madeso.guru.data.settings.ThemeMode
import com.madeso.guru.domain.ActivityRowSettings
import com.madeso.guru.domain.ActivityType
import com.madeso.guru.domain.Formatters
import com.madeso.guru.domain.GhostMode
import com.madeso.guru.domain.HomeAgainAction
import com.madeso.guru.domain.HomeAgainNotify
import com.madeso.guru.domain.HomeAgainTrigger
import com.madeso.guru.domain.MapColors
import com.madeso.guru.domain.MapLineColors
import com.madeso.guru.domain.ServerUrls
import com.madeso.guru.domain.Sex
import com.madeso.guru.domain.UnitSystem
import com.madeso.guru.domain.WeekStart
import com.madeso.guru.heartrate.FoundSensor
import com.madeso.guru.heartrate.SensorDiagnostics
import com.madeso.guru.location.currentWifiNetworkName
import com.madeso.guru.location.nearbyWifiNames
import com.madeso.guru.tracking.TrackingState
import com.madeso.guru.ui.common.guruViewModelFactory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Year

class SettingsViewModel(private val app: GuruApplication) : ViewModel() {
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
    fun setWeekStart(value: WeekStart) = update { repo.setWeekStart(value) }
    fun setStatsWeekNumbers(value: Boolean) = update { repo.setStatsWeekNumbers(value) }
    fun setLocationProvider(value: LocationProviderType) = update { repo.setLocationProvider(value) }
    fun setMapStyle(value: MapStyle) = update { repo.setMapStyle(value) }
    fun setMapColors(value: MapColors) = update { repo.setMapColors(value) }
    fun setMapLineColors(value: MapLineColors) = update { repo.setMapLineColors(value) }
    fun setGpsAccuracy(value: GpsAccuracy) = update { repo.setGpsAccuracy(value) }
    fun setGpsIntervalSeconds(value: Int) = update { repo.setGpsIntervalSeconds(value) }
    fun setKeepScreenOn(value: Boolean) = update { repo.setKeepScreenOn(value) }
    fun setStartScreen(value: StartScreen) = update { repo.setStartScreen(value) }
    fun setTrackWhileRecording(value: Boolean) = update { repo.setTrackWhileRecording(value) }
    fun setWeatherEnabled(value: Boolean) = update { repo.setWeatherEnabled(value) }
    fun setIntervalVoice(value: Boolean) = update { repo.setIntervalVoice(value) }
    fun setIntervalSound(value: Boolean) = update { repo.setIntervalSound(value) }
    fun setSoundOn(use: SoundUse, value: Boolean) = update { repo.setSoundOn(use, value) }
    fun setGpsAlerts(value: com.madeso.guru.domain.GpsAlertSettings) = update { repo.setGpsAlerts(value) }
    fun setRouteAlerts(value: com.madeso.guru.domain.RouteAlertSettings) = update { repo.setRouteAlerts(value) }
    fun setSoundKind(use: SoundUse, value: SoundKind) = update { repo.setSoundKind(use, value) }
    fun setNotificationSound(use: SoundUse, uri: String?) = update { repo.setNotificationSound(use, uri) }
    fun setMelody(use: SoundUse, id: String) = update { repo.setMelody(use, id) }
    fun deleteSong(id: String) = update { repo.deleteSong(id) }

    /** Saves a random melody as a new one of the user's and returns its id. */
    fun addRandomSong(): String {
        val id = com.madeso.guru.domain.Songs.newId(settings.value.songs)
        val song = com.madeso.guru.domain.Songs.random(kotlin.random.Random.Default, id, "Random ${id.removePrefix(com.madeso.guru.domain.Songs.CUSTOM_PREFIX)}")
        update { repo.saveSong(song) }
        return id
    }
    fun setIntervalSpeech(parts: List<SpeechPart>) = update { repo.setIntervalSpeech(parts) }
    fun setSpeechPhrases(value: com.madeso.guru.domain.SpeechPhrases) = update { repo.setSpeechPhrases(value) }
    fun setSpeechSample(value: com.madeso.guru.domain.SpeechSample?) = update { repo.setSpeechSample(value) }
    fun setEncouragementEnabled(value: Boolean) = update { repo.setEncouragementEnabled(value) }
    fun setEncouragementDistanceMeters(value: Int) = update { repo.setEncouragementDistanceMeters(value) }
    fun setEncouragementMinutes(value: Int) = update { repo.setEncouragementMinutes(value) }
    fun setEncouragementVoice(value: Boolean) = update { repo.setEncouragementVoice(value) }
    fun setEncouragementSound(value: Boolean) = update { repo.setEncouragementSound(value) }
    fun setEncouragementText(value: String) = update { repo.setEncouragementText(value) }
    fun setGoalNotify(value: Boolean) = update { repo.setGoalNotify(value) }
    fun setGoalVoice(value: Boolean) = update { repo.setGoalVoice(value) }
    fun setGoalSpeech(value: String) = update { repo.setGoalSpeech(value) }
    fun setGoalSound(value: Boolean) = update { repo.setGoalSound(value) }
    fun setGoalAction(value: GoalReachedAction) = update { repo.setGoalAction(value) }
    fun setRememberGoal(value: Boolean) = update { repo.setRememberedGoal(value, settings.value.savedGoal) }
    fun setSpeechRate(value: Float) = update { repo.setSpeechRate(value) }
    fun setSpeechPitch(value: Float) = update { repo.setSpeechPitch(value) }
    fun setRotateMap(value: Boolean) = update { repo.setRotateMap(value) }
    fun setActivitiesView(value: CollectionView) = update { repo.setActivitiesView(value) }
    fun setRoutesView(value: CollectionView) = update { repo.setRoutesView(value) }
    fun setCalendarPastWeeks(value: Int) = update { repo.setCalendarPastWeeks(value) }
    fun setCalendarWeekNumbers(value: Boolean) = update { repo.setCalendarWeekNumbers(value) }
    fun setCalendarFutureWeeks(value: Int) = update { repo.setCalendarFutureWeeks(value) }
    fun setGhostMode(value: GhostMode) = update { repo.setGhostMode(value) }
    fun setActivityRow(value: ActivityRowSettings) = update { repo.setActivityRow(value) }
    fun setRouteRow(value: com.madeso.guru.domain.RouteRowSettings) = update { repo.setRouteRow(value) }

    /** Shows or hides ghosts of [type] when only some ghosts are shown. */
    fun setGhostShown(type: ActivityType, shown: Boolean) = update {
        val hidden = repo.current().ghostHiddenTypes
        repo.setGhostHiddenTypes(if (shown) hidden - type else hidden + type)
    }

    /** Types the user has activities of, to choose which get ghosts. */
    val activityTypes: StateFlow<List<ActivityType>> = container.activityRepository.observeFinished()
        .map { list -> list.map { it.type }.distinct().sortedBy { it.label } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    fun setHomeAgainEnabled(value: Boolean) = update { repo.setHomeAgainEnabled(value) }
    fun addHomeWifi(value: String?) = update { repo.addHomeWifi(value) }
    fun removeHomeWifi(value: String) = update { repo.removeHomeWifi(value) }
    fun setHomeAgainMinutes(value: Int) = update { repo.setHomeAgainMinutes(value) }
    fun setHomeAgainAction(value: HomeAgainAction) = update { repo.setHomeAgainAction(value) }
    fun setHomeAgainNotify(value: HomeAgainNotify) = update { repo.setHomeAgainNotify(value) }
    fun setHomeAgainNotifySeconds(value: Int) = update { repo.setHomeAgainNotifySeconds(value) }
    fun setHomeAgainTrigger(value: HomeAgainTrigger) = update { repo.setHomeAgainTrigger(value) }
    fun addHomeWifis(values: Collection<String>) = update { values.forEach { repo.addHomeWifi(it) } }
    fun forgetKnownWifis() = update { repo.forgetKnownWifis() }
    fun setRememberWifis(value: Boolean) = update { repo.setRememberWifis(value) }

    /** The Wi-Fi the phone is on, remembered for later; null when none could be read. */
    suspend fun currentWifi(): String? = app.currentWifiNetworkName()?.also { repo.rememberWifi(it) }

    /** Wi-Fi networks in range, while collected. */
    fun nearbyWifis(): Flow<List<String>> = app.nearbyWifiNames(NEARBY_SCAN_EVERY_MS)
    fun setHeartRateSensor(value: HeartRateSensor?) = update { repo.setHeartRateSensor(value) }
    fun setSex(value: Sex?) = update { repo.setSex(value) }

    /** Returns false if [text] is not a plausible weight; an empty value clears it. */
    fun setWeight(text: String, units: UnitSystem): Boolean {
        if (text.isBlank()) {
            update { repo.setWeightKg(null) }
            return true
        }
        val kg = text.trim().replace(',', '.').toDoubleOrNull()?.let { Formatters.weightToKg(it, units) }
        if (kg == null || kg !in 20.0..400.0) return false
        update { repo.setWeightKg(kg) }
        return true
    }

    /** Returns false if [text] is not a plausible birth year; an empty value clears it. */
    fun setBirthYear(text: String): Boolean {
        if (text.isBlank()) {
            update { repo.setBirthYear(null) }
            return true
        }
        val year = text.trim().toIntOrNull()
        if (year == null || year !in 1900..Year.now().value) return false
        update { repo.setBirthYear(year) }
        return true
    }

    /** Returns false if [text] is not a usable routing server URL; an empty value restores the default. */
    fun setRoutingServerUrl(text: String): Boolean {
        val url = if (text.isBlank()) ServerUrls.DEFAULT_ROUTING_URL else ServerUrls.normalizeRoutingUrl(text) ?: return false
        update { repo.setRoutingServerUrl(url) }
        return true
    }

    val heartRateSupported: Boolean = container.heartRateSensors.isSupported

    fun isBluetoothEnabled(): Boolean = container.heartRateSensors.isEnabled

    fun scanHeartRateSensors(): Flow<List<FoundSensor>> = container.heartRateSensors.scan()

    /** The heart rate sensor connection, shown on the heart rate page. */
    val sensorDiagnostics: StateFlow<SensorDiagnostics> = container.heartRateLink.diagnostics

    /** Keeps the sensor connected while the heart rate page is shown, so its details are live. */
    suspend fun watchSensor(sensor: HeartRateSensor) {
        container.heartRateLink.events(sensor, user = "heart rate settings").collect {}
    }

    suspend fun exportAll(uri: Uri): Int? = container.gpxExporter.exportAll(uri)

    val hasHealthConnectData: StateFlow<Boolean> = container.healthConnect.observeExportedCount()
        .map { it > 0 }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val errorCount: StateFlow<Int> = container.errorLog.observeCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    /** Returns an error message if the Health Connect copy could not be removed; nothing is deleted then. */
    suspend fun deleteAll(alsoFromHealthConnect: Boolean): String? {
        if (alsoFromHealthConnect) {
            container.healthConnect.removeAll()?.let { return "Could not remove from Health Connect: $it" }
        }
        container.activityRepository.deleteAll()
        container.routeRepository.deleteAll()
        container.gearRepository.deleteAll()
        container.startPresetRepository.deleteAll()
        container.planRepository.deleteAll()
        container.intervalRepository.deleteAll()
        // The sync history describes deleted activities, so it goes too.
        container.healthConnect.clearHistory()
        return null
    }

    private fun update(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }

    companion object {
        val Factory = guruViewModelFactory { app, _ -> SettingsViewModel(app) }

        /** Scanning often while the network picker is open; Android throttles it anyway. */
        private const val NEARBY_SCAN_EVERY_MS = 10_000L
    }
}
