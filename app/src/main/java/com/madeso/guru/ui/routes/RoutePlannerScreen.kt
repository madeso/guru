package com.madeso.guru.ui.routes

import android.content.Context
import android.location.LocationManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsBike
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.madeso.guru.domain.EditTool
import com.madeso.guru.domain.Formatters
import com.madeso.guru.domain.LatLon
import com.madeso.guru.domain.Routing
import com.madeso.guru.location.hasLocationPermission
import com.madeso.guru.ui.common.BackTopBar
import com.madeso.guru.domain.ServerUrls
import com.madeso.guru.ui.map.EditCallbacks
import com.madeso.guru.ui.map.EditOptionsSheet
import com.madeso.guru.ui.map.EditToolbar
import com.madeso.guru.ui.map.RoutePlannerMap
import com.madeso.guru.ui.map.hint
import kotlinx.coroutines.launch
import com.madeso.guru.ui.common.MenuAction

@Composable
fun RoutePlannerScreen(
    onBack: () -> Unit,
    viewModel: RoutePlannerViewModel = viewModel(factory = RoutePlannerViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var tool by rememberSaveable { mutableStateOf(EditTool.ADD) }
    var showOptions by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) { viewModel.messages.collect { snackbarHostState.showSnackbar(it) } }

    BackHandler(enabled = state.dirty) { confirmDiscard = true }
    val back = { if (state.dirty) confirmDiscard = true else onBack() }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            BackTopBar(
                if (viewModel.isNew) "Plan route" else "Edit route",
                back,
                menu = if (viewModel.isNew) {
                    emptyList()
                } else {
                    listOf(MenuAction("Delete route", Icons.Filled.Delete, destructive = true) { confirmDelete = true })
                },
            )
        },
    ) { padding ->
        if (state.loading) {
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }
        Column(
            Modifier.padding(padding).fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = state.name,
                onValueChange = viewModel::setName,
                label = { Text("Name") },
                placeholder = { Text("Route") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
            Box(Modifier.fillMaxWidth().weight(1f)) {
                val context = LocalContext.current
                val initialCenter = remember { context.lastKnownLatLon() }
                RoutePlannerMap(
                    points = state.points,
                    tool = tool,
                    initialCenter = initialCenter,
                    callbacks = EditCallbacks(
                        onTap = viewModel::addTap,
                        onStroke = viewModel::addStroke,
                        onDragStart = { viewModel.startPointDrag() },
                        onDrag = { index, position -> viewModel.dragPoint(index, position, tool == EditTool.PROPORTIONAL) },
                        onDragEnd = viewModel::endPointDrag,
                        onInsert = viewModel::insertPoint,
                        onDelete = viewModel::deletePoint,
                    ),
                    style = settings.pointEdit,
                    modifier = Modifier.fillMaxSize(),
                )
                if (state.isRouting) {
                    LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.BottomCenter))
                }
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                    modifier = Modifier.align(Alignment.TopCenter).padding(8.dp),
                ) {
                    Text(
                        when {
                            state.isRouting -> "Finding paths…"
                            tool == EditTool.ADD && state.points.isEmpty() -> "Tap the map to add the start point"
                            else -> tool.hint
                        },
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
            EditToolbar(EditTool.entries, tool, onSelect = { tool = it }, onOptions = { showOptions = true })
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Editing points makes the route one hand-edited piece; undo goes back.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = viewModel::undo, enabled = state.canUndo) {
                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo")
                }
                IconButton(onClick = viewModel::clear, enabled = state.points.isNotEmpty()) {
                    Icon(Icons.Filled.ClearAll, contentDescription = "Clear route")
                }
            }
            RoutingSelector(state.routing, settings.routingServerUrl, viewModel::setRouting)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    Formatters.distance(state.distanceMeters, settings.units),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
                Button(
                    onClick = {
                        scope.launch {
                            viewModel.save()
                            onBack()
                        }
                    },
                    enabled = state.canSave,
                ) { Text("Save") }
            }
        }
    }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("Discard changes?") },
            text = { Text("Your changes to this route have not been saved.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDiscard = false
                    onBack()
                }) { Text("Discard") }
            },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("Keep editing") } },
        )
    }
    if (showOptions) {
        EditOptionsSheet(settings.pointEdit, onChange = viewModel::setPointEdit, onDismiss = { showOptions = false })
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete route?") },
            text = { Text("Activities that followed this route are kept.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch {
                        viewModel.delete()
                        onBack()
                    }
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun RoutingSelector(selected: Routing, serverUrl: String, onSelect: (Routing) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            Routing.entries.forEachIndexed { index, routing ->
                SegmentedButton(
                    selected = routing == selected,
                    onClick = { onSelect(routing) },
                    shape = SegmentedButtonDefaults.itemShape(index, Routing.entries.size),
                    icon = { Icon(routing.icon(), contentDescription = null, Modifier.size(18.dp)) },
                ) { Text(routing.label) }
            }
        }
        Text(
            if (selected == Routing.NONE) {
                "New points and strokes become straight lines."
            } else {
                "New points and strokes follow ${selected.label.lowercase()} paths. Their coordinates are sent to ${ServerUrls.host(serverUrl) ?: serverUrl}."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun Routing.icon(): ImageVector = when (this) {
    Routing.NONE -> Icons.Filled.Timeline
    Routing.FOOT -> Icons.AutoMirrored.Filled.DirectionsWalk
    Routing.BIKE -> Icons.AutoMirrored.Filled.DirectionsBike
}

/** Last cached fix from any provider, used to center an empty planner without waiting for GPS. */
private fun Context.lastKnownLatLon(): LatLon? {
    if (!hasLocationPermission()) return null
    val manager = getSystemService(LocationManager::class.java) ?: return null
    return try {
        manager.getProviders(true)
            .mapNotNull { manager.getLastKnownLocation(it) }
            .maxByOrNull { it.time }
            ?.let { LatLon(it.latitude, it.longitude) }
    } catch (_: SecurityException) {
        null
    }
}
