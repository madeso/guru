package com.madeso.guru.ui.track

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.madeso.guru.data.db.GearUsage
import com.madeso.guru.data.db.RouteEntity
import com.madeso.guru.data.settings.AppSettings
import com.madeso.guru.data.settings.HeartRateSensor
import com.madeso.guru.domain.ActivityCategory
import com.madeso.guru.domain.ActivityType
import com.madeso.guru.domain.Energy
import com.madeso.guru.domain.Formatters
import com.madeso.guru.domain.Geo
import com.madeso.guru.domain.LatLon
import com.madeso.guru.domain.PlannedRoute
import com.madeso.guru.domain.RoutePoint
import com.madeso.guru.domain.UnitSystem
import com.madeso.guru.location.hasLocationPermission
import com.madeso.guru.tracking.TrackingState
import com.madeso.guru.ui.common.TitleTopBar
import com.madeso.guru.ui.common.Stat
import com.madeso.guru.ui.common.StatRow
import com.madeso.guru.ui.common.icon
import com.madeso.guru.ui.gear.GearPicker
import com.madeso.guru.ui.map.RouteMap
import kotlinx.coroutines.delay

private val TrackingPermissions = arrayOf(
    Manifest.permission.ACCESS_FINE_LOCATION,
    Manifest.permission.ACCESS_COARSE_LOCATION,
    Manifest.permission.POST_NOTIFICATIONS,
)

