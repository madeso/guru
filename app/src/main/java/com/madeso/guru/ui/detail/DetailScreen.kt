package com.madeso.guru.ui.detail

import androidx.compose.runtime.saveable.rememberSaveable
import com.madeso.guru.ui.map.AccuracyCircle
import com.madeso.guru.domain.LatLon
import com.madeso.guru.domain.Timeline
import com.madeso.guru.ui.duplicates.DuplicateCard
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddRoad
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.contracts.ExerciseRouteRequestContract
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.madeso.guru.domain.Energy
import com.madeso.guru.data.db.GearUsage
import com.madeso.guru.data.db.HealthSyncEntity
import com.madeso.guru.domain.GpsInfo
import com.madeso.guru.domain.HealthDataType
import com.madeso.guru.ui.common.WeatherCard
import com.madeso.guru.ui.health.ChooseSourceDialog
import com.madeso.guru.ui.health.HealthConnectCard
import com.madeso.guru.domain.Formatters
import com.madeso.guru.domain.UnitSystem
import com.madeso.guru.ui.common.BackTopBar
import com.madeso.guru.ui.common.Stat
import com.madeso.guru.ui.common.StatRow
import com.madeso.guru.ui.common.formatDateTime
import com.madeso.guru.ui.gear.icon
import com.madeso.guru.ui.intervals.IntervalTable
import com.madeso.guru.ui.map.MapShape
import com.madeso.guru.ui.map.RouteMap
import com.madeso.guru.ui.plans.ActivityPlanCard
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import com.madeso.guru.ui.common.MenuAction

