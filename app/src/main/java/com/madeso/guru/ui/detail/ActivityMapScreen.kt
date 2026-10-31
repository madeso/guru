package com.madeso.guru.ui.detail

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
import com.madeso.guru.ui.map.RouteMap

/** An activity's route on a fullscreen map that can be panned and zoomed freely. */
@Composable
fun ActivityMapScreen(
    onBack: () -> Unit,
    viewModel: DetailViewModel = viewModel(factory = DetailViewModel.Factory),
) {
    val points by viewModel.points.collectAsStateWithLifecycle()
    val followedRoute by viewModel.followedRoute.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    var fitRequest by rememberSaveable { mutableIntStateOf(0) }

    Box(Modifier.fillMaxSize()) {
        RouteMap(
            points = points,
            style = settings.mapStyle,
            followLatest = false,
            modifier = Modifier.fillMaxSize(),
            plannedRoute = followedRoute?.points.orEmpty(),
            edgeToEdge = true,
            fitRequest = fitRequest,
        )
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
