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
import androidx.compose.material.icons.filled.Edit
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
import androidx.compose.ui.graphics.Color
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
import com.madeso.guru.ui.map.labelAndHint
import com.madeso.guru.ui.map.rememberRouteColor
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
    var editName by rememberSaveable { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) { viewModel.messages.collect { snackbarHostState.showSnackbar(it) } }

    BackHandler(enabled = state.dirty) { confirmDiscard = true }
    val back = { if (state.dirty) confirmDiscard = true else onBack() }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            BackTopBar(
                state.name.ifBlank { if (viewModel.isNew) "Plan route" else "Edit route" },
                back,
                menu = buildList {
                    add(MenuAction("Name", Icons.Filled.Edit) { editName = true })
                    // How new points and strokes are joined; the choice is checked.
                    for (routing in Routing.entries) {
                        add(MenuAction(routing.menuLabel(), routing.icon(), checked = routing == state.routing) { viewModel.setRouting(routing) })
                    }
                    add(MenuAction("Clear route", Icons.Filled.ClearAll, enabled = state.points.isNotEmpty(), destructive = true, onClick = viewModel::clear))
                    if (!viewModel.isNew) add(MenuAction("Delete route", Icons.Filled.Delete, destructive = true) { confirmDelete = true })
                },
                actions = {
                    IconButton(onClick = viewModel::undo, enabled = state.canUndo) {
                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo")
                    }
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
            Box(Modifier.fillMaxWidth().weight(1f)) {
                val context = LocalContext.current
                val routeColor = rememberRouteColor()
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
                    lineColor = settings.pointEdit.lineColor?.let(::Color) ?: routeColor,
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
                            else -> tool.labelAndHint
                        },
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
            EditToolbar(EditTool.entries, tool, onSelect = { tool = it }, onOptions = { showOptions = true })
            Text(
                plannerNote(tool, state.routing, settings.routingServerUrl),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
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
    if (editName) {
        var name by rememberSaveable { mutableStateOf(state.name) }
        AlertDialog(
            onDismissRequest = { editName = false },
            title = { Text("Route name") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    placeholder = { Text("Route") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (name != state.name) viewModel.setName(name)
                    editName = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { editName = false }) { Text("Cancel") } },
        )
    }
    if (showOptions) {
        EditOptionsSheet(settings.pointEdit, defaultLineColor = rememberRouteColor(), onChange = viewModel::setPointEdit, onDismiss = { showOptions = false })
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

/**
 * The note under the tools: how new points are joined (routing sends coordinates to the server, so it says
 * where), and that editing points turns the route into one hand-edited piece.
 */
private fun plannerNote(tool: EditTool, routing: Routing, serverUrl: String): String {
    val joining = if (routing == Routing.NONE) {
        "New points and strokes become straight lines."
    } else {
        "New points and strokes follow ${routing.label.lowercase()} paths; their coordinates are sent to " +
            "${ServerUrls.host(serverUrl) ?: serverUrl}."
    }
    val editing = tool in listOf(EditTool.MOVE, EditTool.PROPORTIONAL, EditTool.INSERT, EditTool.DELETE)
    return if (editing) "$joining Editing points makes the route one hand-edited piece; undo goes back." else joining
}

private fun Routing.menuLabel(): String = when (this) {
    Routing.NONE -> "Straight lines"
    Routing.FOOT -> "Follow foot paths"
    Routing.BIKE -> "Follow bike paths"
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