@Composable
fun TrackScreen(
    onFinished: (activityId: Long) -> Unit,
    viewModel: TrackViewModel = viewModel(factory = TrackViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val routes by viewModel.routes.collectAsStateWithLifecycle()
    val gear by viewModel.gear.collectAsStateWithLifecycle()
    val selectedGear by viewModel.selectedGear.collectAsStateWithLifecycle()
    Scaffold(topBar = { TitleTopBar("Track") }) { padding ->
        val contentModifier = Modifier.padding(padding).fillMaxSize().padding(16.dp)
        when (val s = state) {
            TrackingState.Idle -> StartContent(
                onStart = viewModel::start,
                heartRateSensor = settings.heartRateSensor,
                routes = routes,
                gear = gear,
                selectedGear = selectedGear,
                onTypeSelected = viewModel::onTypeSelected,
                onGearSelected = viewModel::setSelectedGear,
                units = settings.units,
                modifier = contentModifier,
            )
            is TrackingState.Active -> ActiveContent(
                state = s,
                settings = settings,
                onPause = viewModel::pause,
                onResume = viewModel::resume,
                onStop = {
                    viewModel.stop()
                    onFinished(s.activityId)
                },
                modifier = contentModifier,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StartContent(
    onStart: (ActivityType, routeId: Long?) -> Unit,
    heartRateSensor: HeartRateSensor?,
    routes: List<RouteEntity>,
    gear: List<GearUsage>,
    selectedGear: Set<Long>,
    onTypeSelected: (ActivityType) -> Unit,
    onGearSelected: (Set<Long>) -> Unit,
    units: UnitSystem,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var selectedType by rememberSaveable { mutableStateOf(ActivityType.RUN) }
    var selectedCategory by rememberSaveable { mutableStateOf(selectedType.category) }
    var selectedRouteId by rememberSaveable { mutableStateOf<Long?>(null) }
    val selectedRoute = routes.firstOrNull { it.id == selectedRouteId }
    LaunchedEffect(selectedType) { onTypeSelected(selectedType) }
    var permissionDenied by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (context.hasLocationPermission()) {
            permissionDenied = false
            onStart(selectedType, selectedRoute?.id)
        } else {
            permissionDenied = true
        }
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Activity type", style = MaterialTheme.typography.titleMedium)
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (category in ActivityCategory.entries) {
                FilterChip(
                    selected = category == selectedCategory,
                    onClick = { selectedCategory = category },
                    label = { Text(category.label) },
                    leadingIcon = { Icon(category.icon, contentDescription = null, Modifier.size(18.dp)) },
                )
            }
        }
        HorizontalDivider()
        FlowRow(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (type in ActivityType.inCategory(selectedCategory)) {
                FilterChip(
                    selected = type == selectedType,
                    onClick = { selectedType = type },
                    label = { Text(type.label) },
                    leadingIcon = { Icon(type.icon, contentDescription = null, Modifier.size(18.dp)) },
                )
            }
        }
        if (permissionDenied) {
            Text(
                "Location permission is required to track activities.",
                color = MaterialTheme.colorScheme.error,
            )
            TextButton(onClick = { context.openAppSettings() }) { Text("Open app settings") }
        }
        RoutePicker(routes, selectedRoute, units, onSelect = { selectedRouteId = it?.id })
        GearPicker(gear, selectedGear, units, onSelect = onGearSelected)
        if (heartRateSensor != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.Favorite,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.size(8.dp))
                Text(
                    "Heart rate from ${heartRateSensor.name}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Button(
            onClick = {
                val required = buildList {
                    addAll(TrackingPermissions)
                    if (heartRateSensor != null) add(Manifest.permission.BLUETOOTH_CONNECT)
                    // Optional: tracking starts without it, just without steps.
                    if (selectedType.countsSteps) add(Manifest.permission.ACTIVITY_RECOGNITION)
                }
                val missing = required.filter {
                    ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
                }
                if (missing.isEmpty()) onStart(selectedType, selectedRoute?.id) else launcher.launch(missing.toTypedArray())
            },
            modifier = Modifier.fillMaxWidth().height(64.dp),
        ) {
            Icon(Icons.Filled.PlayArrow, contentDescription = null)
            Spacer(Modifier.size(8.dp))
            Text("Start ${selectedType.label}", style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun RoutePicker(
    routes: List<RouteEntity>,
    selected: RouteEntity?,
    units: UnitSystem,
    onSelect: (RouteEntity?) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedCard(
            onClick = { expanded = true },
            enabled = routes.isNotEmpty(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Route, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.size(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Follow route", style = MaterialTheme.typography.labelMedium)
                    Text(
                        when {
                            routes.isEmpty() -> "No routes planned yet"
                            selected == null -> "None"
                            else -> "${selected.name} • ${Formatters.distance(selected.distanceMeters, units)}"
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (selected != null) {
                    IconButton(onClick = { onSelect(null) }) {
                        Icon(Icons.Filled.Close, contentDescription = "Don't follow a route")
                    }
                } else if (routes.isNotEmpty()) {
                    Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
                }
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text("None") },
                onClick = {
                    onSelect(null)
                    expanded = false
                },
            )
            for (route in routes) {
                DropdownMenuItem(
                    text = { Text("${route.name} • ${Formatters.distance(route.distanceMeters, units)}") },
                    onClick = {
                        onSelect(route)
                        expanded = false
                    },
                )
            }
        }
    }
}

@Composable
private fun ActiveContent(
    state: TrackingState.Active,
    settings: AppSettings,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val now by produceState(SystemClock.elapsedRealtime()) {
        while (true) {
            value = SystemClock.elapsedRealtime()
            delay(250)
        }
    }
    val elapsed = state.elapsedMs(now)
    val calories = state.calories(now)
    var confirmStop by remember { mutableStateOf(false) }

    val view = LocalView.current
    DisposableEffect(settings.keepScreenOn) {
        view.keepScreenOn = settings.keepScreenOn
        onDispose { view.keepScreenOn = false }
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(state.type.icon, contentDescription = null)
            Spacer(Modifier.size(8.dp))
            Text(state.type.label, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.weight(1f))
            Text(
                when {
                    state.paused -> "Paused"
                    state.lastAccuracy == null -> "Waiting for GPS…"
                    else -> "GPS ±${state.lastAccuracy.toInt()} m"
                },
                style = MaterialTheme.typography.labelLarge,
                color = if (state.paused) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            Formatters.duration(elapsed),
            style = MaterialTheme.typography.displayLarge,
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
        state.route?.let { route -> RouteProgressLine(route, state.points.lastOrNull(), settings.units) }
        RouteMap(
            points = state.points,
            style = settings.mapStyle,
            followLatest = true,
            modifier = Modifier.fillMaxWidth().weight(1f),
            plannedRoute = state.route?.points.orEmpty(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (state.paused) {
                FilledTonalButton(onClick = onResume, modifier = Modifier.weight(1f).height(56.dp)) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null)
                    Spacer(Modifier.size(8.dp))
                    Text("Resume")
                }
            } else {
                FilledTonalButton(onClick = onPause, modifier = Modifier.weight(1f).height(56.dp)) {
                    Icon(Icons.Filled.Pause, contentDescription = null)
                    Spacer(Modifier.size(8.dp))
                    Text("Pause")
                }
            }
            Button(
                onClick = { confirmStop = true },
                modifier = Modifier.weight(1f).height(56.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
            ) {
                Icon(Icons.Filled.Stop, contentDescription = null)
                Spacer(Modifier.size(8.dp))
                Text("Finish")
            }
        }
    }

    if (confirmStop) {
        AlertDialog(
            onDismissRequest = { confirmStop = false },
            title = { Text("Finish activity?") },
            text = { Text("The activity will be saved and tracking stops.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmStop = false
                    onStop()
                }) { Text("Finish") }
            },
            dismissButton = { TextButton(onClick = { confirmStop = false }) { Text("Cancel") } },
        )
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

/** Further than this from the planned route counts as off route; allows for GPS error and wide roads. */
private const val OFF_ROUTE_METERS = 50.0

private fun Context.openAppSettings() {
    startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
}