@Composable
fun DetailScreen(
    onBack: () -> Unit,
    onOpenRoute: (Long) -> Unit,
    onOpenMap: () -> Unit,
    onEdit: () -> Unit,
    onExport: () -> Unit = {},
    onOpenPlan: (Long) -> Unit = {},
    onOpenDuplicate: (first: Long, second: Long) -> Unit = { _, _ -> },
    viewModel: DetailViewModel = viewModel(factory = DetailViewModel.Factory),
) {
    val activity by viewModel.activity.collectAsStateWithLifecycle()
    val followedRoute by viewModel.followedRoute.collectAsStateWithLifecycle()
    val points by viewModel.points.collectAsStateWithLifecycle()
    val elevation by viewModel.elevation.collectAsStateWithLifecycle()
    val pointTimes by viewModel.pointTimes.collectAsStateWithLifecycle()
    // The moment picked on the heart rate or height chart (epoch millis), marked on both charts and the map.
    var selectedTime by rememberSaveable { mutableStateOf<Long?>(null) }
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val heartRate by viewModel.heartRate.collectAsStateWithLifecycle()
    val weather by viewModel.weather.collectAsStateWithLifecycle()
    val intervals by viewModel.intervals.collectAsStateWithLifecycle()
    val plan by viewModel.plan.collectAsStateWithLifecycle()
    val gear by viewModel.gear.collectAsStateWithLifecycle()
    val duplicates by viewModel.duplicates.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // Health Connect asks the user before sharing another app's route; null means nothing was shared.
    val routeLauncher = rememberLauncherForActivityResult(ExerciseRouteRequestContract()) { route ->
        scope.launch {
            viewModel.markRouteRequested()
            val count = route?.let { viewModel.saveImportedRoute(it) } ?: 0
            val message = if (count > 0) "Added the route ($count GPS points)" else "No route was shared by Health Connect"
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }
    var confirmDelete by remember { mutableStateOf(false) }
    var chooseSource by remember { mutableStateOf(false) }
    var confirmReimport by remember { mutableStateOf(false) }
    var confirmSaveRoute by remember { mutableStateOf(false) }
    var routeName by remember { mutableStateOf("") }
    val healthSync by viewModel.healthSync.collectAsStateWithLifecycle()

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/gpx+xml"),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = viewModel.export(uri)
                Toast.makeText(context, if (ok) "Exported GPX" else "Export failed", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Scaffold(
        topBar = {
            val current = activity
            val menu = if (current == null) {
                emptyList()
            } else {
                buildList {
                    // A running activity is still owned by the tracker.
                    if (current.endTime != null) add(MenuAction("Edit activity", Icons.Filled.Edit, onClick = onEdit))
                    add(
                        MenuAction("Export GPX", Icons.Filled.FileDownload) {
                            val date = Instant.ofEpochMilli(current.startTime).atZone(ZoneId.systemDefault()).toLocalDate()
                            exportLauncher.launch("guru-${current.type.name.lowercase(Locale.ROOT)}-$date.gpx")
                        },
                    )
                    if (current.endTime != null) add(MenuAction("Export activity data", Icons.Filled.Share, onClick = onExport))
                    if (points.size >= 2) {
                        add(
                            MenuAction("Save as route", Icons.Filled.AddRoad) {
                                routeName = "${current.type.label} ${formatDateTime(current.startTime)}"
                                confirmSaveRoute = true
                            },
                        )
                    }
                    add(MenuAction("Delete", Icons.Filled.Delete, destructive = true) { confirmDelete = true })
                }
            }
            BackTopBar(current?.type?.label ?: "Activity", onBack, menu = menu)
        },
    ) { padding ->
        val current = activity
        if (current == null) {
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }
        // Activities recorded before calories were stored get an estimate from the current profile.
        val calories = remember(current, heartRate, settings) {
            current.calories ?: settings.profile().let { profile ->
                Energy.calories(
                    current.type,
                    profile,
                    current.durationMs,
                    current.distanceMeters,
                    Energy.heartRateEnergy(heartRate.map { it.time to it.bpm }, profile),
                )
            }
        }
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(formatDateTime(current.startTime), style = MaterialTheme.typography.titleMedium)
            ElevatedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatRow(
                        listOf(
                            Stat("Distance", Formatters.distance(current.distanceMeters, settings.units)),
                            Stat("Duration", Formatters.duration(current.durationMs)),
                        ),
                    )
                    StatRow(
                        listOf(
                            Stat(
                                "Avg pace",
                                Formatters.pace(current.durationMs, current.distanceMeters, settings.units),
                            ),
                            Stat(
                                "Avg speed",
                                Formatters.speed(current.durationMs, current.distanceMeters, settings.units),
                            ),
                        ),
                    )
                    if (current.avgHeartRate != null && current.maxHeartRate != null) {
                        StatRow(
                            listOf(
                                Stat("Avg heart rate", "${current.avgHeartRate} bpm"),
                                Stat("Max heart rate", "${current.maxHeartRate} bpm"),
                            ),
                        )
                    }
                    val sensorStats = listOfNotNull(
                        current.ascentMeters?.let { Stat("Ascent", GpsInfo.length(it, settings.units)) },
                        current.avgCadence?.let { Stat("Avg cadence", "$it spm") },
                        current.maxCadence?.let { Stat("Max cadence", "$it spm") },
                    )
                    if (sensorStats.isNotEmpty()) StatRow(sensorStats)
                    StatRow(
                        listOfNotNull(
                            current.steps?.let { Stat("Steps", Formatters.steps(it)) },
                            Stat("Calories", Formatters.calories(calories)),
                            Stat("Water loss", Formatters.water(Energy.waterMl(calories), settings.units)),
                        ),
                    )
                }
            }
            Text(
                "Calories and water loss are estimates" +
                    if (settings.weightKg == null) "; set your weight in Settings for better accuracy." else ".",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            plan?.let { info -> ActivityPlanCard(info, onOpenPlan = { onOpenPlan(info.planId) }) }
            for (link in duplicates) {
                DuplicateCard(link, onCompare = { onOpenDuplicate(link.pair.otherActivityId, link.pair.activityId) })
            }
            if (intervals.isNotEmpty()) IntervalTable(intervals, settings.units)
            WeatherCard(
                weather = weather,
                units = settings.units,
                onLookUp = if (settings.weatherEnabled && points.isNotEmpty() && current.endTime != null) {
                    {
                        scope.launch {
                            val error = viewModel.lookUpWeather()
                            Toast.makeText(context, error ?: "Weather updated", Toast.LENGTH_SHORT).show()
                        }
                    }
                } else {
                    null
                },
                hint = when {
                    !settings.weatherEnabled -> "Turn on weather lookup in Settings, or add the weather with Edit activity."
                    points.isEmpty() -> "There is no GPS position to look up the weather for. Add it with Edit activity."
                    else -> "No weather yet."
                },
            )
            GearCard(gear, settings.units)
            val hc = settings.healthConnect
            if (viewModel.healthConnectAvailable && (hc.enabled || healthSync != null)) {
                // A combined workout may have its route from another copy than the workout itself.
                val sessionId = healthSync?.routeSessionId ?: healthSync?.hcSessionId
                val canGetRoute = healthSync?.direction == HealthSyncEntity.IMPORTED && sessionId != null && points.isEmpty()
                HealthConnectCard(
                    activityType = current.type,
                    onGetRoute = if (canGetRoute) ({ sessionId?.let(routeLauncher::launch) }) else null,
                    onChooseSource = if (healthSync?.direction == HealthSyncEntity.IMPORTED) ({ chooseSource = true }) else null,
                    onReimport = if (healthSync?.direction == HealthSyncEntity.IMPORTED) ({ confirmReimport = true }) else null,
                    sync = healthSync,
                    canSync = hc.enabled && HealthDataType.SESSION in hc.writeTypes,
                    onSync = {
                        scope.launch {
                            val error = viewModel.syncToHealthConnect()
                            Toast.makeText(context, error ?: "Shared with Health Connect", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onRemove = {
                        scope.launch {
                            val error = viewModel.removeFromHealthConnect()
                            Toast.makeText(context, error ?: "Removed from Health Connect", Toast.LENGTH_SHORT).show()
                        }
                    },
                )
            }
            // The GPS point recorded closest to the selected moment.
            val selectedPoint = selectedTime?.takeIf { pointTimes.size == points.size }?.let { time ->
                points.getOrNull(Timeline.nearest(pointTimes.size, time) { pointTimes[it] })
            }
            Box(Modifier.fillMaxWidth().height(360.dp)) {
                RouteMap(
                    points = points,
                    style = settings.mapStyle,
                    followLatest = false,
                    modifier = Modifier.fillMaxSize(),
                    plannedRoute = followedRoute?.points.orEmpty(),
                    interactive = false,
                    position = selectedPoint?.let { AccuracyCircle(LatLon(it.latitude, it.longitude), 0.0) },
                )
                // Covers the map so drags scroll the page and a tap opens the fullscreen map.
                Box(
                    Modifier
                        .matchParentSize()
                        .clip(MapShape)
                        .clickable(onClickLabel = "Open map", onClick = onOpenMap),
                )
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                    modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
                ) {
                    Icon(
                        Icons.Filled.OpenInFull,
                        contentDescription = "Open map",
                        modifier = Modifier.padding(8.dp).size(20.dp),
                    )
                }
            }
            followedRoute?.let {
                Text(
                    "Followed route: ${it.name}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            current.endTime?.let {
                Text(
                    "Finished ${formatDateTime(it)} • ${points.size} GPS points",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            HeartRateChart(
                heartRate,
                Modifier.fillMaxWidth().height(160.dp),
                selectedTime = selectedTime,
                onSelect = { selectedTime = it },
            )
            elevation?.let {
                ElevationCard(
                    it,
                    settings.units,
                    activityStart = current.startTime,
                    heartRate = heartRate,
                    selectedTime = selectedTime,
                    onSelect = { time -> selectedTime = time },
                )
            }
        }
    }

    if (confirmSaveRoute) {
        AlertDialog(
            onDismissRequest = { confirmSaveRoute = false },
            title = { Text("Save as route?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Creates a planned route from this activity's GPS track. The activity is not changed.")
                    OutlinedTextField(
                        value = routeName,
                        onValueChange = { routeName = it },
                        label = { Text("Route name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = routeName.isNotBlank(),
                    onClick = {
                        confirmSaveRoute = false
                        scope.launch {
                            val id = viewModel.saveAsRoute(routeName.trim())
                            if (id != null) {
                                Toast.makeText(context, "Saved as route", Toast.LENGTH_SHORT).show()
                                onOpenRoute(id)
                            }
                        }
                    },
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { confirmSaveRoute = false }) { Text("Cancel") } },
        )
    }

    if (confirmReimport) {
        AlertDialog(
            onDismissRequest = { confirmReimport = false },
            title = { Text("Import again?") },
            text = {
                Text(
                    "Reads this workout from Health Connect again, to get data the app that recorded it added since, " +
                        "such as a route or heart rate. Changes made in Guru, like a different type or trimming, are " +
                        "replaced; gear and weather are kept.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmReimport = false
                    scope.launch {
                        val error = viewModel.reimport()
                        Toast.makeText(context, error ?: "Imported again from Health Connect", Toast.LENGTH_SHORT).show()
                    }
                }) { Text("Import again") }
            },
            dismissButton = { TextButton(onClick = { confirmReimport = false }) { Text("Cancel") } },
        )
    }

    if (chooseSource) {
        ChooseSourceDialog(
            load = viewModel::sourceAlternatives,
            onChoose = { choice, description ->
                chooseSource = false
                scope.launch {
                    val error = viewModel.replaceSource(choice)
                    Toast.makeText(context, error ?: description, Toast.LENGTH_SHORT).show()
                }
            },
            onDismiss = { chooseSource = false },
        )
    }

    if (confirmDelete) {
        DeleteActivityDialog(
            link = healthSync.toHealthLink(),
            behavior = settings.healthConnect.deleteBehavior,
            onDismiss = { confirmDelete = false },
            onConfirm = { choice ->
                confirmDelete = false
                scope.launch {
                    val error = viewModel.delete(choice)
                    when {
                        error != null -> Toast.makeText(context, error, Toast.LENGTH_LONG).show()
                        choice.fromGuru -> onBack()
                        else -> Toast.makeText(
                            context,
                            if (choice.fromHealthConnect) "Deleted from Health Connect" else "Health Connect link forgotten",
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                }
            },
        )
    }
}

@Composable
private fun GearCard(gear: List<GearUsage>, units: UnitSystem) {
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Gear", style = MaterialTheme.typography.titleSmall)
            if (gear.isEmpty()) {
                Text(
                    "No gear recorded",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            for (item in gear) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(item.icon, contentDescription = null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.size(12.dp))
                    Text(item.gear.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Text(
                        "${Formatters.distance(item.totalDistanceMeters, units)} total",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
