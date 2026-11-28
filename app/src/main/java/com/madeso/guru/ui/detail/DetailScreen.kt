package com.madeso.guru.ui.detail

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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.madeso.guru.domain.Energy
import com.madeso.guru.data.db.GearUsage
import com.madeso.guru.data.db.HealthSyncEntity
import com.madeso.guru.domain.HealthDataType
import com.madeso.guru.ui.health.HealthConnectCard
import com.madeso.guru.ui.health.HealthConnectDeleteChoice
import com.madeso.guru.ui.health.removesFromHealthConnect
import com.madeso.guru.domain.Formatters
import com.madeso.guru.domain.UnitSystem
import com.madeso.guru.ui.common.BackTopBar
import com.madeso.guru.ui.common.Stat
import com.madeso.guru.ui.common.StatRow
import com.madeso.guru.ui.common.formatDateTime
import com.madeso.guru.ui.gear.GearSelectionDialog
import com.madeso.guru.ui.gear.icon
import com.madeso.guru.ui.gear.kind
import com.madeso.guru.ui.map.MapShape
import com.madeso.guru.ui.map.RouteMap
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
    viewModel: DetailViewModel = viewModel(factory = DetailViewModel.Factory),
) {
    val activity by viewModel.activity.collectAsStateWithLifecycle()
    val followedRoute by viewModel.followedRoute.collectAsStateWithLifecycle()
    val points by viewModel.points.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val heartRate by viewModel.heartRate.collectAsStateWithLifecycle()
    val gear by viewModel.gear.collectAsStateWithLifecycle()
    val selectableGear by viewModel.selectableGear.collectAsStateWithLifecycle()
    var editGear by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var confirmDelete by remember { mutableStateOf(false) }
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
                    add(
                        MenuAction("Export GPX", Icons.Filled.FileDownload) {
                            val date = Instant.ofEpochMilli(current.startTime).atZone(ZoneId.systemDefault()).toLocalDate()
                            exportLauncher.launch("guru-${current.type.name.lowercase(Locale.ROOT)}-$date.gpx")
                        },
                    )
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
            GearCard(gear, settings.units, onEdit = { editGear = true })
            val hc = settings.healthConnect
            if (viewModel.healthConnectAvailable && (hc.enabled || healthSync != null)) {
                HealthConnectCard(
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
            HeartRateChart(heartRate, Modifier.fillMaxWidth().height(160.dp))
            Box(Modifier.fillMaxWidth().height(360.dp)) {
                RouteMap(
                    points = points,
                    style = settings.mapStyle,
                    followLatest = false,
                    modifier = Modifier.fillMaxSize(),
                    plannedRoute = followedRoute?.points.orEmpty(),
                    interactive = false,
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
        }
    }

    if (editGear) {
        GearSelectionDialog(
            gear = selectableGear,
            selected = gear.map { it.gear.id }.toSet(),
            units = settings.units,
            onDismiss = { editGear = false },
            onConfirm = {
                viewModel.setGear(it)
                editGear = false
            },
        )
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

    if (confirmDelete) {
        val exported = healthSync?.direction == HealthSyncEntity.EXPORTED && healthSync?.status == HealthSyncEntity.SYNCED
        var alsoFromHealthConnect by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete activity?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("This permanently removes the activity and its route.")
                    if (exported) {
                        HealthConnectDeleteChoice(
                            settings.healthConnect.deleteBehavior,
                            alsoFromHealthConnect,
                            { alsoFromHealthConnect = it },
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    val removeThere = exported &&
                        settings.healthConnect.deleteBehavior.removesFromHealthConnect(alsoFromHealthConnect)
                    scope.launch {
                        val error = viewModel.delete(removeThere)
                        if (error == null) onBack() else Toast.makeText(context, error, Toast.LENGTH_LONG).show()
                    }
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun GearCard(gear: List<GearUsage>, units: UnitSystem, onEdit: () -> Unit) {
    OutlinedCard(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 16.dp, top = 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Gear", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            IconButton(onClick = onEdit) { Icon(Icons.Filled.Edit, contentDescription = "Edit gear") }
        }
        Column(
            Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (gear.isEmpty()) {
                Text(
                    "No gear recorded",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            for (item in gear) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(item.kind.icon, contentDescription = null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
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
