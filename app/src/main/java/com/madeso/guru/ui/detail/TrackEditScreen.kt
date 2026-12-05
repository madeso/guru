package com.madeso.guru.ui.detail

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.madeso.guru.domain.EditTool
import com.madeso.guru.domain.Formatters
import com.madeso.guru.ui.common.BackTopBar
import com.madeso.guru.ui.map.rememberTrackColor
import com.madeso.guru.ui.map.EditCallbacks
import com.madeso.guru.ui.map.EditOptionsSheet
import com.madeso.guru.ui.map.EditToolbar
import com.madeso.guru.ui.map.RoutePlannerMap
import com.madeso.guru.data.settings.MapStyle
import com.madeso.guru.ui.map.labelAndHint
import kotlinx.coroutines.launch

/** Tools for a recorded track; drawing freehand only makes sense for planned routes. */
private val TRACK_TOOLS = EditTool.entries - EditTool.DRAW

/** Edit the GPS points of a recorded activity; nothing changes until Save. */
@Composable
fun TrackEditScreen(
    onDone: () -> Unit,
    viewModel: TrackEditViewModel = viewModel(factory = TrackEditViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tool by rememberSaveable { mutableStateOf(EditTool.MOVE) }
    var showOptions by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    BackHandler(enabled = state.dirty) { confirmDiscard = true }
    val back = { if (state.dirty) confirmDiscard = true else onDone() }

    Scaffold(
        topBar = {
            BackTopBar("Edit GPS points", back) {
                TextButton(
                    onClick = {
                        saving = true
                        scope.launch {
                            viewModel.save()
                            Toast.makeText(context, "GPS points saved", Toast.LENGTH_SHORT).show()
                            onDone()
                        }
                    },
                    enabled = state.dirty && !saving,
                ) { Text("Save") }
            }
        },
    ) { padding ->
        if (state.loading) {
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        Column(Modifier.padding(padding).fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.fillMaxWidth().weight(1f)) {
                RoutePlannerMap(
                    points = state.line,
                    tool = tool,
                    initialCenter = state.line.firstOrNull(),
                    callbacks = EditCallbacks(
                        onTap = viewModel::append,
                        onDragStart = { viewModel.startDrag() },
                        onDrag = { index, position -> viewModel.drag(index, position, tool == EditTool.PROPORTIONAL) },
                        onDragEnd = viewModel::endDrag,
                        onInsert = viewModel::insert,
                        onDelete = viewModel::delete,
                    ),
                    style = settings.pointEdit,
                    lineColor = settings.pointEdit.lineColor?.let(::Color) ?: rememberTrackColor(MapStyle.OSM),
                    modifier = Modifier.fillMaxSize(),
                )
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                    modifier = Modifier.align(Alignment.TopCenter).padding(8.dp),
                ) {
                    Text(tool.labelAndHint, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                }
            }
            EditToolbar(TRACK_TOOLS, tool, onSelect = { tool = it }, onOptions = { showOptions = true })
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "${state.points.size} points • path ${Formatters.distance(state.originalPathMeters, settings.units)}" +
                            if (state.dirty) " → ${Formatters.distance(state.pathMeters, settings.units)}" else "",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        "Moved points keep their time; added points are timed between their neighbours. The " +
                            "activity's distance changes with the path.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = viewModel::undo, enabled = state.canUndo) {
                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo")
                }
            }
        }
    }

    if (showOptions) {
        EditOptionsSheet(settings.pointEdit, defaultLineColor = rememberTrackColor(MapStyle.OSM), onChange = viewModel::setPointEdit, onDismiss = { showOptions = false })
    }
    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("Discard changes?") },
            text = { Text("The edits to the GPS points haven't been saved.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDiscard = false
                    onDone()
                }) { Text("Discard") }
            },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("Keep editing") } },
        )
    }
}
