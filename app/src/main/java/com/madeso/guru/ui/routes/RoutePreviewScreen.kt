package com.madeso.guru.ui.routes

import android.widget.Toast
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material3.Surface
import androidx.compose.ui.draw.clip
import com.madeso.guru.ui.map.MapShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.font.FontWeight
import com.madeso.guru.domain.UnitSystem
import com.madeso.guru.domain.RouteDetails
import com.madeso.guru.domain.RoutePoint
import com.madeso.guru.domain.RouteRun
import com.madeso.guru.ui.common.formatDate
import com.madeso.guru.ui.common.icon
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.madeso.guru.domain.Formatters
import com.madeso.guru.domain.LatLon
import com.madeso.guru.ui.common.BackTopBar
import com.madeso.guru.ui.common.MenuAction
import com.madeso.guru.ui.common.Stat
import com.madeso.guru.ui.common.StatRow
import com.madeso.guru.ui.common.formatDateTime
import com.madeso.guru.ui.common.openDirections
import com.madeso.guru.ui.common.plural
import com.madeso.guru.ui.map.RouteMap
import com.madeso.guru.ui.estimates.TimeEstimatesList
import kotlinx.coroutines.launch

/** Read-only view of a planned route; editing opens the planner from the menu. */
@Composable
fun RoutePreviewScreen(
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onOpenActivity: (Long) -> Unit,
    onOpenMap: () -> Unit,
    onOpenTimeEstimates: () -> Unit,
    onFindMatches: () -> Unit,
    viewModel: RoutePreviewViewModel = viewModel(factory = RoutePreviewViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val followed by viewModel.followed.collectAsStateWithLifecycle()
    val timeEstimates by viewModel.timeEstimates.collectAsStateWithLifecycle()
    val context = LocalContext.current
    fun navigate(to: LatLon?) {
        if (to == null || !context.openDirections(to)) {
            Toast.makeText(context, "No app could open the directions", Toast.LENGTH_SHORT).show()
        }
    }
    val scope = rememberCoroutineScope()
    var confirmDelete by remember { mutableStateOf(false) }
    val preview = (state as? RoutePreviewViewModel.State.Loaded)?.preview

    // Deleted here or in the planner: nothing left to show.
    LaunchedEffect(state) {
        if (state == RoutePreviewViewModel.State.Missing) onBack()
    }

    Scaffold(
        topBar = {
            BackTopBar(
                preview?.route?.name?.ifBlank { "Route" } ?: "Route",
                onBack,
                menu = if (preview == null) {
                    emptyList()
                } else {
                    listOf(
                        // These hand the position to Google Maps, only when tapped.
                        MenuAction("Navigate to start", Icons.Filled.Directions) { navigate(preview.route.points.firstOrNull()) },
                        MenuAction("Navigate to end", Icons.Filled.Flag) { navigate(preview.route.points.lastOrNull()) },
                        MenuAction("Find matching activities", Icons.Filled.Search, onClick = onFindMatches),
                        MenuAction("Edit route", Icons.Filled.Edit, onClick = onEdit),
                        MenuAction("Delete route", Icons.Filled.Delete, destructive = true) { confirmDelete = true },
                    )
                },
            )
        },
    ) { padding ->
        if (preview == null) {
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.fillMaxWidth().height(280.dp)) {
                // Drawn like in the Routes list: in the route color, or as a tracked path when chosen in Route display.
                val asTrack = settings.routeRow.trackColor
                RouteMap(
                    points = if (asTrack) preview.route.points.map { RoutePoint(it.latitude, it.longitude, 0) } else emptyList(),
                    style = settings.mapStyle,
                    followLatest = false,
                    modifier = Modifier.fillMaxSize(),
                    plannedRoute = if (asTrack) emptyList() else preview.route.points,
                    interactive = false,
                    // Refits the map when the route was edited.
                    fitRequest = preview.route.points.hashCode(),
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
            ShapeCard(preview, settings.units)
            DetailCard("Estimated time") {
                TimeEstimatesList(preview.shape.distanceMeters, timeEstimates, settings.units, onOpenTimeEstimates)
            }
            FollowedCard(followed, settings.units, onOpenActivity, onFindMatches)
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete route?") },
            text = { Text("Activities that followed this route are kept.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    // The preview closes itself once the route is gone.
                    scope.launch { viewModel.delete() }
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun DetailCard(title: String, content: @Composable () -> Unit) {
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
private fun DetailLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

/** Length, shape and extent of the route, and how it was entered in the planner. */
@Composable
private fun ShapeCard(preview: RoutePreview, units: UnitSystem) {
    val shape = preview.shape
    fun distance(meters: Double) = Formatters.distance(meters, units)
    DetailCard("Route") {
        StatRow(
            listOf(
                Stat("Distance", distance(shape.distanceMeters)),
                Stat("Shape", if (shape.isLoop) "Loop" else "One way"),
                Stat("Segments", shape.segments.sumOf { it.count }.toString()),
            ),
        )
        DetailLine("Start to end", distance(shape.startToEndMeters))
        DetailLine("Farthest from start", distance(shape.farthestFromStartMeters))
        DetailLine("Area", "${distance(shape.widthMeters)} × ${distance(shape.heightMeters)}")
        DetailLine("Points", shape.pointCount.toString())
        DetailLine("Last changed", formatDateTime(preview.entity.updatedAt))
        if (shape.segments.isNotEmpty()) {
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            Text("How it was made", style = MaterialTheme.typography.labelLarge)
            for (segment in shape.segments) {
                DetailLine(
                    "${segment.label} (${plural(segment.count, "segment", "segments")})",
                    distance(segment.distanceMeters),
                )
            }
        }
    }
}

/** Statistics over the activities that followed the route, and the most recent of them. */
@Composable
private fun FollowedCard(runs: List<RouteRun>, units: UnitSystem, onOpenActivity: (Long) -> Unit, onFindMatches: () -> Unit) {
    val stats = remember(runs) { RouteDetails.runStats(runs) }
    DetailCard("Followed") {
        if (stats == null) {
            Text(
                "Not followed yet. Pick this route when starting an activity to follow it.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = onFindMatches) { Text("Find matching activities") }
            return@DetailCard
        }
        StatRow(
            listOf(
                Stat("Times", stats.count.toString()),
                Stat("Fastest", Formatters.duration(stats.fastest.durationMs)),
                Stat("Average", Formatters.duration(stats.averageDurationMs)),
            ),
        )
        fun pace(run: RouteRun) = Formatters.paceOrSpeed(run.type, run.durationMs, run.distanceMeters, units)
        DetailLine("Fastest", "${pace(stats.fastest)} • ${formatDate(stats.fastest.startTime)}")
        DetailLine("Slowest", "${Formatters.duration(stats.slowest.durationMs)} • ${formatDate(stats.slowest.startTime)}")
        DetailLine("Total distance", Formatters.distance(stats.totalDistanceMeters, units))
        DetailLine("Total time", Formatters.totalDuration(stats.totalDurationMs))
        DetailLine("First followed", formatDate(stats.first.startTime))
        DetailLine("Last followed", formatDate(stats.last.startTime))
        HorizontalDivider(Modifier.padding(vertical = 4.dp))
        var showAll by rememberSaveable { mutableStateOf(false) }
        val shown = if (showAll) runs else runs.take(RECENT_RUNS)
        Text(if (showAll) "All activities" else "Recent activities", style = MaterialTheme.typography.labelLarge)
        for (run in shown) {
            Row(
                Modifier.fillMaxWidth().clickable { onOpenActivity(run.id) }.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(run.type.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column(Modifier.weight(1f)) {
                    Text(formatDateTime(run.startTime), style = MaterialTheme.typography.bodyMedium)
                    Text(
                        run.type.label,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        Formatters.duration(run.durationMs),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (run.id == stats.fastest.id) FontWeight.Bold else null,
                    )
                    Text(
                        pace(run),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Row {
            if (runs.size > RECENT_RUNS) {
                TextButton(onClick = { showAll = !showAll }) {
                    Text(if (showAll) "Show fewer" else "Show all ${runs.size}")
                }
            }
            TextButton(onClick = onFindMatches) { Text("Find more") }
        }
    }
}

private const val RECENT_RUNS = 5
