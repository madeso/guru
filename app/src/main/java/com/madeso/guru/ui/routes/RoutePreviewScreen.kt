package com.madeso.guru.ui.routes

import android.widget.Toast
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
import kotlinx.coroutines.launch

/** Read-only view of a planned route; editing opens the planner from the menu. */
@Composable
fun RoutePreviewScreen(
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onOpenActivity: (Long) -> Unit,
    viewModel: RoutePreviewViewModel = viewModel(factory = RoutePreviewViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val followed by viewModel.followed.collectAsStateWithLifecycle()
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
            Modifier.padding(padding).fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ElevatedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(vertical = 12.dp)) {
                    StatRow(
                        listOf(
                            Stat("Distance", Formatters.distance(preview.route.distanceMeters, settings.units)),
                            Stat("Segments", preview.segmentCount.toString()),
                        ),
                    )
                }
            }
            val last = followed.firstOrNull()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (last == null) {
                        "Not followed yet"
                    } else {
                        "Followed ${plural(followed.size, "time", "times")} • last ${formatDateTime(last.startTime)}"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                if (last != null) TextButton(onClick = { onOpenActivity(last.id) }) { Text("Open last") }
            }
            Text(
                "Last changed ${formatDateTime(preview.entity.updatedAt)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            RouteMap(
                points = emptyList(),
                style = settings.mapStyle,
                followLatest = false,
                modifier = Modifier.fillMaxWidth().weight(1f),
                plannedRoute = preview.route.points,
                // Refits the map when the route was edited.
                fitRequest = preview.route.points.hashCode(),
            )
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
