package com.madeso.guru.tracking

import com.madeso.guru.domain.PlannedRoute
import com.madeso.guru.domain.LatLon
import com.madeso.guru.domain.RouteFollowing
import com.madeso.guru.domain.RouteAlert
import com.madeso.guru.domain.RouteGuide
import com.madeso.guru.domain.RouteFollower
import com.madeso.guru.domain.GpsAlerts
import com.madeso.guru.domain.GpsSignalEvent
import com.madeso.guru.domain.GpsSignalWatch
import com.madeso.guru.domain.SoundUse
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Location
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.madeso.guru.GuruApplication
import com.madeso.guru.MainActivity
import com.madeso.guru.R
import com.madeso.guru.data.db.ActivityIntervalEntity
import com.madeso.guru.data.db.HeartRateSampleEntity
import com.madeso.guru.data.db.TrackPointEntity
import com.madeso.guru.data.settings.AppSettings
import com.madeso.guru.data.settings.HeartRateSensor
import com.madeso.guru.domain.ActivityGoal
import com.madeso.guru.domain.ActivityGoals
import com.madeso.guru.domain.ActivityType
import com.madeso.guru.domain.GoalReachedAction
import com.madeso.guru.domain.AscentCounter
import com.madeso.guru.domain.Barometer
import com.madeso.guru.domain.CadenceMeter
import com.madeso.guru.domain.CadenceStats
import com.madeso.guru.domain.Encouragement
import com.madeso.guru.domain.EncouragementSchedule
import com.madeso.guru.domain.EncouragementStats
import com.madeso.guru.domain.Energy
import com.madeso.guru.domain.Formatters
import com.madeso.guru.domain.Geo
import com.madeso.guru.domain.GpsFix
import com.madeso.guru.domain.HomeAgain
import com.madeso.guru.domain.HomeAgainAction
import com.madeso.guru.domain.HomeAgainNotify
import com.madeso.guru.domain.HomeAgainTrigger
import com.madeso.guru.domain.Intervals
import com.madeso.guru.domain.PlanEventRef
import com.madeso.guru.domain.IntervalPlan
import com.madeso.guru.domain.SectionAnnouncement
import com.madeso.guru.domain.Speech
import com.madeso.guru.domain.RoutePoint
import com.madeso.guru.domain.SensorReadings
import com.madeso.guru.domain.SensorTotals
import com.madeso.guru.domain.TrackingNotificationText
import com.madeso.guru.domain.UnitSystem
import com.madeso.guru.heartrate.SensorEvent
import com.madeso.guru.heartrate.hasBluetoothConnectPermission
import com.madeso.guru.location.LocationConfig
import com.madeso.guru.location.gnssSatellites
import com.madeso.guru.location.hasLocationPermission
import com.madeso.guru.location.nearbyWifiNames
import com.madeso.guru.location.wifiNetworkName
import com.madeso.guru.steps.hasActivityRecognitionPermission
import com.madeso.guru.sound.Sounds
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Foreground service that owns location collection while an activity is being tracked. */
class TrackingService : LifecycleService() {
    private val container get() = (application as GuruApplication).container
    private val holder get() = container.trackingState
    private var locationJob: Job? = null
    private var heartRateJob: Job? = null
    private var stepJob: Job? = null
    private var notificationJob: Job? = null
    private var homeAgainJob: Job? = null
    private var environmentJob: Job? = null
    private var intervalJob: Job? = null
    private var goalJob: Job? = null
    private var countdownJob: Job? = null
    private var encouragementJob: Job? = null
    private var gpsAlertJob: Job? = null

    /** `SystemClock.elapsedRealtime()` of the last fix accurate enough to record; null while paused or before the first. */
    private var lastUsableFixAt: Long? = null

    /** Guides along the followed route; null without one. */
    private var routeFollower: RouteFollower? = null
    private var routeSettings: AppSettings? = null

    /** The last direction of travel from GPS, kept while moving too slowly for a new one. */
    private var heading: Double? = null
    private var speaker: Speaker? = null

    /** Cadence while moving, for the stored average and max; new for every activity. */
    private var cadenceStats = CadenceStats()

    /** Units for the notification text, read from settings when tracking starts. */
    private var units = UnitSystem.METRIC

    /** Text last shown, so the notification is only re-posted when it changes. */
    private var lastNotificationText: String? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_START -> {
                val type = intent.getStringExtra(EXTRA_TYPE)
                    ?.let { name -> ActivityType.fromName(name) }
                    ?: ActivityType.defaultFor()
                start(
                    type,
                    intent.getLongExtra(EXTRA_ROUTE, -1L).takeIf { it >= 0 },
                    intent.getLongArrayExtra(EXTRA_GEAR)?.toList().orEmpty(),
                    intent.getLongExtra(EXTRA_INTERVAL, -1L).takeIf { it >= 0 },
                    intent.getLongExtra(EXTRA_PLAN_EVENT, -1L).takeIf { it >= 0 }
                        ?.let { PlanEventRef(it, intent.getIntExtra(EXTRA_PLAN_OCCURRENCE, 0)) },
                    ActivityGoals.decode(intent.getStringExtra(EXTRA_GOAL)),
                    intent.getIntExtra(EXTRA_COUNTDOWN, 0),
                )
            }
            ACTION_CANCEL_COUNTDOWN -> cancelCountdown()
            ACTION_PAUSE -> pause()
            ACTION_RESUME -> resume()
            ACTION_CHANGE_TYPE -> intent.getStringExtra(EXTRA_TYPE)?.let(ActivityType::fromName)?.let(::changeType)
            ACTION_STOP -> stop()
            ACTION_DISCARD -> discard()
            // Since Android 14 users can swipe away a foreground service notification; it comes back while tracking.
            ACTION_SHOW_NOTIFICATION -> (holder.value as? TrackingState.Active)?.let { showNotification(it, force = true) }
            else -> if (holder.value is TrackingState.Idle) stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun start(
        type: ActivityType,
        routeId: Long?,
        gearIds: List<Long>,
        intervalId: Long? = null,
        planEvent: PlanEventRef? = null,
        goal: ActivityGoal? = null,
        countdownSeconds: Int = 0,
    ) {
        if (holder.value !is TrackingState.Idle) return
        try {
            // Started right away, also for a countdown: the location service may only be started while the app is
            // in the foreground, which it may no longer be when the countdown ends (e.g. the screen was locked).
            startForeground(
                NOTIFICATION_ID,
                if (countdownSeconds > 0) {
                    buildCountdownNotification(TrackingState.Countdown(type, countdownSeconds, countdownSeconds))
                } else {
                    buildNotification(type, paused = false, elapsedMs = 0)
                },
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
            )
        } catch (e: SecurityException) {
            Log.w(TAG, "Unable to start location foreground service", e)
            container.errorLog.report("Tracking", e, details = "Starting the location foreground service")
            stopSelf()
            return
        }
        if (!hasLocationPermission()) {
            stopTracking()
            return
        }
        if (countdownSeconds <= 0) {
            begin(type, routeId, gearIds, intervalId, planEvent, goal)
            return
        }
        countdownJob?.cancel()
        countdownJob = lifecycleScope.launch {
            val notifications = getSystemService(NotificationManager::class.java)
            for (left in countdownSeconds downTo 0) {
                val counting = TrackingState.Countdown(type, left, countdownSeconds)
                holder.value = counting
                notifications.notify(NOTIFICATION_ID, buildCountdownNotification(counting))
                // At 0 the screen shows "Go" briefly before the tracking screen takes over.
                delay(if (left > 0) 1_000L else COUNTDOWN_GO_MS)
            }
            begin(type, routeId, gearIds, intervalId, planEvent, goal)
        }
    }

