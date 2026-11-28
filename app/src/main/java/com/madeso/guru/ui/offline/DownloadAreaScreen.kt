package com.madeso.guru.ui.offline

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.madeso.guru.domain.GeoBox
import com.madeso.guru.domain.OfflineMaps
import com.madeso.guru.location.lastKnownLocation
import com.madeso.guru.ui.common.BackTopBar
import com.madeso.guru.ui.map.AttributedMap
import com.madeso.guru.ui.map.rememberMapView
import kotlinx.coroutines.launch
import org.osmdroid.events.DelayedMapListener
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.util.GeoPoint
import kotlin.math.roundToInt

/** Frame an area on the map, pick how detailed it should be, and download it for offline use. */
@Composable
fun DownloadAreaScreen(
    onDone: () -> Unit,
    viewModel: OfflineMapsViewModel = viewModel(factory = OfflineMapsViewModel.Factory),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val areas by viewModel.areas.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by rememberSaveable { mutableStateOf("") }
    var maxZoom by rememberSaveable { mutableFloatStateOf(OfflineMaps.DEFAULT_MAX_ZOOM.toFloat()) }
    var box by remember { mutableStateOf<GeoBox?>(null) }
    var starting by remember { mutableStateOf(false) }

    val mapView = rememberMapView()
    DisposableEffect(mapView) {
        // Start where the user is, at a city-sized view.
        context.lastKnownLocation()?.let {
            mapView.controller.setZoom(START_ZOOM)
            mapView.controller.setCenter(GeoPoint(it.latitude, it.longitude))
        }
        fun read() {
            val b = mapView.boundingBox
            box = GeoBox(b.latNorth, b.latSouth, b.lonEast, b.lonWest)
        }
        val listener = DelayedMapListener(
            object : MapListener {
                override fun onScroll(event: ScrollEvent?): Boolean = true.also { read() }
                override fun onZoom(event: ZoomEvent?): Boolean = true.also { read() }
            },
            MAP_LISTENER_DELAY_MS,
        )
        mapView.addMapListener(listener)
        mapView.addOnFirstLayoutListener { _, _, _, _, _ -> read() }
        onDispose { mapView.removeMapListener(listener) }
    }

    val zoom = maxZoom.roundToInt()
    val tiles = box?.let { OfflineMaps.countTiles(it, 0, zoom) }
    val tooLarge = tiles != null && tiles > OfflineMaps.MAX_TILES

    Scaffold(topBar = { BackTopBar("Download an area", onDone) }) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                AttributedMap(mapView, Modifier.fillMaxSize()) { it.invalidate() }
            }
            ElevatedCard(Modifier.fillMaxWidth().padding(16.dp)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Move and zoom the map to frame the area. Tiles come from ${settings.tileProvider.name}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Name") },
                        placeholder = { Text("Area ${(areas?.size ?: 0) + 1}") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text("Detail up to zoom $zoom: ${zoomHint(zoom)}", style = MaterialTheme.typography.bodyMedium)
                    Slider(
                        value = maxZoom,
                        onValueChange = { maxZoom = it },
                        valueRange = 10f..OfflineMaps.MAX_ZOOM.toFloat(),
                        steps = OfflineMaps.MAX_ZOOM - 10 - 1,
                    )
                    Text(
                        when {
                            tiles == null -> "Measuring the area…"
                            tooLarge -> "$tiles tiles is too many (at most ${OfflineMaps.MAX_TILES}). Zoom in or lower the detail."
                            else -> "About $tiles tiles, roughly ${OfflineMaps.formatBytes(tiles * OfflineMaps.AVERAGE_TILE_BYTES)}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (tooLarge) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(
                        onClick = {
                            val area = box ?: return@Button
                            starting = true
                            scope.launch {
                                val error = viewModel.download(name.trim().ifEmpty { "Area ${(areas?.size ?: 0) + 1}" }, area, zoom)
                                starting = false
                                Toast.makeText(context, error ?: "Downloading in the background", Toast.LENGTH_SHORT).show()
                                if (error == null) onDone()
                            }
                        },
                        enabled = tiles != null && !tooLarge && !starting,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Download") }
                }
            }
        }
    }
}

private fun zoomHint(zoom: Int): String = when {
    zoom <= 11 -> "towns and main roads"
    zoom <= 13 -> "roads and villages"
    zoom <= 15 -> "streets and trails"
    else -> "paths and buildings"
}

private const val START_ZOOM = 12.0
private const val MAP_LISTENER_DELAY_MS = 300L
