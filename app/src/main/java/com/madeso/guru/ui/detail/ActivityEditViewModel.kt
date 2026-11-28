package com.madeso.guru.ui.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.madeso.guru.GuruApplication
import com.madeso.guru.data.db.ActivityEntity
import com.madeso.guru.data.db.GearUsage
import com.madeso.guru.data.db.HealthSyncEntity
import com.madeso.guru.data.settings.AppSettings
import com.madeso.guru.domain.ActivityType
import com.madeso.guru.domain.ActivityWeather
import com.madeso.guru.domain.UnitSystem
import com.madeso.guru.domain.WeatherCondition
import com.madeso.guru.domain.WeatherFormat
import com.madeso.guru.domain.WeatherSource
import com.madeso.guru.ui.common.guruViewModelFactory
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Edits a finished activity's type and gear. The draft lives in [handle] so it survives process death. */
class ActivityEditViewModel(app: GuruApplication, private val handle: SavedStateHandle) : ViewModel() {
    private val container = app.container
    val activityId: Long = checkNotNull(handle.get<Long>(DetailViewModel.ARG_ID))

    val activity: StateFlow<ActivityEntity?> = container.activityRepository.observe(activityId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val settings: StateFlow<AppSettings> = container.settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    private val linkedGear = container.gearRepository.observeForActivity(activityId)

    /** Gear offered: everything not retired plus whatever is already linked. */
    val selectableGear: StateFlow<List<GearUsage>> = combine(container.gearRepository.observeUsage(), linkedGear) { all, used ->
        val usedIds = used.map { it.gear.id }.toSet()
        all.filter { !it.gear.retired || it.gear.id in usedIds }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Null until the stored values have been loaded into the draft. */
    val type: StateFlow<String?> = handle.getStateFlow(KEY_TYPE, null)
    val gearIds: StateFlow<LongArray?> = handle.getStateFlow(KEY_GEAR, null)

    // Weather as typed, in the display units; "" means not set.
    val weatherCondition: StateFlow<String> = handle.getStateFlow(KEY_W_CONDITION, "")
    val temperature: StateFlow<String> = handle.getStateFlow(KEY_W_TEMP, "")
    val feelsLike: StateFlow<String> = handle.getStateFlow(KEY_W_FEELS, "")
    val windSpeed: StateFlow<String> = handle.getStateFlow(KEY_W_WIND, "")

    init {
        if (handle.get<String>(KEY_TYPE) == null) {
            viewModelScope.launch {
                val stored = container.activityRepository.get(activityId) ?: return@launch
                handle[KEY_GEAR] = linkedGear.first().map { it.gear.id }.toLongArray()
                loadWeather(container.weatherRepository.observe(activityId).first(), container.settingsRepository.current().units)
                handle[KEY_TYPE] = stored.type.name
            }
        }
    }

    private fun loadWeather(weather: ActivityWeather?, units: UnitSystem) {
        handle[KEY_W_CONDITION] = weather?.condition?.name.orEmpty()
        handle[KEY_W_TEMP] = WeatherFormat.temperatureInput(weather?.temperatureC, units)
        handle[KEY_W_FEELS] = WeatherFormat.temperatureInput(weather?.feelsLikeC, units)
        handle[KEY_W_WIND] = WeatherFormat.windInput(weather?.windSpeedMps, units)
    }

    fun setWeatherCondition(condition: WeatherCondition?) {
        handle[KEY_W_CONDITION] = condition?.name.orEmpty()
    }

    fun setTemperature(text: String) {
        handle[KEY_W_TEMP] = text
    }

    fun setFeelsLike(text: String) {
        handle[KEY_W_FEELS] = text
    }

    fun setWindSpeed(text: String) {
        handle[KEY_W_WIND] = text
    }

    /** True when every weather field is empty or a number. */
    fun weatherValid(units: UnitSystem): Boolean =
        listOf(temperature.value, feelsLike.value).all { it.isBlank() || WeatherFormat.parseTemperature(it, units) != null } &&
            (windSpeed.value.isBlank() || WeatherFormat.parseWindSpeed(windSpeed.value, units) != null)

    /**
     * The weather after editing, or null when nothing changed. Fields left as loaded keep their exact stored
     * value (the edit fields are rounded), and changed weather counts as entered by hand.
     */
    private fun editedWeather(original: ActivityWeather?, units: UnitSystem): ActivityWeather? {
        fun <T> field(text: String, loaded: String, stored: T?, parse: (String) -> T?): T? =
            if (text == loaded) stored else text.takeIf { it.isNotBlank() }?.let(parse)
        val condition = WeatherCondition.entries.firstOrNull { it.name == weatherCondition.value }
        val code = if (condition == original?.condition) original?.code else condition?.code
        val temperatureC = field(temperature.value, WeatherFormat.temperatureInput(original?.temperatureC, units), original?.temperatureC) {
            WeatherFormat.parseTemperature(it, units)
        }
        val feelsLikeC = field(feelsLike.value, WeatherFormat.temperatureInput(original?.feelsLikeC, units), original?.feelsLikeC) {
            WeatherFormat.parseTemperature(it, units)
        }
        val windLoaded = WeatherFormat.windInput(original?.windSpeedMps, units)
        val windMps = field(windSpeed.value, windLoaded, original?.windSpeedMps) { WeatherFormat.parseWindSpeed(it, units) }
        val edited = ActivityWeather(
            code = code,
            temperatureC = temperatureC,
            feelsLikeC = feelsLikeC,
            windSpeedMps = windMps,
            // Gusts no longer fit a wind speed typed by hand.
            windGustMps = if (windSpeed.value == windLoaded) original?.windGustMps else null,
            windDirectionDegrees = original?.windDirectionDegrees,
            source = original?.source ?: WeatherSource.MANUAL,
        )
        if (edited == original || (original == null && edited.isEmpty)) return null
        return edited.copy(source = WeatherSource.MANUAL)
    }

    fun selectType(type: ActivityType) {
        handle[KEY_TYPE] = type.name
    }

    fun selectGear(ids: Set<Long>) {
        handle[KEY_GEAR] = ids.toLongArray()
    }

    suspend fun save() {
        val type = ActivityType.entries.firstOrNull { it.name == type.value } ?: return
        // Calories of activities imported from Health Connect came from the other app; keep them.
        val imported = container.healthConnect.getStatus(activityId)?.direction == HealthSyncEntity.IMPORTED
        container.activityRepository.updateType(activityId, type, keepCalories = imported)
        container.gearRepository.setActivityGear(activityId, gearIds.value?.toSet().orEmpty())
        val units = container.settingsRepository.current().units
        val originalWeather = container.weatherRepository.observe(activityId).first()
        editedWeather(originalWeather, units)?.let { container.weatherRepository.save(activityId, it) }
        // Not tied to this screen, which closes right after saving.
        container.appScope.launch { container.healthConnect.onActivityEdited(activityId) }
    }

    companion object {
        private const val KEY_TYPE = "edit_type"
        private const val KEY_GEAR = "edit_gear"
        private const val KEY_W_CONDITION = "edit_weather_condition"
        private const val KEY_W_TEMP = "edit_weather_temperature"
        private const val KEY_W_FEELS = "edit_weather_feels_like"
        private const val KEY_W_WIND = "edit_weather_wind"
        val Factory = guruViewModelFactory { app, handle -> ActivityEditViewModel(app, handle) }
    }
}