    /** Stops a start countdown before the activity was created; nothing is stored. */
    private fun cancelCountdown() {
        if (holder.value !is TrackingState.Countdown) return stopIfIdle()
        countdownJob?.cancel()
        countdownJob = null
        holder.value = TrackingState.Idle
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    /** Creates the activity and starts collecting; the service is already in the foreground. */
    private fun begin(
        type: ActivityType,
        routeId: Long?,
        gearIds: List<Long>,
        intervalId: Long?,
        planEvent: PlanEventRef?,
        goal: ActivityGoal?,
    ) {
        lifecycleScope.launch {
            val startTime = System.currentTimeMillis()
            val route = routeId?.let { container.routeRepository.get(it) }
            val id = container.activityRepository.startActivity(type, startTime, route?.id)
            if (gearIds.isNotEmpty()) container.gearRepository.setActivityGear(id, gearIds)
            planEvent?.let { container.planRepository.markDone(it.eventId, it.occurrence, id) }
            val settings = container.settingsRepository.current()
            // Without the connected device service type the sensor still works while the app is in use, so it
            // is kept; promoteToConnectedDevice records why it failed.
            val sensor = settings.heartRateSensor
                ?.takeIf { hasBluetoothConnectPermission() }
                ?.also { promoteToConnectedDevice(type) }
            val countSteps = type.countsSteps && container.stepCounter.isSupported && hasActivityRecognitionPermission()
            holder.value = TrackingState.Active(
                activityId = id,
                type = type,
                startTime = startTime,
                paused = false,
                accumulatedMs = 0,
                resumedAtElapsed = SystemClock.elapsedRealtime(),
                segment = 0,
                distanceMeters = 0.0,
                points = emptyList(),
                heartRate = sensor?.let { HeartRateStatus(it.name) },
                steps = if (countSteps) 0 else null,
                profile = settings.profile(),
                route = route,
            )
            units = settings.units
            cadenceStats = CadenceStats()
            startLocationUpdates()
            sensor?.let { startHeartRate(it) }
            if (countSteps) startSteps()
            startNotificationUpdates()
            startHomeAgain(settings)
            startEnvironment()
            intervalId?.let { startInterval(it, settings) }
            // A goal is for activities without an interval.
            if (intervalId == null) goal?.let { startGoal(it, settings) }
            startEncouragement(settings)
            startGpsAlerts(settings)
            startRouteGuidance(route, settings)
        }
    }

    private fun startRouteGuidance(route: PlannedRoute?, settings: AppSettings) {
        routeFollower = null
        heading = null
        if (route == null || route.points.size < 2) return
        val alerts = settings.routeAlerts
        routeFollower = RouteFollower(RouteGuide(route.points), alerts.offRouteMeters.toDouble(), alerts.turnWarningMeters.toDouble())
        routeSettings = settings
        if (alerts.enabled && RouteAlert.entries.any { alerts.cue(it).voice }) startVoice()
    }

    /** Moves the route guidance to [fix] and gives its alert, if one is due. */
    private fun followRoute(state: TrackingState.Active, fix: GpsFix): TrackingState.Active {
        val follower = routeFollower ?: return state
        val settings = routeSettings ?: return state
        if (fix.bearingDegrees != null && (fix.speedMetersPerSecond ?: 0f) >= RouteFollowing.MIN_HEADING_SPEED) {
            heading = fix.bearingDegrees.toDouble()
        }
        val (status, alert) = follower.update(LatLon(fix.latitude, fix.longitude), heading, fix.accuracyMeters) ?: return state
        val alerts = settings.routeAlerts
        if (alert != null && alerts.enabled) {
            val cue = alerts.cue(alert)
            if (cue.sound) Sounds.play(this, settings, alert.sound)
            if (cue.voice && cue.text.isNotBlank()) {
                val distance = when (alert) {
                    RouteAlert.TURN_LEFT, RouteAlert.TURN_RIGHT -> status.distanceToTurn
                    RouteAlert.OFF_ROUTE -> status.offRouteMeters
                    RouteAlert.BACK_ON_ROUTE -> null
                }
                val text = RouteFollowing.render(cue.text, distance, settings.units, settings.speechPhrases)
                speaker?.speak(text, settings.speechRate, settings.speechPitch, queue = true)
            }
        }
        return state.copy(routeStatus = status)
    }

    private fun startSteps() {
        stepJob?.cancel()
        stepJob = lifecycleScope.launch {
            var last: Long? = null
            var lastStored = 0L
            val cadence = CadenceMeter()
            // The counter only reports while walking, so the cadence is also checked when no steps come in.
            launch {
                while (true) {
                    delay(CADENCE_CHECK_MS)
                    val s = holder.value as? TrackingState.Active ?: continue
                    val current = if (s.paused) null else cadence.current(SystemClock.elapsedRealtime())
                    // Sampled at a steady pace, so the average weighs every moving moment equally.
                    cadenceStats.add(current)
                    if (current != s.cadence) holder.value = s.copy(cadence = current)
                    container.activityRepository.updateSensorTotals(s.activityId, sensorTotals(s))
                }
            }
            container.stepCounter.counts()
                .catch {
                    Log.w(TAG, "Step counter failed", it)
                    container.errorLog.record("Step counter", it)
                }
                .collect { count ->
                    val s = holder.value as? TrackingState.Active ?: return@collect
                    val previous = last
                    last = count
                    // Steps taken while paused only move the baseline.
                    if (s.paused) cadence.clear()
                    if (previous == null || s.paused || count <= previous) return@collect
                    val steps = (s.steps ?: 0) + (count - previous).toInt()
                    holder.value = s.copy(steps = steps, cadence = cadence.add(SystemClock.elapsedRealtime(), count))
                    val now = SystemClock.elapsedRealtime()
                    if (now - lastStored >= STEP_STORE_INTERVAL_MS) {
                        lastStored = now
                        container.activityRepository.updateSteps(s.activityId, steps)
                    }
                }
        }
    }

    /** Adds the connected device service type so the sensor connection is allowed in the background. */
    private fun promoteToConnectedDevice(type: ActivityType): Boolean = try {
        startForeground(
            NOTIFICATION_ID,
            buildNotification(type, paused = false, elapsedMs = 0),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION or ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE,
        )
        true
    } catch (e: SecurityException) {
        Log.w(TAG, "Unable to use the heart rate sensor in the foreground service", e)
        container.errorLog.report("Heart rate sensor", e, details = "Adding the connected device service type")
        false
    }

    private fun startHeartRate(sensor: HeartRateSensor) {
        heartRateJob?.cancel()
        heartRateJob = lifecycleScope.launch {
            var lastStored = 0L
            var lastSample: Pair<Long, Int>? = null
            // Running totals of the stored samples, matching the average saved when the activity finishes.
            var sampleCount = 0
            var sampleSum = 0L
            var sampleMax: Int? = null
            // Connections are retried all activity long; one report is enough to see why.
            var problemReported = false
            // Shared with the start screen, so the connection it made carries over into the activity.
            container.heartRateLink.events(sensor, user = "tracking")
                .collect { event ->
                    val s = holder.value as? TrackingState.Active ?: return@collect
                    val status = s.heartRate ?: return@collect
                    when (event) {
                        SensorEvent.Connecting ->
                            holder.value = s.copy(heartRate = status.copy(connected = false, bpm = null))
                        SensorEvent.Connected -> holder.value = s.copy(heartRate = status.copy(connected = true))
                        // Keep the new address so the next activity finds the sensor straight away.
                        is SensorEvent.AddressChanged -> container.settingsRepository.setHeartRateSensor(sensor.copy(address = event.address))
                        // Shown in the sensor details through HeartRateLink.diagnostics.
                        is SensorEvent.Note -> Unit
                        is SensorEvent.Failed -> {
                            Log.w(TAG, "Heart rate sensor failed", event.cause)
                            container.errorLog.record("Heart rate sensor", event.cause)
                        }
                        is SensorEvent.Problem -> if (!problemReported) {
                            problemReported = true
                            container.errorLog.record("Heart rate sensor", "No heart rate from ${sensor.name}", details = event.details)
                        }
                        is SensorEvent.Measurement -> {
                            val now = System.currentTimeMillis()
                            val store = !s.paused && now - lastStored >= MIN_HEART_RATE_INTERVAL_MS
                            var energy = s.heartRateEnergy
                            if (store) {
                                // Same intervals as the stored samples, so the live estimate matches the saved one.
                                lastSample?.let { (time, bpm) ->
                                    energy += Energy.heartRateInterval(time, bpm, now, s.profile)
                                }
                                lastSample = now to event.bpm
                                lastStored = now
                                sampleCount++
                                sampleSum += event.bpm
                                sampleMax = maxOf(sampleMax ?: event.bpm, event.bpm)
                            }
                            holder.value = s.copy(
                                heartRate = status.copy(
                                    connected = true,
                                    bpm = event.bpm,
                                    averageBpm = if (sampleCount > 0) Math.round(sampleSum.toDouble() / sampleCount).toInt() else null,
                                    maxBpm = sampleMax,
                                ),
                                heartRateEnergy = energy,
                            )
                            if (store) {
                                container.activityRepository.addHeartRate(
                                    HeartRateSampleEntity(activityId = s.activityId, time = now, bpm = event.bpm),
                                )
                            }
                        }
                    }
                }
        }
    }

    private fun pause() {
        val s = holder.value as? TrackingState.Active ?: return stopIfIdle()
        if (s.paused) return
        locationJob?.cancel()
        lastUsableFixAt = null
        routeFollower?.pause()
        // No fixes arrive while paused, so don't show a stale position.
        val paused = s.copy(paused = true, accumulatedMs = s.elapsedMs(), resumedAtElapsed = null, fix = null, satellites = null)
        holder.value = paused
        updateNotification(paused)
        container.appScope.launch {
            container.activityRepository.updateProgress(s.activityId, paused.accumulatedMs, paused.distanceMeters)
            paused.steps?.let { container.activityRepository.updateSteps(s.activityId, it) }
        }
    }

    /** Switches the activity being tracked to [type], e.g. when it was started with the wrong one. */
    private fun changeType(type: ActivityType) {
        val s = holder.value as? TrackingState.Active ?: return stopIfIdle()
        if (s.type == type) return
        val changed = s.copy(type = type)
        holder.value = changed
        updateNotification(changed)
        container.appScope.launch { container.activityRepository.setTrackedType(s.activityId, type) }
    }

    private fun resume() {
        val s = holder.value as? TrackingState.Active ?: return stopIfIdle()
        if (!s.paused) return
        val resumed = s.copy(paused = false, resumedAtElapsed = SystemClock.elapsedRealtime(), segment = s.segment + 1)
        holder.value = resumed
        updateNotification(resumed)
        startLocationUpdates()
    }

    private fun stop() {
        if (holder.value is TrackingState.Idle) return stopIfIdle()
        stopTracking()
    }

    /**
     * Ends tracking without saving: the activity and everything stored with it (points, heart rate, gear links,
     * intervals, plan marks) is deleted, and nothing is exported or looked up.
     */
    private fun discard() {
        val s = holder.value as? TrackingState.Active ?: return stopIfIdle()
        holder.value = TrackingState.Idle
        intervalJob?.cancel()
        goalJob?.cancel()
        encouragementJob?.cancel()
        gpsAlertJob?.cancel()
        stopVoice()
        stopTracking()
        container.appScope.launch { container.activityRepository.delete(s.activityId) }
    }

    private fun stopIfIdle() {
        if (holder.value is TrackingState.Idle) stopSelf()
    }

    private fun stopTracking() {
        countdownJob?.cancel()
        if (holder.value is TrackingState.Countdown) holder.value = TrackingState.Idle
        locationJob?.cancel()
        heartRateJob?.cancel()
        stepJob?.cancel()
        notificationJob?.cancel()
        homeAgainJob?.cancel()
        environmentJob?.cancel()
        finishActiveActivity()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun finishActiveActivity() {
        val s = holder.value as? TrackingState.Active ?: return
        holder.value = TrackingState.Idle
        val duration = s.elapsedMs()
        val end = System.currentTimeMillis()
        intervalJob?.cancel()
        goalJob?.cancel()
        encouragementJob?.cancel()
        gpsAlertJob?.cancel()
        stopVoice()
        container.appScope.launch {
            // The section still running is kept too, marked as not completed.
            s.interval?.takeIf { !it.finished }?.let { recordSection(s, it, completed = false) }
            container.activityRepository.finish(s.activityId, end, duration, s.distanceMeters, s.steps, s.profile, sensorTotals(s))
            // Separate, so a slow weather lookup doesn't hold up the Health Connect export.
            launch { container.weatherRepository.onActivityFinished(s.activityId) }
            container.healthConnect.onActivityFinished(s.activityId)
        }
    }

    private fun startLocationUpdates() {
        locationJob?.cancel()
        locationJob = lifecycleScope.launch {
            val settings = container.settingsRepository.current()
            // A child of the location job, so pausing and stopping end it too.
            launch {
                gnssSatellites()
                    .catch {
                        Log.w(TAG, "GNSS status failed", it)
                        container.errorLog.record("GNSS status", it)
                    }
                    .collect { counts ->
                        (holder.value as? TrackingState.Active)?.let { holder.value = it.copy(satellites = counts) }
                    }
            }
            val source = container.locationSourceFactory.create(settings.locationProvider)
            source.locations(LocationConfig(settings.gpsIntervalSeconds * 1000L, settings.gpsAccuracy))
                .catch {
                    Log.w(TAG, "Location updates failed", it)
                    container.errorLog.record("Location", it, details = settings.locationProvider.name)
                }
                .collect { onLocation(it) }
        }
    }

    private suspend fun onLocation(location: Location) {
        val s = holder.value as? TrackingState.Active ?: return
        if (s.paused) return
        val accuracy = if (location.hasAccuracy()) location.accuracy else null
        val fix = GpsFix(
            latitude = location.latitude,
            longitude = location.longitude,
            accuracyMeters = accuracy,
            altitudeMeters = if (location.hasAltitude()) location.altitude else null,
            verticalAccuracyMeters = if (location.hasVerticalAccuracy()) location.verticalAccuracyMeters else null,
            speedMetersPerSecond = if (location.hasSpeed()) location.speed else null,
            bearingDegrees = if (location.hasBearing()) location.bearing else null,
            provider = location.provider,
            elapsedRealtimeMs = location.elapsedRealtimeNanos / 1_000_000,
        )
        if (accuracy != null && accuracy > MAX_ACCEPTED_ACCURACY_METERS) {
            holder.value = s.copy(fix = fix.copy(recorded = false))
            return
        }
        lastUsableFixAt = SystemClock.elapsedRealtime()
        val guided = followRoute(s, fix)
        val previous = s.points.lastOrNull()?.takeIf { it.segment == s.segment }
        val delta = previous?.let {
            Geo.distanceMeters(it.latitude, it.longitude, location.latitude, location.longitude)
        } ?: 0.0
        if (previous != null && delta < MIN_MOVEMENT_METERS) {
            holder.value = guided.copy(fix = fix)
            return
        }
        val updated = guided.copy(
            points = s.points + RoutePoint(location.latitude, location.longitude, s.segment),
            distanceMeters = s.distanceMeters + delta,
            fix = fix,
        )
        holder.value = updated
        val repo = container.activityRepository
        repo.addPoint(
            TrackPointEntity(
                activityId = s.activityId,
                segment = s.segment,
                time = location.time,
                latitude = location.latitude,
                longitude = location.longitude,
                altitude = if (location.hasAltitude()) location.altitude else null,
                accuracy = accuracy,
                speed = if (location.hasSpeed()) location.speed else null,
            ),
        )
        repo.updateProgress(s.activityId, updated.elapsedMs(), updated.distanceMeters)
    }

    override fun onDestroy() {
        countdownJob?.cancel()
        if (holder.value is TrackingState.Countdown) holder.value = TrackingState.Idle
        locationJob?.cancel()
        heartRateJob?.cancel()
        stepJob?.cancel()
        notificationJob?.cancel()
        homeAgainJob?.cancel()
        environmentJob?.cancel()
        intervalJob?.cancel()
        goalJob?.cancel()
        encouragementJob?.cancel()
        // Persist the activity if the service is torn down without an explicit stop.
        finishActiveActivity()
        super.onDestroy()
    }

    /**
     * "Home again": reacts once the phone is on (or, with [HomeAgainTrigger.IN_RANGE], sees) a home Wi-Fi and
     * the activity has been tracked long enough. Checked when the networks change and every
     * [HOME_AGAIN_CHECK_MS], since the time limit may pass while already at home. The action runs once per
     * activity; [HomeAgainNotify.REPEAT] then notifies again while [HomeAgain.keepReminding]: until paused or
     * completed when tracking goes on, until completed after pausing, and not at all after completing.
     */
    private fun startHomeAgain(settings: AppSettings) {
        homeAgainJob?.cancel()
        val homes = settings.homeWifis.takeIf { settings.homeAgainEnabled && it.isNotEmpty() } ?: return
        val minutes = settings.homeAgainMinutes
        val action = settings.homeAgainAction
        val notify = HomeAgain.effectiveNotify(settings.homeAgainAction, settings.homeAgainNotify)
        val trigger = settings.homeAgainTrigger
        val repeatMs = settings.homeAgainNotifySeconds.coerceAtLeast(5) * 1_000L
        homeAgainJob = lifecycleScope.launch {
            val current = MutableStateFlow<String?>(null)
            val inRange = MutableStateFlow<List<String>>(emptyList())
            val watchers = launch {
                launch {
                    wifiNetworkName()
                        .catch {
                            Log.w(TAG, "Wi-Fi monitor failed", it)
                            container.errorLog.record("Home again", it, details = "Watching the Wi-Fi network")
                        }
                        .collect {
                            current.value = it
                            container.settingsRepository.rememberWifi(it)
                        }
                }
                if (trigger == HomeAgainTrigger.IN_RANGE) {
                    launch {
                        nearbyWifiNames()
                            .catch {
                                Log.w(TAG, "Wi-Fi scan failed", it)
                                container.errorLog.record("Home again", it, details = "Scanning for Wi-Fi networks")
                            }
                            .collect { inRange.value = it }
                    }
                }
            }
            var home: String? = null
            while (home == null) {
                val s = holder.value as? TrackingState.Active ?: break
                home = HomeAgain.reachedHome(homes, current.value, s.elapsedMs(), minutes, trigger, inRange.value)
                // Wake up early when the networks change.
                if (home == null) withTimeoutOrNull(HOME_AGAIN_CHECK_MS) { merge(current.drop(1), inRange.drop(1)).first() }
            }
            watchers.cancel()
            val reached = home ?: return@launch
            val s = holder.value as? TrackingState.Active ?: return@launch
            // Once per activity: after resuming at home it doesn't fire again.
            if (notify != HomeAgainNotify.NEVER) AlertNotifications.showHomeAgain(this@TrackingService, summary(s), reached, action)
            when {
                // Completing cancels this job.
                action.completes -> stop()
                action.pauses -> pause()
            }
            if (notify != HomeAgainNotify.REPEAT) return@launch
            while (true) {
                delay(repeatMs)
                val now = holder.value as? TrackingState.Active
                if (!HomeAgain.keepReminding(action, active = now != null, paused = now?.paused == true)) break
                now ?: break
                // Resumed after pausing at home: still reminds, but no longer says it's paused.
                val shown = if (action.pauses && !now.paused) HomeAgainAction.NOTIFY else action
                // The reminders have their own sound setting, so the notification is only updated.
                val current = container.settingsRepository.current()
                AlertNotifications.showHomeAgain(this@TrackingService, summary(now), reached, shown, silent = true)
                if (current.homeAgainRepeatSound) Sounds.play(this@TrackingService, current, SoundUse.HOME_AGAIN)
            }
        }
    }
    /**
     * Shows the phone's environment sensors while tracking: ascent from the barometer (not counted while
     * paused), air temperature and humidity where the phone has those sensors.
     */
    private fun startEnvironment() {
        environmentJob?.cancel()
        val sensors = container.environmentSensors
        if (!sensors.hasBarometer && !sensors.hasThermometer && !sensors.hasHygrometer) return
        fun update(change: (SensorReadings) -> SensorReadings) {
            (holder.value as? TrackingState.Active)?.let { holder.value = it.copy(sensors = change(it.sensors)) }
        }
        environmentJob = lifecycleScope.launch {
            if (sensors.hasBarometer) {
                update { it.copy(ascentMeters = 0.0) }
                launch {
                    val ascent = AscentCounter()
                    var lastAscentStored = 0L
                    sensors.pressure()
                        .catch { container.errorLog.record("Barometer", it) }
                        .collect { pressure ->
                            val s = holder.value as? TrackingState.Active ?: return@collect
                            if (s.paused) {
                                ascent.restart()
                                return@collect
                            }
                            ascent.add(Barometer.altitudeMeters(pressure))
                            if (ascent.ascentMeters != s.sensors.ascentMeters) {
                                update { it.copy(ascentMeters = ascent.ascentMeters) }
                                val now = SystemClock.elapsedRealtime()
                                if (now - lastAscentStored >= SENSOR_STORE_INTERVAL_MS) {
                                    lastAscentStored = now
                                    (holder.value as? TrackingState.Active)?.let {
                                        container.activityRepository.updateSensorTotals(it.activityId, sensorTotals(it))
                                    }
                                }
                            }
                        }
                }
            }
            launch {
                sensors.temperature()
                    .catch { container.errorLog.record("Thermometer", it) }
                    .collect { value -> update { it.copy(temperatureC = value) } }
            }
            launch {
                sensors.humidity()
                    .catch { container.errorLog.record("Hygrometer", it) }
                    .collect { value -> update { it.copy(humidityPercent = value) } }
            }
        }
    }

    /**
     * Follows interval [id]: sections advance on active time or distance (pauses don't count), each finished
     * section is stored for the activity's interval table, and every new section is announced.
     */
    private fun startInterval(id: Long, settings: AppSettings) {
        intervalJob?.cancel()
        intervalJob = lifecycleScope.launch {
            val plan = container.intervalRepository.plan(id)?.takeIf { it.sections.isNotEmpty() } ?: return@launch
            if (settings.intervalVoice) startVoice()
            val start = holder.value as? TrackingState.Active ?: return@launch
            holder.value = start.copy(
                interval = IntervalStatus(plan, 0, Intervals.Progress(0, 0.0), start.elapsedMs(), start.distanceMeters, System.currentTimeMillis()),
            )
            announce(plan, 0, settings)
            while (true) {
                delay(INTERVAL_TICK_MS)
                val s = holder.value as? TrackingState.Active ?: break
                val status = s.interval ?: break
                if (status.finished) break
                val elapsed = s.elapsedMs()
                val progress = Intervals.Progress(elapsed - status.sectionStartElapsed, s.distanceMeters - status.sectionStartDistance)
                val section = status.current ?: break
                if (!Intervals.isDone(section.goal, progress)) {
                    holder.value = s.copy(interval = status.copy(progress = progress))
                    continue
                }
                recordSection(s, status.copy(progress = progress), completed = true)
                val next = status.index + 1
                val nextStatus = IntervalStatus(plan, next, Intervals.Progress(0, 0.0), elapsed, s.distanceMeters, System.currentTimeMillis())
                (holder.value as? TrackingState.Active)?.let { holder.value = it.copy(interval = nextStatus) }
                val nextSection = plan.sections.getOrNull(next)
                if (nextSection != null) announce(plan, next, settings) else announceDone(settings)
            }
        }
    }

    /**
     * Follows a start screen [goal]: shows its progress, and once its time and distance are reached (active time,
     * so pauses don't count) notifies, speaks and beeps as the goal settings say, then keeps tracking, pauses or
     * completes the activity. Runs once per activity.
     */
    private fun startGoal(goal: ActivityGoal, settings: AppSettings) {
        goalJob?.cancel()
        (holder.value as? TrackingState.Active)?.let { holder.value = it.copy(goal = GoalStatus(goal)) }
        if (!goal.hasEnd) return
        goalJob = lifecycleScope.launch {
            if (settings.goalVoice) startVoice()
            while (true) {
                delay(GOAL_TICK_MS)
                val s = holder.value as? TrackingState.Active ?: return@launch
                if (ActivityGoals.isReached(goal, s.elapsedMs(), s.distanceMeters)) break
            }
            val s = holder.value as? TrackingState.Active ?: return@launch
            holder.value = s.copy(goal = s.goal?.copy(reached = true))
            if (settings.goalSound) Sounds.play(this@TrackingService, settings, SoundUse.GOAL)
            val spoken = settings.goalVoice && settings.goalSpeech.isNotBlank()
            if (spoken) speak(settings.goalSpeech, settings)
            if (settings.goalNotify) AlertNotifications.showGoal(this@TrackingService, summary(s), goal, settings.goalAction)
            when (settings.goalAction) {
                GoalReachedAction.KEEP_GOING -> Unit
                GoalReachedAction.PAUSE -> pause()
                GoalReachedAction.COMPLETE -> {
                    // Completing shuts the voice down, so let it finish first.
                    if (spoken) delay(GOAL_SPEECH_MS)
                    stop()
                }
            }
        }
    }

    /**
     * Encouragement: every set distance and/or time of active tracking (pauses don't count) speaks the user's text
     * and/or beeps. Queued after anything being said, so it doesn't cut off an interval announcement.
     */
    private fun startEncouragement(settings: AppSettings) {
        encouragementJob?.cancel()
        if (!settings.encouragementEnabled || (!settings.encouragementVoice && !settings.encouragementSound)) return
        val schedule = EncouragementSchedule(
            settings.encouragementDistanceMeters.toDouble(),
            settings.encouragementMinutes * 60_000L,
        )
        if (!schedule.enabled) return
        encouragementJob = lifecycleScope.launch {
            if (settings.encouragementVoice) startVoice()
            while (true) {
                delay(ENCOURAGEMENT_TICK_MS)
                val s = holder.value as? TrackingState.Active ?: return@launch
                if (s.paused) continue
                val elapsed = s.elapsedMs()
                if (!schedule.due(elapsed, s.distanceMeters)) continue
                val (lapMs, lapMeters) = schedule.lap(elapsed, s.distanceMeters)
                if (settings.encouragementSound) Sounds.play(this@TrackingService, settings, SoundUse.ENCOURAGEMENT)
                if (settings.encouragementVoice) {
                    val stats = EncouragementStats(
                        activity = s.type.label,
                        elapsedMs = elapsed,
                        meters = s.distanceMeters,
                        lapMs = lapMs,
                        lapMeters = lapMeters,
                        heartRate = s.heartRate?.bpm,
                        averageHeartRate = s.heartRate?.averageBpm,
                        calories = s.calories(),
                        units = settings.units,
                    )
                    val text = Encouragement.render(settings.encouragementText, stats, settings.speechPhrases)
                    speaker?.speak(text, settings.speechRate, settings.speechPitch, queue = true)
                }
            }
        }
    }

    /**
     * Plays a sound and/or speaks when no usable fix came for a while (the signal is lost) and when one comes
     * again, as the GPS alert settings say. Pausing starts over, so resuming doesn't report the signal as back.
     */
    private fun startGpsAlerts(settings: AppSettings) {
        gpsAlertJob?.cancel()
        val alerts = settings.gpsAlerts
        if (!alerts.enabled) return
        val watch = GpsSignalWatch(GpsAlerts.lostAfterMs(alerts.lostSeconds, settings.gpsIntervalSeconds))
        gpsAlertJob = lifecycleScope.launch {
            if (alerts.lostVoice || alerts.regainedVoice) startVoice()
            while (true) {
                delay(GPS_ALERT_TICK_MS)
                val s = holder.value as? TrackingState.Active ?: return@launch
                if (s.paused) {
                    watch.reset()
                    continue
                }
                when (watch.check(SystemClock.elapsedRealtime(), lastUsableFixAt)) {
                    GpsSignalEvent.LOST -> {
                        if (alerts.lostSound) Sounds.play(this@TrackingService, settings, SoundUse.GPS_LOST)
                        if (alerts.lostVoice && alerts.lostText.isNotBlank()) {
                            speaker?.speak(alerts.lostText, settings.speechRate, settings.speechPitch, queue = true)
                        }
                    }
                    GpsSignalEvent.REGAINED -> {
                        if (alerts.regainedSound) Sounds.play(this@TrackingService, settings, SoundUse.GPS_REGAINED)
                        if (alerts.regainedVoice && alerts.regainedText.isNotBlank()) {
                            speaker?.speak(alerts.regainedText, settings.speechRate, settings.speechPitch, queue = true)
                        }
                    }
                    null -> {}
                }
            }
        }
    }

    /** Stores a section with its average heart rate from the samples recorded during it. */
    private suspend fun recordSection(state: TrackingState.Active, status: IntervalStatus, completed: Boolean) {
        val section = status.current ?: return
        val now = System.currentTimeMillis()
        val heartRate = container.activityRepository.getHeartRate(state.activityId)
            .filter { it.time in status.sectionStartTime..now }
            .map { it.bpm }
        container.intervalRepository.record(
            ActivityIntervalEntity(
                activityId = state.activityId,
                position = status.index,
                name = section.name,
                color = section.color,
                startTime = status.sectionStartTime,
                durationMs = status.progress.elapsedMs,
                distanceMeters = status.progress.meters,
                avgHeartRate = heartRate.takeIf { it.isNotEmpty() }?.average()?.roundToInt(),
                completed = completed,
            ),
        )
    }

    private fun startVoice() {
        if (speaker == null) speaker = Speaker(this)
    }

    private fun stopVoice() {
        speaker?.shutdown()
        speaker = null
    }

    /** A short sound and/or the announcement pattern for section [index], as the interval settings say. */
    private fun announce(plan: IntervalPlan, index: Int, settings: AppSettings) {
        if (settings.intervalSound) Sounds.play(this, settings, SoundUse.INTERVAL)
        val section = plan.sections.getOrNull(index) ?: return
        val text = Speech.render(
            settings.intervalSpeech,
            SectionAnnouncement(plan.name, section, index, plan.sections.size, plan.sections.getOrNull(index + 1), settings.units),
            settings.speechPhrases,
        )
        if (settings.intervalVoice) speak(text, settings)
    }

    private fun announceDone(settings: AppSettings) {
        if (settings.intervalSound) Sounds.play(this, settings, SoundUse.INTERVAL)
        if (settings.intervalVoice) speak(settings.speechPhrases[com.madeso.guru.domain.SpeechPhrase.DONE], settings)
    }

    private fun speak(text: String, settings: AppSettings) {
        speaker?.speak(text, settings.speechRate, settings.speechPitch)
    }

    private fun summary(state: TrackingState.Active) =
        AlertNotifications.Summary(state.type.label, state.distanceMeters, state.elapsedMs(), units)

    private fun sensorTotals(state: TrackingState.Active) = SensorTotals(
        ascentMeters = state.sensors.ascentMeters,
        avgCadence = cadenceStats.average,
        maxCadence = cadenceStats.max,
    )

    private fun updateNotification(state: TrackingState.Active) = showNotification(state, force = true)

    /** Keeps distance and heart rate in the notification current while tracking. */
    private fun startNotificationUpdates() {
        notificationJob?.cancel()
        notificationJob = lifecycleScope.launch {
            while (true) {
                (holder.value as? TrackingState.Active)?.let { showNotification(it, force = false) }
                delay(NOTIFICATION_UPDATE_MS)
            }
        }
    }

    private fun showNotification(state: TrackingState.Active, force: Boolean) {
        val text = notificationText(state)
        if (!force && text == lastNotificationText) return
        lastNotificationText = text
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification(state))
    }

    private fun notificationText(state: TrackingState.Active): String = TrackingNotificationText.text(
        paused = state.paused,
        hasFix = state.fix != null || state.points.isNotEmpty(),
        distanceMeters = state.distanceMeters,
        bpm = state.heartRate?.bpm,
        units = units,
    )

    private fun buildNotification(type: ActivityType, paused: Boolean, elapsedMs: Long): Notification =
        buildNotification(type, paused, elapsedMs, if (paused) "Paused" else "Tracking")

    private fun buildNotification(state: TrackingState.Active): Notification =
        buildNotification(state.type, state.paused, state.elapsedMs(), notificationText(state))

    private fun buildNotification(type: ActivityType, paused: Boolean, elapsedMs: Long, text: String): Notification {
        val contentIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(type.label)
            .setContentText(text)
            .setContentIntent(contentIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_WORKOUT)
            // Controls on the lock screen too, so pausing doesn't need unlocking.
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setDeleteIntent(serviceIntent(ACTION_SHOW_NOTIFICATION, 4))
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        // Stop only pauses, as in the app; completing is offered while paused.
        if (paused) {
            builder.setShowWhen(false)
                .addAction(R.drawable.ic_play, "Resume", serviceIntent(ACTION_RESUME, 1))
                .addAction(R.drawable.ic_stop, "Complete", serviceIntent(ACTION_STOP, 3))
        } else {
            builder.setShowWhen(true)
                .setUsesChronometer(true)
                .setWhen(System.currentTimeMillis() - elapsedMs)
                .addAction(R.drawable.ic_pause, "Stop", serviceIntent(ACTION_PAUSE, 2))
        }
        return builder.build()
    }

    /** The foreground notification while counting down, with Cancel; public so it works from the lock screen. */
    private fun buildCountdownNotification(state: TrackingState.Countdown): Notification {
        val contentIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Starting ${state.type.label}")
            .setContentText(if (state.remaining > 0) "Starts in ${state.remaining} s" else "Go")
            .setContentIntent(contentIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_WORKOUT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(R.drawable.ic_stop, "Cancel", serviceIntent(ACTION_CANCEL_COUNTDOWN, 13))
            .build()
    }

    private fun serviceIntent(action: String, requestCode: Int): PendingIntent = actionIntent(this, action, requestCode)

    companion object {
        private const val TAG = "TrackingService"
        private const val ACTION_START = "com.madeso.guru.tracking.START"
        internal const val ACTION_PAUSE = "com.madeso.guru.tracking.PAUSE"
        internal const val ACTION_RESUME = "com.madeso.guru.tracking.RESUME"
        internal const val ACTION_STOP = "com.madeso.guru.tracking.STOP"
        private const val ACTION_DISCARD = "com.madeso.guru.tracking.DISCARD"
        private const val ACTION_CANCEL_COUNTDOWN = "com.madeso.guru.tracking.CANCEL_COUNTDOWN"
        private const val EXTRA_COUNTDOWN = "countdown"

        /** How long "Go" shows before tracking starts. */
        private const val COUNTDOWN_GO_MS = 600L
        private const val ACTION_SHOW_NOTIFICATION = "com.madeso.guru.tracking.SHOW_NOTIFICATION"
        private const val NOTIFICATION_UPDATE_MS = 5_000L
        private const val HOME_AGAIN_CHECK_MS = 15_000L
        private const val CADENCE_CHECK_MS = 5_000L
        private const val SENSOR_STORE_INTERVAL_MS = 15_000L
        private const val GOAL_TICK_MS = 1_000L
        private const val ENCOURAGEMENT_TICK_MS = 1_000L
        private const val GPS_ALERT_TICK_MS = 1_000L
        private const val GOAL_SPEECH_MS = 4_000L
        private const val EXTRA_GOAL = "goal"
        private const val EXTRA_TYPE = "type"
        private const val EXTRA_ROUTE = "route"
        private const val EXTRA_GEAR = "gear"
        private const val EXTRA_INTERVAL = "interval"
        private const val EXTRA_PLAN_EVENT = "plan_event"
        private const val EXTRA_PLAN_OCCURRENCE = "plan_occurrence"
        private const val INTERVAL_TICK_MS = 500L
        private const val ACTION_CHANGE_TYPE = "com.madeso.guru.tracking.CHANGE_TYPE"
        private const val NOTIFICATION_ID = 1
        const val CHANNEL_ID = "tracking"

        /** Fixes worse than this are ignored to avoid inflating the distance. */
        private const val MAX_ACCEPTED_ACCURACY_METERS = 40f

        /** Movement below this is treated as GPS jitter while standing still. */
        private const val MIN_MOVEMENT_METERS = 3.0

        /** Sensors usually report about once per second; anything faster is not stored. */
        private const val MIN_HEART_RATE_INTERVAL_MS = 1_000L

        /** Steps are persisted at most this often; the final count is saved on pause and finish. */
        private const val STEP_STORE_INTERVAL_MS = 10_000L

        /** A notification action sent to the service; when nothing is tracked it just stops again. */
        fun actionIntent(context: Context, action: String, requestCode: Int): PendingIntent = PendingIntent.getService(
            context,
            requestCode,
            Intent(context, TrackingService::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        fun createNotificationChannel(context: Context) {
            val channel = NotificationChannel(CHANNEL_ID, "Activity tracking", NotificationManager.IMPORTANCE_LOW)
            val homeAgain = NotificationChannel(AlertNotifications.HOME_AGAIN_CHANNEL_ID, "Home again", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Tells you when an activity was finished on reaching your home Wi-Fi"
            }
            val goal = NotificationChannel(AlertNotifications.GOAL_CHANNEL_ID, "Goal reached", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Tells you when an activity reached the time or distance goal set when starting"
            }
            context.getSystemService(NotificationManager::class.java).createNotificationChannels(listOf(channel, homeAgain, goal))
        }

        fun start(
            context: Context,
            type: ActivityType,
            routeId: Long? = null,
            gearIds: List<Long> = emptyList(),
            intervalId: Long? = null,
            planEvent: PlanEventRef? = null,
            goal: ActivityGoal? = null,
            countdownSeconds: Int = 0,
        ) {
            context.startForegroundService(
                Intent(context, TrackingService::class.java)
                    .setAction(ACTION_START)
                    .putExtra(EXTRA_TYPE, type.name)
                    .putExtra(EXTRA_ROUTE, routeId ?: -1L)
                    .putExtra(EXTRA_GEAR, gearIds.toLongArray())
                    .putExtra(EXTRA_INTERVAL, intervalId ?: -1L)
                    .putExtra(EXTRA_PLAN_EVENT, planEvent?.eventId ?: -1L)
                    .putExtra(EXTRA_PLAN_OCCURRENCE, planEvent?.occurrence ?: 0)
                    .putExtra(EXTRA_GOAL, goal?.takeIf { it.isSet }?.let(ActivityGoals::encode))
                    .putExtra(EXTRA_COUNTDOWN, countdownSeconds),
            )
        }

        /** Cancels a start countdown; the activity is never created. */
        fun cancelCountdown(context: Context) = send(context, ACTION_CANCEL_COUNTDOWN)

        fun pause(context: Context) = send(context, ACTION_PAUSE)
        fun resume(context: Context) = send(context, ACTION_RESUME)

        fun changeType(context: Context, type: ActivityType) {
            context.startService(
                Intent(context, TrackingService::class.java).setAction(ACTION_CHANGE_TYPE).putExtra(EXTRA_TYPE, type.name),
            )
        }
        fun stop(context: Context) = send(context, ACTION_STOP)

        /** Ends tracking and deletes the activity instead of saving it. */
        fun discard(context: Context) = send(context, ACTION_DISCARD)

        private fun send(context: Context, action: String) {
            context.startService(Intent(context, TrackingService::class.java).setAction(action))
        }
    }
}
