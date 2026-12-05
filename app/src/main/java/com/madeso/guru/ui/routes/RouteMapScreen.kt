package com.madeso.guru.ui.routes

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ZoomOutMap
import androidx.compose.material3.Icon
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.madeso.guru.data.settings.MapStyle
import com.madeso.guru.domain.RoutePoint
import com.madeso.guru.ui.map.RouteMap

/** A planned route on a fullscreen map that can be panned and zoomed freely. */
@Composable
fun RouteMapScreen(
    onBack: () -> Unit,
    viewModel: RoutePreviewViewModel = viewModel(factory = RoutePreviewViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val route = (state as? RoutePreviewViewModel.State.Loaded)?.preview?.route
    var fitRequest by rememberSaveable { mutableIntStateOf(0) }

    LaunchedEffect(state) {
        if (state == RoutePreviewViewModel.State.Missing) onBack()
    }

    Box(Modifier.fillMaxSize()) {
        if (route != null) {
            // Drawn like in the Routes list: in the route color, or as a tracked path when chosen in Route display.
            val asTrack = settings.routeRow.trackColor
            RouteMap(
                points = if (asTrack) route.points.map { RoutePoint(it.latitude, it.longitude, 0) } else emptyList(),
                style = settings.mapStyle,
                followLatest = false,
                modifier = Modifier.fillMaxSize(),
                plannedRoute = if (asTrack) emptyList() else route.points,
                edgeToEdge = true,
                fitRequest = fitRequest + route.points.hashCode(),
            )
        }
        SmallFloatingActionButton(
            onClick = onBack,
            modifier = Modifier.align(Alignment.TopStart).systemBarsPadding().padding(12.dp),
        ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
        }
        // The offline drawing always shows the whole route, so only the tile map needs refitting.
        if (settings.mapStyle == MapStyle.OSM) {
            SmallFloatingActionButton(
                onClick = { fitRequest++ },
                // Sits above the attribution in the bottom corner.
                modifier = Modifier.align(Alignment.BottomEnd).systemBarsPadding().padding(end = 12.dp, bottom = 36.dp),
            ) {
                Icon(Icons.Filled.ZoomOutMap, contentDescription = "Fit route")
            }
        }
    }
}
