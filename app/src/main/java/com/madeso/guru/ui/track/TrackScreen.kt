package com.madeso.guru.ui.track

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.automirrored.filled.EventNote
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.SatelliteAlt
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.SmallFloatingActionButton
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.madeso.guru.data.db.GearUsage
import com.madeso.guru.data.db.RouteEntity
import com.madeso.guru.data.settings.AppSettings
import com.madeso.guru.data.settings.HeartRateSensor
import com.madeso.guru.domain.ActivityGoal
import com.madeso.guru.domain.ActivityType
import com.madeso.guru.domain.StartSelection
import com.madeso.guru.domain.Energy
import com.madeso.guru.domain.Formatters
import com.madeso.guru.domain.Geo
import com.madeso.guru.domain.GpsInfo
import com.madeso.guru.domain.IntervalPlan
import com.madeso.guru.domain.LatLon
import com.madeso.guru.domain.PlannedRoute
import com.madeso.guru.domain.RoutePoint
import com.madeso.guru.domain.UnitSystem
import com.madeso.guru.domain.WeatherFormat
import com.madeso.guru.heartrate.BluetoothPermissions
import com.madeso.guru.location.hasLocationPermission
import com.madeso.guru.location.lastKnownLocation
import com.madeso.guru.tracking.TrackingState
import com.madeso.guru.ui.common.Stat
import com.madeso.guru.ui.common.StatRow
import com.madeso.guru.ui.common.TopBarMenu
import com.madeso.guru.ui.common.icon
import com.madeso.guru.ui.intervals.IntervalCard
import com.madeso.guru.ui.map.AccuracyCircle
import com.madeso.guru.ui.map.RouteMap
import com.madeso.guru.ui.plans.PlanEventChip
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import com.madeso.guru.ui.common.MenuAction
import com.madeso.guru.ui.common.SensorDiagnosticsPanel
import com.madeso.guru.ui.common.rememberNow
import com.madeso.guru.ui.common.sensorSummary
import com.madeso.guru.heartrate.SensorDiagnostics
import androidx.compose.material.icons.filled.MonitorHeart

private val TrackingPermissions = arrayOf(
    Manifest.permission.ACCESS_FINE_LOCATION,
    Manifest.permission.ACCESS_COARSE_LOCATION,
    Manifest.permission.POST_NOTIFICATIONS,
)

/**
 * Start and live tracking screen. The map fills the whole tab, drawn behind the status bar, and every
 * control floats above it.
 */
