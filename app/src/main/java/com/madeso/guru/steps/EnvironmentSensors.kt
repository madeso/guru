package com.madeso.guru.steps

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.emptyFlow

/** The phone's environment sensors (barometer, thermometer, hygrometer); most phones only have a barometer. */
class EnvironmentSensors(context: Context) {
    private val sensorManager = context.getSystemService(SensorManager::class.java)

    private fun sensor(type: Int): Sensor? = sensorManager?.getDefaultSensor(type)

    val hasBarometer: Boolean get() = sensor(Sensor.TYPE_PRESSURE) != null
    val hasThermometer: Boolean get() = sensor(Sensor.TYPE_AMBIENT_TEMPERATURE) != null
    val hasHygrometer: Boolean get() = sensor(Sensor.TYPE_RELATIVE_HUMIDITY) != null

    /** Air pressure in hPa. */
    fun pressure(): Flow<Double> = readings(Sensor.TYPE_PRESSURE)

    /** Air temperature in °C. */
    fun temperature(): Flow<Double> = readings(Sensor.TYPE_AMBIENT_TEMPERATURE)

    /** Relative humidity in percent. */
    fun humidity(): Flow<Double> = readings(Sensor.TYPE_RELATIVE_HUMIDITY)

    private fun readings(type: Int): Flow<Double> {
        val sensor = sensor(type) ?: return emptyFlow()
        return callbackFlow {
            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    trySend(event.values[0].toDouble())
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }
            // A reading every second or so is plenty for climbing and weather.
            sensorManager.registerListener(listener, sensor, SAMPLING_US)
            awaitClose { sensorManager.unregisterListener(listener) }
        }
    }

    private companion object {
        const val SAMPLING_US = 1_000_000
    }
}
