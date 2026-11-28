package com.madeso.guru.heartrate

import com.madeso.guru.data.settings.HeartRateSensor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.onSubscription
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.update

/** Where the shared sensor connection is. */
enum class LinkState(val label: String) {
    CLOSED("Not connected"),
    SEARCHING("Searching"),
    CONNECTED("Connected, waiting for data"),
    RECEIVING("Receiving"),
    FAILED("Can't connect"),
}

/**
 * Everything known about the heart rate sensor connection, for troubleshooting: shown on the heart rate
 * settings, the start options and while tracking. Times are epoch milliseconds.
 */
data class SensorDiagnostics(
    val sensorName: String? = null,
    val savedAddress: String? = null,
    /** The address being searched for or connected to; a watch may use another one than the saved address. */
    val address: String? = null,
    val state: LinkState = LinkState.CLOSED,
    /** Who keeps the connection open, e.g. "start screen" and "tracking". */
    val users: List<String> = emptyList(),
    val openedAt: Long? = null,
    val closedAt: Long? = null,
    /** Times a connection to the sensor was made since the link opened. */
    val connections: Int = 0,
    val lastBpm: Int? = null,
    val lastReadingAt: Long? = null,
    /** Readings since the link opened. */
    val readings: Int = 0,
    val lastProblem: String? = null,
    val lastProblemAt: Long? = null,
    /** Recent steps, newest last. */
    val log: List<LogLine> = emptyList(),
) {
    data class LogLine(val time: Long, val text: String)
}

/**
 * The app's one connection to the heart rate sensor, shared by the start screen and the tracking service.
 *
 * Starting an activity must not drop the start screen's connection and make a new one: a band such as the
 * Fitbit Air stops sharing heart rate once its connection drops, so the tracking service would never find it
 * again. With one shared connection, tracking takes over the start screen's, and it is only closed
 * [HANDOVER_MS] after the last user lets go. [diagnostics] describes it.
 */
class HeartRateLink(
    private val sensors: HeartRateSensors,
    private val scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private var name: String? = null
    private var shared: SharedFlow<SensorEvent>? = null
    private val users = mutableListOf<String>()

    private val mutableDiagnostics = MutableStateFlow(SensorDiagnostics())
    val diagnostics: StateFlow<SensorDiagnostics> = mutableDiagnostics.asStateFlow()

    /**
     * Events of the connection to [sensor], opening it if needed; [user] names the screen or service using it,
     * for [diagnostics]. A new subscriber first gets the latest event, e.g. the current heart rate. A failure to
     * connect at all (no permission, Bluetooth unavailable) arrives as [SensorEvent.Failed].
     */
    @Synchronized
    fun events(sensor: HeartRateSensor, user: String): Flow<SensorEvent> {
        // By name: the address changes as the sensor is found under new ones, on the same connection.
        val flow = shared?.takeIf { name == sensor.name } ?: open(sensor)
        return flow
            .onSubscription { changeUsers { add(user) } }
            .onCompletion { changeUsers { remove(user) } }
    }

    private fun open(sensor: HeartRateSensor): SharedFlow<SensorEvent> {
        name = sensor.name
        mutableDiagnostics.value = SensorDiagnostics(sensorName = sensor.name, savedAddress = sensor.address, users = users.toList())
        return sensors.connect(sensor.address, sensor.name)
            .onStart {
                mutableDiagnostics.update {
                    it.copy(state = LinkState.SEARCHING, openedAt = clock(), closedAt = null, connections = 0, readings = 0)
                }
                log("connection opened")
            }
            .catch { emit(SensorEvent.Failed(it)) }
            .onEach(::record)
            .onCompletion {
                mutableDiagnostics.update {
                    it.copy(state = if (it.state == LinkState.FAILED) LinkState.FAILED else LinkState.CLOSED, closedAt = clock())
                }
                log("connection closed (nothing used it for ${HANDOVER_MS / 1000} s)")
            }
            // The replay is dropped once the connection closes, so a later start doesn't show an old heart rate.
            .shareIn(scope, SharingStarted.WhileSubscribed(HANDOVER_MS, replayExpirationMillis = 0), replay = 1)
            .also { shared = it }
    }

    private fun record(event: SensorEvent) {
        val now = clock()
        when (event) {
            SensorEvent.Connecting -> mutableDiagnostics.update { it.copy(state = LinkState.SEARCHING) }
            SensorEvent.Connected -> mutableDiagnostics.update {
                it.copy(state = LinkState.CONNECTED, connections = it.connections + 1)
            }
            is SensorEvent.Measurement -> mutableDiagnostics.update {
                it.copy(state = LinkState.RECEIVING, lastBpm = event.bpm, lastReadingAt = now, readings = it.readings + 1)
            }
            is SensorEvent.AddressChanged -> {
                mutableDiagnostics.update { it.copy(address = event.address) }
                log("sensor found under a new address ${event.address}")
            }
            is SensorEvent.Note -> {
                CONNECTING_TO.matchEntire(event.text)?.let { match ->
                    mutableDiagnostics.update { it.copy(address = match.groupValues[1]) }
                }
                log(event.text)
            }
            is SensorEvent.Problem -> {
                mutableDiagnostics.update { it.copy(lastProblem = event.details, lastProblemAt = now) }
            }
            is SensorEvent.Failed -> {
                val message = event.cause.message ?: event.cause.javaClass.simpleName
                mutableDiagnostics.update { it.copy(state = LinkState.FAILED, lastProblem = message, lastProblemAt = now) }
                log("can't connect: $message")
            }
        }
    }

    @Synchronized
    private fun changeUsers(change: MutableList<String>.() -> Unit) {
        val before = users.toList()
        users.change()
        if (users == before) return
        mutableDiagnostics.update { it.copy(users = users.toList()) }
        log("used by: " + users.distinct().joinToString().ifEmpty { "nothing" })
    }

    private fun log(text: String) {
        mutableDiagnostics.update {
            it.copy(log = (it.log + SensorDiagnostics.LogLine(clock(), text)).takeLast(MAX_LOG))
        }
    }

    private companion object {
        const val HANDOVER_MS = 10_000L
        const val MAX_LOG = 30
        val CONNECTING_TO = Regex("connecting to (.+)")
    }
}