@Composable
fun TrackScreen(
    onFinished: (activityId: Long) -> Unit,
    onOpenPresets: () -> Unit,
    onSavePreset: (StartSelection) -> Unit,
    onOpenIntervals: () -> Unit = {},
    onOpenPlans: () -> Unit = {},
    onOpenStartOptions: () -> Unit = {},
    typePick: ActivityTypePick = ActivityTypePick.None,
    viewModel: TrackViewModel = viewModel(factory = TrackViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val routes by viewModel.routes.collectAsStateWithLifecycle()
    val gear by viewModel.gear.collectAsStateWithLifecycle()
    val selectedType by viewModel.selectedType.collectAsStateWithLifecycle()
    val selectedRouteId by viewModel.selectedRouteId.collectAsStateWithLifecycle()
    val selectedRoute by viewModel.selectedRoute.collectAsStateWithLifecycle()
    val intervals by viewModel.intervals.collectAsStateWithLifecycle()
    val selectedInterval by viewModel.selectedInterval.collectAsStateWithLifecycle()
    val selectedGoal by viewModel.selectedGoal.collectAsStateWithLifecycle()
    val selectedPlanEvent by viewModel.selectedPlanEvent.collectAsStateWithLifecycle()
    val selectedGear by viewModel.selectedGear.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val sensorReadings by viewModel.sensorReadings.collectAsStateWithLifecycle()
    val sensorDiagnostics by viewModel.sensorDiagnostics.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.applyPendingPresets() }
    // While tracking, a picked type changes the running activity; before starting, the one to start.
    PickedActivityTypeEffect(typePick) { type ->
        if (state is TrackingState.Active) viewModel.changeActiveType(type) else viewModel.selectType(type)
    }
    val activeType = (state as? TrackingState.Active)?.type
    val changeType: () -> Unit = { activeType?.let(typePick.open) }
    val context = LocalContext.current
    LaunchedEffect(message) {
        message?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            viewModel.messageShown()
        }
    }
    var confirmDiscard by remember { mutableStateOf(false) }
    val paused = (state as? TrackingState.Active)?.paused == true
    val menu = if (state !is TrackingState.Active) {
        listOf(
            MenuAction("Save as preset", Icons.Filled.BookmarkAdd) {
                onSavePreset(viewModel.presetSelection())
            },
            MenuAction("Start presets", Icons.Filled.Bookmarks, onClick = onOpenPresets),
            MenuAction("Intervals", Icons.Filled.Timer, onClick = onOpenIntervals),
            MenuAction("Training plans", Icons.AutoMirrored.Filled.EventNote, onClick = onOpenPlans),
        )
    } else {
        listOf(
            MenuAction("Change activity type", Icons.Filled.SwapHoriz, onClick = changeType),
            MenuAction(
                if (settings.showGpsDetails) "Hide GPS details" else "Show GPS details",
                Icons.Filled.SatelliteAlt,
            ) { viewModel.setShowGpsDetails(!settings.showGpsDetails) },
        ) + listOfNotNull(
            MenuAction(
                if (settings.showSensorDetails) "Hide sensor details" else "Show sensor details",
                Icons.Filled.MonitorHeart,
            ) { viewModel.setShowSensorDetails(!settings.showSensorDetails) }
                .takeIf { (state as? TrackingState.Active)?.heartRate != null },
        ) + listOf(
            MenuAction(
                if (settings.trackDataView) "Show map" else "Data only",
                if (settings.trackDataView) Icons.Filled.Map else Icons.Filled.Dashboard,
            ) { viewModel.setTrackDataView(!settings.trackDataView) },
        ) + listOfNotNull(
            MenuAction(
                if (settings.trackStatsCollapsed) "Expand stats" else "Collapse stats",
                if (settings.trackStatsCollapsed) Icons.Filled.UnfoldMore else Icons.Filled.UnfoldLess,
            ) { viewModel.setTrackStatsCollapsed(!settings.trackStatsCollapsed) }.takeIf { !settings.trackDataView },
            MenuAction("Discard activity", Icons.Filled.DeleteForever, destructive = true) {
                confirmDiscard = true
            }.takeIf { paused },
        )
    }
    if (confirmDiscard && paused) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("Discard activity?") },
            text = { Text("Tracking stops and this activity is deleted without being saved. This can't be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDiscard = false
                    viewModel.discard()
                }) { Text("Discard", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("Keep") } },
        )
    }
    when (val s = state) {
        TrackingState.Idle, is TrackingState.Countdown -> StartContent(
            onStart = viewModel::start,
            countdown = s as? TrackingState.Countdown,
            onCancelCountdown = viewModel::cancelCountdown,
            heartRateSensor = settings.heartRateSensor,
            routes = routes,
            gear = gear,
            selectedType = selectedType,
            selectedRoute = selectedRoute,
            selectedRouteId = selectedRouteId,
            selectedGear = selectedGear,
            onPickType = { typePick.open(selectedType) },
            onRouteSelected = viewModel::selectRoute,
            intervals = intervals,
            selectedInterval = selectedInterval,
            planEvent = selectedPlanEvent?.second,
            onClearPlanEvent = viewModel::clearPlanEvent,
            onIntervalSelected = viewModel::selectInterval,
            onOpenIntervals = onOpenIntervals,
            goal = selectedGoal,
            onGoalSet = viewModel::setGoal,
            onGearSelected = viewModel::setSelectedGear,
            onCountdownSelected = viewModel::setStartCountdownSeconds,
            encouragement = viewModel.encouragementActions,
            onOpenOptions = onOpenStartOptions,
            heartRate = sensorReadings.heartRate,
            settings = settings,
            menu = menu,
        )
        is TrackingState.Active -> ActiveContent(
            state = s,
            settings = settings,
            menu = menu,
            onPause = viewModel::pause,
            onResume = viewModel::resume,
            onChangeType = changeType,
            onExpandStats = { viewModel.setTrackStatsCollapsed(false) },
            onCollapseStats = { viewModel.setTrackStatsCollapsed(true) },
            sensor = sensorDiagnostics.takeIf { s.heartRate != null },
            onComplete = {
                viewModel.stop()
                onFinished(s.activityId)
            },
        )
    }
}

/** Background of the cards floating over the map: the surface, slightly see-through. */
@Composable
private fun floatingColor() = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)

/** The screen's menu as a round button floating over the map. */
@Composable
private fun FloatingMenuButton(menu: List<MenuAction>, modifier: Modifier = Modifier) {
    if (menu.isEmpty()) return
    Surface(modifier, shape = CircleShape, color = floatingColor(), shadowElevation = 4.dp) { TopBarMenu(menu) }
}

