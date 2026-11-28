package com.madeso.guru.ui.track

import com.madeso.guru.data.settings.HeartRateSensor
import com.madeso.guru.data.settings.SettingsRepository
import com.madeso.guru.heartrate.HeartRateLink
import com.madeso.guru.heartrate.SensorEvent
import com.madeso.guru.steps.EnvironmentSensors
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.scan

/** The paired heart rate sensor as seen from the start screen, before tracking. */
sealed interface HeartRatePreview {
    val name: String

    /** Why the last connection gave no heart rate, kept until a measurement arrives. */
    val problem: String?

    data class Connecting(override val name: String, override val problem: String? = null) : HeartRatePreview
    data class Connected(override val name: String, val bpm: Int?, override val problem: String? = null) : HeartRatePreview

    /** No Bluetooth permission, Bluetooth off or another failure; tracking asks for permission again. */
    data class Unavailable(override val name: String, override val problem: String? = null) : HeartRatePreview
}

/** Live readings shown on the start screen: the heart rate sensor and the phone's environment sensors. */
data class StartSensorReadings(
    val heartRate: HeartRatePreview? = null,
    val pressureHpa: Double? = null,
    val temperatureC: Double? = null,
    val humidityPercent: Double? = null,
)

object StartSensors {
    /**
     * Connects to [sensor] and reports its state and heart rate. The tracking service makes its own connection,
     * so callers must stop collecting before tracking starts. A changed address is stored, as tracking does.
     */
    fun heartRate(
        sensor: HeartRateSensor?,
        link: HeartRateLink,
        settings: SettingsRepository,
    ): Flow<HeartRatePreview?> {
        if (sensor == null) return flowOf(null)
        return link.events(sensor, user = "start screen")
            .scan<SensorEvent, HeartRatePreview>(HeartRatePreview.Connecting(sensor.name)) { current, event ->
                when (event) {
                    SensorEvent.Connecting -> HeartRatePreview.Connecting(sensor.name, current.problem)
                    SensorEvent.Connected -> HeartRatePreview.Connected(sensor.name, null, current.problem)
                    is SensorEvent.Measurement -> HeartRatePreview.Connected(sensor.name, event.bpm)
                    is SensorEvent.Problem -> HeartRatePreview.Connecting(sensor.name, event.details)
                    is SensorEvent.Note -> current
                    is SensorEvent.Failed -> HeartRatePreview.Unavailable(sensor.name, event.cause.message)
                    is SensorEvent.AddressChanged -> {
                        settings.setHeartRateSensor(sensor.copy(address = event.address))
                        current
                    }
                }
            }
            // Not recorded in the error log: this is only a preview, and tracking reports its own failures.
            .catch { emit(HeartRatePreview.Unavailable(sensor.name)) }
    }

    /** Readings of the phone's environment sensors; those the phone lacks stay null. */
    fun environment(sensors: EnvironmentSensors): Flow<StartSensorReadings> = combine(
        sensors.pressure().nullable(),
        sensors.temperature().nullable(),
        sensors.humidity().nullable(),
    ) { pressure, temperature, humidity ->
        StartSensorReadings(pressureHpa = pressure, temperatureC = temperature, humidityPercent = humidity)
    }

    private fun Flow<Double>.nullable(): Flow<Double?> = map<Double, Double?> { it }.onStart { emit(null) }.catch { emit(null) }
}
