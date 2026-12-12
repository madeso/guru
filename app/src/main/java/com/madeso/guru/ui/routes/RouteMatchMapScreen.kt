package com.madeso.guru.ui.routes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ZoomOutMap
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.madeso.guru.data.settings.MapStyle
import com.madeso.guru.domain.Formatters
import com.madeso.guru.ui.common.formatDateTime
import kotlin.math.roundToInt

/**
 * One matching activity's track over the route on a fullscreen map that can be panned and zoomed, with the match
 * and a link button in a card at the bottom. Shares the match list's [viewModel], so nothing is scanned again.
 */
@Composable
fun RouteMatchMapScreen(activityId: Long, onBack: () -> Unit, onOpenActivity: (Long) -> Unit, viewModel: RouteMatchesViewModel) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val routeLine by viewModel.routeLine.collectAsStateWithLifecycle()
    val tracks by viewModel.tracks.collectAsStateWithLifecycle()
    val rows = viewModel.list.collectAsStateWithLifecycle().value.rows
    var fitRequest by rememberSaveable { mutableIntStateOf(0) }
    // The height of the controls at the bottom, so the map keeps the tile attribution above them.
    var overlayHeight by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    LaunchedEffect(activityId) { viewModel.loadTrack(activityId) }
    val track = tracks[activityId]
    // Filtered out by a later change of the filter, or not scanned yet: the map still shows, without the card.
    val row = rows.firstOrNull { it.activity.id == activityId }

    Box(Modifier.fillMaxSize()) {
        if (track == null) {
            CircularProgressIndicator(Modifier.align(Alignment.Center))
        } else {
            MatchMap(
                routeLine,
                track,
                settings.mapStyle,
                Modifier.fillMaxSize(),
                edgeToEdge = true,
                fitRequest = fitRequest,
                overlayPadding = PaddingValues(bottom = with(density) { overlayHeight.toDp() }),
            )
        }
        SmallFloatingActionButton(
            onClick = onBack,
            modifier = Modifier.align(Alignment.TopStart).systemBarsPadding().padding(12.dp),
        ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
        }
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().systemBarsPadding().padding(12.dp)
                .onSizeChanged { overlayHeight = it.height },
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // The offline drawing always shows everything, so only the tile map needs refitting.
            if (settings.mapStyle == MapStyle.OSM) {
                SmallFloatingActionButton(onClick = { fitRequest++ }) {
                    Icon(Icons.Filled.ZoomOutMap, contentDescription = "Fit route and activity")
                }
            }
            ElevatedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (row != null) {
                        val activity = row.activity
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(formatDateTime(activity.startTime), style = MaterialTheme.typography.titleSmall)
                                Text(
                                    listOfNotNull(
                                        activity.type.label,
                                        Formatters.distance(activity.distanceMeters, settings.units),
                                        Formatters.duration(activity.durationMs),
                                        directionLabel(row.direction),
                                    ).joinToString(" • "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text("${(row.score * 100).roundToInt()}%", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        }
                    }
                    MatchMapLegend(settings.mapStyle)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { onOpenActivity(activityId) }) { Text("Open activity") }
                        Box(Modifier.weight(1f))
                        if (row != null) {
                            if (row.linkedHere) {
                                OutlinedButton(onClick = { viewModel.unlink(activityId) }) { Text("Unlink") }
                            } else {
                                FilledTonalButton(onClick = { viewModel.link(listOf(activityId)) }) {
                                    Text(if (row.otherRoute != null) "Link here instead" else "Link to route")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