/** Shown after the map was dragged away from the position: centers it again and resumes following. */
@Composable
private fun RecenterButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    SmallFloatingActionButton(
        onClick = onClick,
        modifier = modifier,
        containerColor = floatingColor(),
        contentColor = MaterialTheme.colorScheme.primary,
    ) {
        Icon(Icons.Filled.MyLocation, contentDescription = "Recenter on my position")
    }
}

/** Measures floating controls so the map can keep its attribution clear of them. */
@Composable
private fun Modifier.measureHeight(onHeight: (Dp) -> Unit): Modifier {
    val density = LocalDensity.current
    return onSizeChanged { onHeight(with(density) { it.height.toDp() }) }
}

@Composable
private fun StartContent(
    onStart: () -> Unit,
    /** The tracking service's countdown before starting, null when not counting down. */
    countdown: TrackingState.Countdown?,
    onCancelCountdown: () -> Unit,
    heartRateSensor: HeartRateSensor?,
    routes: List<RouteEntity>,
    gear: List<GearUsage>,
    selectedType: ActivityType,
    selectedRoute: PlannedRoute?,
    selectedRouteId: Long?,
    selectedGear: Set<Long>,
    onPickType: () -> Unit,
    onRouteSelected: (Long?) -> Unit,
    intervals: List<IntervalPlan>,
    selectedInterval: IntervalPlan?,
    onIntervalSelected: (Long?) -> Unit,
    onOpenIntervals: () -> Unit,
    goal: ActivityGoal?,
    onGoalSet: (ActivityGoal?, Boolean) -> Unit,
    planEvent: String?,
    onClearPlanEvent: () -> Unit,
    onGearSelected: (Set<Long>) -> Unit,
    onCountdownSelected: (Int) -> Unit,
    encouragement: EncouragementActions,
    onOpenOptions: () -> Unit,
    heartRate: HeartRatePreview?,
    settings: AppSettings,
    menu: List<MenuAction>,
) {
    val context = LocalContext.current
    var permissionDenied by remember { mutableStateOf(false) }
    // Where the user is, so the map shows the surroundings before starting; refreshed on return.
    var lastKnown by remember { mutableStateOf(context.lastKnownLocation()) }
    var notificationsAllowed by remember { mutableStateOf(context.hasNotificationPermission()) }
    LifecycleResumeEffect(Unit) {
        lastKnown = context.lastKnownLocation()
        notificationsAllowed = context.hasNotificationPermission()
        onPauseOrDispose {}
    }
    var notificationsRefused by remember { mutableStateOf(false) }
    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notificationsAllowed = granted
        notificationsRefused = !granted
    }
    // Permissions are asked before counting. The countdown runs in the tracking service, which is started in the
    // foreground right away, so locking the screen, Back or leaving the app don't interrupt it; only Cancel does.
    fun begin() = onStart()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (context.hasLocationPermission()) {
            permissionDenied = false
            lastKnown = context.lastKnownLocation()
            begin()
        } else {
            permissionDenied = true
        }
    }
    var controlsHeight by remember { mutableStateOf(0.dp) }
    // Dragging the map stops following the position until Recenter is tapped.
    var following by rememberSaveable { mutableStateOf(true) }

    Box(Modifier.fillMaxSize()) {
        RouteMap(
            points = emptyList(),
            style = settings.mapStyle,
            // Show the whole route when one is picked, otherwise where the user is.
            followLatest = selectedRoute == null && following,
            onUserPan = { following = false },
            modifier = Modifier.fillMaxSize(),
            plannedRoute = selectedRoute?.points.orEmpty(),
            edgeToEdge = true,
            fitRequest = selectedRoute?.id?.hashCode() ?: 0,
            position = lastKnown?.let {
                AccuracyCircle(LatLon(it.latitude, it.longitude), if (it.hasAccuracy()) it.accuracy.toDouble() else 0.0)
            },
            emptyText = "Pick a route to see it here. Your track is drawn once you start.",
            overlayPadding = PaddingValues(bottom = controlsHeight),
        )
        FloatingMenuButton(menu, Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(12.dp))
        if (!following && selectedRoute == null && lastKnown != null && countdown == null) {
            RecenterButton(
                onClick = { following = true },
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = controlsHeight + 8.dp),
            )
        }
        if (countdown == null) {
            heartRate?.let {
                HeartRatePill(it, onClick = onOpenOptions, modifier = Modifier.align(Alignment.TopStart).statusBarsPadding().padding(12.dp))
            }
        }
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .measureHeight { controlsHeight = it }
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (countdown != null) {
                StartCountdown(
                    remaining = countdown.remaining,
                    total = countdown.total,
                    title = "Starting ${countdown.type.label}",
                    onCancel = onCancelCountdown,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
                return@Column
            }
            ElevatedCard(Modifier.fillMaxWidth(), colors = CardDefaults.elevatedCardColors(containerColor = floatingColor())) {
                Column(Modifier.padding(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    planEvent?.let { PlanEventChip(it, onClear = onClearPlanEvent, modifier = Modifier.padding(horizontal = 4.dp)) }
                    StartOptionsBar(
                        type = selectedType,
                        onPickType = onPickType,
                        routes = routes,
                        selectedRouteId = selectedRouteId,
                        onRouteSelected = onRouteSelected,
                        intervals = intervals,
                        selectedInterval = selectedInterval,
                        onIntervalSelected = onIntervalSelected,
                        onOpenIntervals = onOpenIntervals,
                        goal = goal,
                        rememberGoal = settings.rememberGoal,
                        onGoalSet = onGoalSet,
                        gear = gear,
                        selectedGear = selectedGear,
                        onGearSelected = onGearSelected,
                        countdownSeconds = settings.startCountdownSeconds,
                        onCountdownSelected = onCountdownSelected,
                        settings = settings,
                        encouragement = encouragement,
                        units = settings.units,
                        onMore = onOpenOptions,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                    if (!notificationsAllowed) {
                        Text(
                            "Notifications are off, so there is no tracking notification to pause or stop from " +
                                "outside the app.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 12.dp),
                        )
                        if (notificationsRefused) {
                            TextButton(onClick = { context.openAppSettings() }) { Text("Allow in app settings") }
                        } else {
                            TextButton(onClick = { notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }) {
                                Text("Allow notifications")
                            }
                        }
                    }
                    if (permissionDenied) {
                        Text(
                            "Location permission is required to track activities.",
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 12.dp),
                        )
                        TextButton(onClick = { context.openAppSettings() }) { Text("Open app settings") }
                    }
                }
            }
            Button(
                onClick = {
                    val required = buildList {
                        addAll(TrackingPermissions)
                        // Scanning finds sensors again after their address changed (e.g. a Fitbit Air).
                        if (heartRateSensor != null) addAll(BluetoothPermissions)
                        // Optional: tracking starts without it, just without steps.
                        if (selectedType.countsSteps) add(Manifest.permission.ACTIVITY_RECOGNITION)
                    }
                    val missing = required.filter {
                        ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
                    }
                    if (missing.isEmpty()) begin() else launcher.launch(missing.toTypedArray())
                },
                modifier = Modifier.fillMaxWidth().height(56.dp),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 6.dp),
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                Spacer(Modifier.size(8.dp))
                val route = routes.firstOrNull { it.id == selectedRouteId }
                Text(
                    if (route == null) "Start ${selectedType.label}" else "Start ${selectedType.label} following ${route.name}",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun ActiveContent(
    state: TrackingState.Active,
    settings: AppSettings,
    menu: List<MenuAction>,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onChangeType: () -> Unit,
    onExpandStats: () -> Unit,
    onCollapseStats: () -> Unit,
    sensor: SensorDiagnostics?,
    onComplete: () -> Unit,
) {
    val now by produceState(SystemClock.elapsedRealtime()) {
        while (true) {
            value = SystemClock.elapsedRealtime()
            delay(250)
        }
    }
    val elapsed = state.elapsedMs(now)
    val calories = state.calories(now)
    var controlsHeight by remember { mutableStateOf(0.dp) }
    val context = LocalContext.current
    var notificationsAllowed by remember { mutableStateOf(context.hasNotificationPermission()) }
    LifecycleResumeEffect(Unit) {
        notificationsAllowed = context.hasNotificationPermission()
        onPauseOrDispose {}
    }

    val view = LocalView.current
    DisposableEffect(settings.keepScreenOn) {
        view.keepScreenOn = settings.keepScreenOn
        onDispose { view.keepScreenOn = false }
    }

    // Stopping only pauses; the activity is completed from the pause screen.
    if (state.paused) {
        PausedContent(state, settings, menu, elapsed, calories, onResume, onChangeType, onExpandStats, onCollapseStats, sensor, onComplete)
        return
    }

    // The GPS heading is only meaningful while moving; standing still keeps the last one.
    var bearing by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(state.fix) {
        val fix = state.fix ?: return@LaunchedEffect
        val heading = fix.bearingDegrees
        if (heading != null && (fix.speedMetersPerSecond ?: 0f) >= MIN_HEADING_SPEED) bearing = heading
    }
    val dataView = settings.trackDataView
    val collapsed = settings.trackStatsCollapsed && !dataView
    val mapBearing = bearing.takeIf { settings.rotateMap && !dataView }
    // Dragging the map stops following the position until Recenter is tapped.
    var following by rememberSaveable { mutableStateOf(true) }

    Box(Modifier.fillMaxSize()) {
        val fix = state.fix
        val notice = "Notifications are off: stop and complete only from here.".takeIf { !notificationsAllowed }
        if (dataView) {
            DataDashboard(
                state, settings, elapsed, calories, onChangeType, sensor, menu,
                bottomPadding = controlsHeight,
                notice = notice,
                gpsRows = if (settings.showGpsDetails) GpsInfo.rows(fix, state.satellites, settings.units, now) else null,
            )
        } else {
            RouteMap(
                bearing = mapBearing,
                points = state.points,
                style = settings.mapStyle,
                followLatest = following,
                onUserPan = { following = false },
                modifier = Modifier.fillMaxSize(),
                plannedRoute = state.route?.points.orEmpty(),
                edgeToEdge = true,
                position = fix?.let { AccuracyCircle(LatLon(it.latitude, it.longitude), (it.accuracyMeters ?: 0f).toDouble()) },
                emptyText = "Waiting for GPS…",
                overlayPadding = PaddingValues(bottom = controlsHeight),
            )
            Column(
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.Top) {
                    if (collapsed) {
                        CollapsedStats(state, settings, elapsed, onExpandStats, Modifier.weight(1f))
                    } else {
                        ExpandedStatsCard(onCollapseStats, Modifier.weight(1f)) {
                            LiveStats(state, settings, elapsed, calories, onChangeType, sensor)
                        }
                    }
                    if (menu.isNotEmpty()) {
                        Spacer(Modifier.size(8.dp))
                        FloatingMenuButton(menu)
                    }
                }
                notice?.let {
                    Surface(shape = MaterialTheme.shapes.small, color = floatingColor(), shadowElevation = 2.dp) {
                        Text(
                            it,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
                if (settings.showGpsDetails) {
                    GpsDetailsOverlay(rows = GpsInfo.rows(fix, state.satellites, settings.units, now))
                }
                if (settings.showSensorDetails && sensor != null) SensorDetailsOverlay(sensor)
            }
        }
        Column(
            Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = controlsHeight + 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (!following && !dataView) RecenterButton(onClick = { following = true })
            if (mapBearing != null) {
                // Where north is, since the map no longer has it up.
                Surface(shape = CircleShape, color = floatingColor(), shadowElevation = 2.dp) {
                    Icon(
                        Icons.Filled.Navigation,
                        contentDescription = "North",
                        modifier = Modifier.padding(8.dp).size(24.dp).rotate(-mapBearing),
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
        Button(
            onClick = onPause,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .measureHeight { controlsHeight = it }
                .padding(12.dp)
                .height(64.dp),
            elevation = ButtonDefaults.buttonElevation(defaultElevation = 6.dp),
        ) {
            Icon(Icons.Filled.Stop, contentDescription = null)
            Spacer(Modifier.size(8.dp))
            Text("Stop", style = MaterialTheme.typography.titleMedium)
        }
    }
}

/**
 * Shown while an activity is paused (also after Stop): the whole route so far with a summary, and the choice
 * to resume or to complete the activity, which saves it and ends tracking.
 */
@Composable
private fun PausedContent(
    state: TrackingState.Active,
    settings: AppSettings,
    menu: List<MenuAction>,
    elapsed: Long,
    calories: Double,
    onResume: () -> Unit,
    onChangeType: () -> Unit,
    onExpandStats: () -> Unit,
    onCollapseStats: () -> Unit,
    sensor: SensorDiagnostics?,
    onComplete: () -> Unit,
) {
    var controlsHeight by remember { mutableStateOf(0.dp) }
    val dataView = settings.trackDataView
    val collapsed = settings.trackStatsCollapsed && !dataView
    val pausedCard: @Composable (Modifier) -> Unit = { modifier ->
        if (collapsed) {
            CollapsedStats(state, settings, elapsed, onExpandStats, modifier)
        } else {
            ExpandedStatsCard(onCollapseStats, modifier) {
                Column(Modifier.padding(top = 12.dp)) {
                    Text(
                        "Paused",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                    Text(
                        "Resume to keep tracking, or complete the activity to save it.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                    LiveStats(state, settings, elapsed, calories, onChangeType, sensor)
                }
            }
        }
    }
    Box(Modifier.fillMaxSize()) {
        if (dataView) {
            DataDashboard(state, settings, elapsed, calories, onChangeType, sensor, menu, bottomPadding = controlsHeight)
        } else RouteMap(
            points = state.points,
            style = settings.mapStyle,
            // Show the whole route rather than following the position.
            followLatest = false,
            modifier = Modifier.fillMaxSize(),
            plannedRoute = state.route?.points.orEmpty(),
            edgeToEdge = true,
            emptyText = "No GPS points recorded yet",
            overlayPadding = PaddingValues(bottom = controlsHeight),
        )
        if (!dataView) FloatingMenuButton(menu, Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(12.dp))
        if (!dataView && settings.showSensorDetails && sensor != null) {
            SensorDetailsOverlay(
                sensor,
                Modifier
                    .align(Alignment.TopStart)
                    .statusBarsPadding()
                    // Clear of the menu button in the top right corner.
                    .padding(start = 12.dp, top = 12.dp, end = 72.dp),
            )
        }
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .measureHeight { controlsHeight = it }
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!dataView) pausedCard(Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FilledTonalButton(
                    onClick = onResume,
                    modifier = Modifier.weight(1f).height(56.dp),
                    elevation = ButtonDefaults.filledTonalButtonElevation(defaultElevation = 6.dp),
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null)
                    Spacer(Modifier.size(8.dp))
                    Text("Resume")
                }
                Button(
                    onClick = onComplete,
                    modifier = Modifier.weight(1f).height(56.dp),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 6.dp),
                ) {
                    Icon(Icons.Filled.Check, contentDescription = null)
                    Spacer(Modifier.size(8.dp))
                    Text("Complete")
                }
            }
        }
    }
}

/** The expanded stats card floating over the map; tapping it (outside its own buttons) collapses it. */
@Composable
private fun ExpandedStatsCard(onCollapse: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    ElevatedCard(
        modifier.clip(CardDefaults.elevatedShape).clickable(onClickLabel = "Collapse stats", onClick = onCollapse),
        colors = CardDefaults.elevatedCardColors(containerColor = floatingColor()),
    ) { content() }
}

/**
 * The "Data only" view: instead of the map, the numbers as large tiles on a plain background, the time first,
 * then distance and pace, then the rest two by two, followed by the interval, goal and route.
 */
@Composable
private fun DataDashboard(
    state: TrackingState.Active,
    settings: AppSettings,
    elapsed: Long,
    calories: Double,
    onChangeType: () -> Unit,
    sensor: SensorDiagnostics?,
    menu: List<MenuAction>,
    bottomPadding: Dp,
    notice: String? = null,
    gpsRows: List<Pair<String, String>>? = null,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxSize()
            .background(colors.surface)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomPadding + 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Tapping the type picks another, for an activity started with the wrong one.
            Surface(onClick = onChangeType, shape = CircleShape, color = colors.secondaryContainer) {
                Row(Modifier.padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(state.type.icon, contentDescription = null, Modifier.size(20.dp))
                    Spacer(Modifier.size(8.dp))
                    Text(state.type.label, style = MaterialTheme.typography.titleSmall)
                    Icon(Icons.Filled.ArrowDropDown, contentDescription = "Change activity type", Modifier.size(20.dp))
                }
            }
            Spacer(Modifier.weight(1f))
            val accuracy = state.lastAccuracy
            Surface(shape = CircleShape, color = if (state.paused) colors.tertiaryContainer else colors.surfaceContainerHigh) {
                Text(
                    when {
                        state.paused -> "Paused"
                        state.fix == null -> "Waiting for GPS…"
                        accuracy == null -> "GPS"
                        else -> "GPS ±" + GpsInfo.length(accuracy.toDouble(), settings.units)
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = if (state.paused) colors.onTertiaryContainer else colors.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
            if (menu.isNotEmpty()) {
                Spacer(Modifier.size(4.dp))
                TopBarMenu(menu)
            }
        }
        notice?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = colors.error) }
        if (state.paused) {
            Text(
                "Resume to keep tracking, or complete the activity to save it.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
        }
        DataTile(
            "Time",
            Formatters.duration(elapsed),
            Modifier.fillMaxWidth(),
            valueStyle = MaterialTheme.typography.displayLarge,
            container = colors.primaryContainer,
            content = colors.onPrimaryContainer,
            centered = true,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            DataTile(
                "Distance",
                Formatters.distance(state.distanceMeters, settings.units),
                Modifier.weight(1f),
                valueStyle = MaterialTheme.typography.headlineLarge,
            )
            DataTile(
                if (state.type.showsSpeed) "Avg speed" else "Avg pace",
                Formatters.paceOrSpeed(state.type, elapsed, state.distanceMeters, settings.units),
                Modifier.weight(1f),
                valueStyle = MaterialTheme.typography.headlineLarge,
            )
        }
        val tiles = listOfNotNull(
            state.heartRate?.let { hr -> Stat(if (hr.connected) "Heart rate" else "Connecting…", hr.bpm?.let { "$it bpm" } ?: "--") },
            state.heartRate?.averageBpm?.let { Stat("Avg heart rate", "$it bpm") },
            state.heartRate?.maxBpm?.let { Stat("Max heart rate", "$it bpm") },
            state.steps?.let { Stat("Steps", Formatters.steps(it)) },
            state.cadence?.let { Stat("Cadence", "$it spm") },
            Stat("Calories", Formatters.calories(calories)),
            Stat("Water loss", Formatters.water(Energy.waterMl(calories), settings.units)),
            state.sensors.ascentMeters?.let { Stat("Ascent", GpsInfo.length(it, settings.units)) },
            state.sensors.temperatureC?.let { Stat("Air", WeatherFormat.temperature(it, settings.units)) },
            state.sensors.humidityPercent?.let { Stat("Humidity", "${it.roundToInt()}%") },
        )
        for (pair in tiles.chunked(2)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for (stat in pair) DataTile(stat.label, stat.value, Modifier.weight(1f))
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        state.interval?.let { interval ->
            DataPanel { IntervalCard(interval, state.heartRate?.bpm, settings.units) }
        }
        state.goal?.let { goal ->
            DataPanel { GoalCard(goal, elapsed, state.distanceMeters, state.heartRate?.bpm, settings.units) }
        }
        state.route?.let { route ->
            DataPanel { Box(Modifier.padding(16.dp)) { RouteProgressLine(route, state.points.lastOrNull(), settings.units) } }
        }
        sensor?.let {
            Text(
                "Heart rate sensor: " + sensorSummary(it, rememberNow()),
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
            )
            if (settings.showSensorDetails) DataPanel { SensorDiagnosticsPanel(it, Modifier.padding(16.dp)) }
        }
        gpsRows?.let { GpsDetailsOverlay(it, Modifier.fillMaxWidth()) }
    }
}

/** One number in the data only view: a label over a large value, on a rounded tile. */
@Composable
private fun DataTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueStyle: TextStyle = MaterialTheme.typography.headlineMedium,
    container: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    content: Color = MaterialTheme.colorScheme.onSurface,
    centered: Boolean = false,
) {
    Surface(modifier, shape = MaterialTheme.shapes.large, color = container, contentColor = content) {
        Column(
            Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
        ) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = content.copy(alpha = 0.75f))
            Text(value, style = valueStyle, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** A wider part of the data only view, such as the interval or goal card. */
@Composable
private fun DataPanel(content: @Composable () -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) { content() }
}

/** The stats card collapsed to one line: type, time and distance; tapping it expands the card again. */
@Composable
private fun CollapsedStats(
    state: TrackingState.Active,
    settings: AppSettings,
    elapsed: Long,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onExpand,
        modifier = modifier,
        shape = CircleShape,
        color = floatingColor(),
        shadowElevation = 4.dp,
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(state.type.icon, contentDescription = state.type.label, Modifier.size(20.dp))
            if (state.paused) {
                Text("Paused", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.tertiary)
            }
            Text(
                Formatters.duration(elapsed),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                Formatters.distance(state.distanceMeters, settings.units),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(Icons.Filled.UnfoldMore, contentDescription = "Expand stats")
        }
    }
}

/** Time, distance and the other live numbers, in the card floating at the top of the map. */
@Composable
private fun LiveStats(
    state: TrackingState.Active,
    settings: AppSettings,
    elapsed: Long,
    calories: Double,
    onChangeType: () -> Unit,
    sensor: SensorDiagnostics?,
) {
    Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            // Tapping the type picks another, for an activity started with the wrong one.
            Row(
                Modifier.clip(MaterialTheme.shapes.small).clickable(onClickLabel = "Change activity type", onClick = onChangeType),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(state.type.icon, contentDescription = null, Modifier.size(20.dp))
                Spacer(Modifier.size(8.dp))
                Text(state.type.label, style = MaterialTheme.typography.titleSmall)
                Icon(Icons.Filled.ArrowDropDown, contentDescription = null, Modifier.size(20.dp))
            }
            Spacer(Modifier.weight(1f))
            val accuracy = state.lastAccuracy
            Text(
                when {
                    state.paused -> "Paused"
                    state.fix == null -> "Waiting for GPS…"
                    accuracy == null -> "GPS"
                    else -> "GPS ±" + GpsInfo.length(accuracy.toDouble(), settings.units)
                },
                style = MaterialTheme.typography.labelLarge,
                color = if (state.paused) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            Formatters.duration(elapsed),
            style = MaterialTheme.typography.displayMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
        StatRow(
            listOf(
                Stat("Distance", Formatters.distance(state.distanceMeters, settings.units)),
                Stat(
                    if (state.type.showsSpeed) "Avg speed" else "Avg pace",
                    Formatters.paceOrSpeed(state.type, elapsed, state.distanceMeters, settings.units),
                ),
            ) + listOfNotNull(
                state.heartRate?.let { hr ->
                    Stat(
                        if (hr.connected) "Heart rate" else "Connecting…",
                        hr.bpm?.let { "$it bpm" } ?: "--",
                    )
                },
            ),
        )
        StatRow(
            listOfNotNull(
                state.steps?.let { Stat("Steps", Formatters.steps(it)) },
                Stat("Calories", Formatters.calories(calories)),
                Stat("Water loss", Formatters.water(Energy.waterMl(calories), settings.units)),
            ),
        )
        // Phone sensors, only those the phone has and that have reported something.
        val sensorStats = listOfNotNull(
            state.heartRate?.averageBpm?.let { Stat("Avg HR", "$it bpm") },
            state.heartRate?.maxBpm?.let { Stat("Max HR", "$it bpm") },
            state.cadence?.let { Stat("Cadence", "$it spm") },
            state.sensors.ascentMeters?.let { Stat("Ascent", GpsInfo.length(it, settings.units)) },
            state.sensors.temperatureC?.let { Stat("Air", WeatherFormat.temperature(it, settings.units)) },
            state.sensors.humidityPercent?.let { Stat("Humidity", "${it.roundToInt()}%") },
        )
        // At most three per row so the numbers stay readable.
        sensorStats.chunked(3).forEach { StatRow(it) }
        sensor?.let {
            Text(
                "Heart rate sensor: " + sensorSummary(it, rememberNow()),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp),
            )
        }
        state.interval?.let { interval ->
            HorizontalDivider(Modifier.padding(horizontal = 12.dp))
            IntervalCard(interval, state.heartRate?.bpm, settings.units)
        }
        state.goal?.let { goal ->
            HorizontalDivider(Modifier.padding(horizontal = 12.dp))
            GoalCard(goal, elapsed, state.distanceMeters, state.heartRate?.bpm, settings.units)
        }
        state.route?.let { route ->
            Box(Modifier.padding(horizontal = 12.dp)) { RouteProgressLine(route, state.points.lastOrNull(), settings.units) }
        }
    }
}

/** The heart rate sensor connection details, floating over the map like the GPS details. */
@Composable
private fun SensorDetailsOverlay(sensor: SensorDiagnostics, modifier: Modifier = Modifier) {
    Surface(modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = floatingColor(), shadowElevation = 2.dp) {
        SensorDiagnosticsPanel(sensor, Modifier.padding(12.dp))
    }
}

/** GPS details drawn over the top of the live map. */
@Composable
private fun GpsDetailsOverlay(rows: List<Pair<String, String>>, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
        tonalElevation = 2.dp,
    ) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            for ((label, value) in rows) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(72.dp),
                    )
                    Text(value, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
}

@Composable
private fun RouteProgressLine(route: PlannedRoute, position: RoutePoint?, units: UnitSystem) {
    val progress = remember(route, position) {
        position?.let { Geo.progress(route.points, LatLon(it.latitude, it.longitude)) }
    }
    val offRoute = progress != null && progress.offRouteMeters > OFF_ROUTE_METERS
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.Route, contentDescription = null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.size(8.dp))
        Text(
            route.name,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            when {
                progress == null -> Formatters.distance(route.distanceMeters, units)
                offRoute -> "Off route by ${Formatters.distance(progress.offRouteMeters, units)}"
                else -> "${Formatters.distance(progress.remainingMeters, units)} left"
            },
            style = MaterialTheme.typography.labelLarge,
            color = if (offRoute) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Below this speed (m/s) the GPS heading is noise, so the map keeps its last direction. */
private const val MIN_HEADING_SPEED = 1f

/** Further than this from the planned route counts as off route; allows for GPS error and wide roads. */
private const val OFF_ROUTE_METERS = 50.0

/** The tracking notification, with its pause and stop buttons, needs this since Android 13. */
private fun Context.hasNotificationPermission(): Boolean =
    ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

private fun Context.openAppSettings() {
    startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
}
