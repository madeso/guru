package com.madeso.guru.ui.routes

import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import com.madeso.guru.data.settings.MapStyle
import com.madeso.guru.domain.LatLon
import com.madeso.guru.domain.RoutePoint
import com.madeso.guru.ui.map.MapShape
import com.madeso.guru.ui.map.RouteMap
import com.madeso.guru.ui.map.rememberRouteColor
import com.madeso.guru.ui.map.rememberTrackColor
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material3.Card
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.madeso.guru.domain.Formatters
import com.madeso.guru.domain.MatchDirection
import com.madeso.guru.domain.RouteMatching
import com.madeso.guru.domain.UnitSystem
import com.madeso.guru.ui.common.BackTopBar
import com.madeso.guru.ui.common.MenuAction
import com.madeso.guru.ui.common.formatDateTime
import com.madeso.guru.ui.common.icon
import com.madeso.guru.ui.common.plural
import kotlin.math.roundToInt

/** Activities whose tracks follow the route, with a filter on how closely, and a way to link them to it. */
@Composable
fun RouteMatchesScreen(
    onBack: () -> Unit,
    onOpenActivity: (Long) -> Unit,
    onOpenMap: (activityId: Long) -> Unit,
    viewModel: RouteMatchesViewModel = viewModel(factory = RouteMatchesViewModel.Factory),
) {
    val list by viewModel.list.collectAsStateWithLifecycle()
    val rows = list.rows
    val hiddenLinked = list.hiddenLinked
    val scan by viewModel.scan.collectAsStateWithLifecycle()
    val tolerance by viewModel.tolerance.collectAsStateWithLifecycle()
    val minScore by viewModel.minScore.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val routeName by viewModel.routeName.collectAsStateWithLifecycle()
    val routeLine by viewModel.routeLine.collectAsStateWithLifecycle()
    val showMaps = settings.matchMaps
    val onlyUnlinked = settings.matchOnlyUnlinked
    val tracks by viewModel.tracks.collectAsStateWithLifecycle()
    val unlinked = rows.filterNot { it.linkedHere }

    Scaffold(
        topBar = {
            BackTopBar(
                "Matching activities",
                onBack,
                menu = listOfNotNull(
                    MenuAction(
                        if (showMaps) "Hide maps" else "Show maps",
                        if (showMaps) Icons.Filled.VisibilityOff else Icons.Filled.Map,
                    ) { viewModel.setShowMaps(!showMaps) },
                    MenuAction("Only unlinked activities", Icons.Filled.LinkOff, checked = onlyUnlinked) {
                        viewModel.setOnlyUnlinked(!onlyUnlinked)
                    },
                    unlinked.takeIf { it.isNotEmpty() }?.let { list ->
                        MenuAction("Link all ${list.size} shown", Icons.Filled.Link) {
                            viewModel.link(list.map { it.activity.id })
                        }
                    },
                ),
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "filter") {
                FilterCard(
                    routeName = routeName,
                    onlyUnlinked = onlyUnlinked,
                    tolerance = tolerance,
                    minScore = minScore,
                    units = settings.units,
                    onTolerance = viewModel::setTolerance,
                    onMinScore = viewModel::setMinScore,
                )
            }
            item(key = "status") {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (!scan.done) {
                        LinearProgressIndicator(
                            progress = { if (scan.total == 0) 0f else scan.checked.toFloat() / scan.total },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Text(
                        buildList {
                            add(plural(rows.size, "match", "matches"))
                            add(
                                if (scan.done) {
                                    "checked ${plural(scan.total, "activity", "activities")}"
                                } else {
                                    "checking ${scan.checked} of ${scan.total}"
                                },
                            )
                            if (scan.withoutGps > 0) add("${scan.withoutGps} without GPS skipped")
                            if (hiddenLinked > 0) add("${plural(hiddenLinked, "linked match", "linked matches")} hidden")
                        }.joinToString(" • "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (scan.done && rows.isEmpty()) {
                item(key = "empty") {
                    Text(
                        "No activity matches this well. Lower the minimum match or allow a larger distance from the route.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 16.dp),
                    )
                }
            }
            items(rows, key = { it.activity.id }) { row ->
                val id = row.activity.id
                MatchRow(
                    row,
                    settings.units,
                    map = if (showMaps) {
                        {
                            // Loaded as rows scroll into view, so a long list doesn't read every track at once.
                            LaunchedEffect(id) { viewModel.loadTrack(id) }
                            MatchMapPreview(routeLine, tracks[id], settings.mapStyle, onOpenFullscreen = { onOpenMap(id) })
                        }
                    } else {
                        null
                    },
                    onOpen = { onOpenActivity(row.activity.id) },
                    onLink = { viewModel.link(listOf(row.activity.id)) },
                    onUnlink = { viewModel.unlink(row.activity.id) },
                )
            }
        }
    }
}

@Composable
private fun FilterCard(
    routeName: String,
    onlyUnlinked: Boolean,
    tolerance: Double,
    minScore: Double,
    units: UnitSystem,
    onTolerance: (Double) -> Unit,
    onMinScore: (Double) -> Unit,
) {
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                (if (onlyUnlinked) "Activities not linked to a route yet" else "Activities") +
                    " whose GPS track follows ${routeName.ifBlank { "this route" }}.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text("Distance from the route", style = MaterialTheme.typography.labelLarge)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                RouteMatching.TOLERANCES.forEachIndexed { index, option ->
                    SegmentedButton(
                        selected = option == tolerance,
                        onClick = { onTolerance(option) },
                        shape = SegmentedButtonDefaults.itemShape(index, RouteMatching.TOLERANCES.size),
                    ) { Text(RouteMatching.formatTolerance(option, units)) }
                }
            }
            // Dragging updates the label at once; the list is filtered when the finger lifts.
            var dragged by remember(minScore) { mutableFloatStateOf(minScore.toFloat()) }
            Text("Minimum match: ${percent(dragged.toDouble())}", style = MaterialTheme.typography.labelLarge)
            Slider(
                value = dragged,
                onValueChange = { dragged = (it * 20).roundToInt() / 20f },
                onValueChangeFinished = { onMinScore(dragged.toDouble()) },
                valueRange = 0.05f..1f,
                steps = 18,
            )
            Text(
                "Lower it, or allow a larger distance, to see more activities; raise it for only close matches. " +
                    "The match combines how much of the route the activity covered and how much of the activity was on the route, " +
                    "in either direction.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun percent(value: Double) = "${(value * 100).roundToInt()}%"

/** Which way an activity followed the route, when it isn't simply the route's own direction. */
internal fun directionLabel(direction: MatchDirection?): String? = when (direction) {
    MatchDirection.REVERSE -> "followed in reverse"
    MatchDirection.BOTH -> "followed both ways"
    MatchDirection.FORWARD, null -> null
}

@Composable
private fun MatchRow(
    row: RouteMatchRow,
    units: UnitSystem,
    map: (@Composable () -> Unit)?,
    onOpen: () -> Unit,
    onLink: () -> Unit,
    onUnlink: () -> Unit,
) {
    val activity = row.activity
    Card(Modifier.fillMaxWidth().clickable(onClickLabel = "Open activity", onClick = onOpen)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(activity.type.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column(Modifier.weight(1f)) {
                    Text(formatDateTime(activity.startTime), style = MaterialTheme.typography.titleSmall)
                    Text(
                        "${activity.type.label} • ${Formatters.distance(activity.distanceMeters, units)} • " +
                            Formatters.duration(activity.durationMs),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(percent(row.score), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("match", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            LinearProgressIndicator(progress = { row.score.toFloat() }, modifier = Modifier.fillMaxWidth())
            Text(
                listOfNotNull(
                    "Covers ${percent(row.coverage)} of the route",
                    "${percent(row.onRoute)} of the activity on the route",
                    directionLabel(row.direction),
                ).joinToString(" • "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            map?.invoke()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    when {
                        row.linkedHere -> "Linked to this route"
                        row.otherRoute != null -> "Linked to ${row.otherRoute}"
                        else -> "Not linked to a route"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f),
                )
                if (row.linkedHere) {
                    OutlinedButton(onClick = onUnlink) { Text("Unlink") }
                } else {
                    FilledTonalButton(onClick = onLink) {
                        Text(if (row.otherRoute != null) "Link here instead" else "Link to route")
                    }
                }
            }
        }
    }
}

/** The route and the activity's [track] on a small map; tapping it, or its corner button, opens it full screen. */
@Composable
private fun MatchMapPreview(route: List<LatLon>, track: List<RoutePoint>?, style: MapStyle, onOpenFullscreen: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.fillMaxWidth().height(220.dp)) {
            if (track == null) {
                Box(Modifier.matchParentSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            } else {
                MatchMap(route, track, style, Modifier.matchParentSize(), interactive = false)
                // Covers the map so drags scroll the list and a tap opens the fullscreen map.
                Box(Modifier.matchParentSize().clip(MapShape).clickable(onClickLabel = "Open map full screen", onClick = onOpenFullscreen))
                // Clickable itself: a plain Surface would block the overlay, letting the tap through to the card.
                Surface(
                    onClick = onOpenFullscreen,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                    modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
                ) {
                    Icon(Icons.Filled.OpenInFull, contentDescription = "Open map full screen", modifier = Modifier.padding(8.dp).size(20.dp))
                }
            }
        }
        MatchMapLegend(style)
    }
}

/** The route drawn under the activity's track. */
@Composable
internal fun MatchMap(
    route: List<LatLon>,
    track: List<RoutePoint>,
    style: MapStyle,
    modifier: Modifier,
    interactive: Boolean = true,
    edgeToEdge: Boolean = false,
    fitRequest: Int = 0,
    overlayPadding: PaddingValues = PaddingValues(),
) {
    RouteMap(
        points = track,
        style = style,
        followLatest = false,
        modifier = modifier,
        plannedRoute = route,
        interactive = interactive,
        edgeToEdge = edgeToEdge,
        emptyText = "This activity has no GPS points",
        fitRequest = fitRequest + track.size + route.size,
        overlayPadding = overlayPadding,
    )
}

/** Which line is which on a match map. */
@Composable
internal fun MatchMapLegend(style: MapStyle, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        LegendItem(rememberRouteColor(), "Route")
        LegendItem(rememberTrackColor(style), "Activity")
    }
}

@Composable
private fun LegendItem(color: Color, label: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(width = 16.dp, height = 4.dp).background(color, RoundedCornerShape(2.dp)))
        Text(label, style = MaterialTheme.typography.bodySmall)
    }
}
