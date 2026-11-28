package com.madeso.guru.ui.map

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Gesture
import androidx.compose.material.icons.filled.LinearScale
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Waves
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.madeso.guru.domain.EditTool
import com.madeso.guru.domain.PointColor
import com.madeso.guru.domain.PointEditSettings
import kotlin.math.roundToInt

val EditTool.icon: ImageVector
    get() = when (this) {
        EditTool.PAN -> Icons.Filled.PanTool
        EditTool.ADD -> Icons.Filled.AddLocationAlt
        EditTool.DRAW -> Icons.Filled.Gesture
        EditTool.MOVE -> Icons.Filled.OpenWith
        EditTool.PROPORTIONAL -> Icons.Filled.Waves
        EditTool.INSERT -> Icons.Filled.LinearScale
        EditTool.DELETE -> Icons.Filled.Delete
    }

/** A short hint of what touching the map does with [this] tool. */
val EditTool.hint: String
    get() = when (this) {
        EditTool.PAN -> "Move and zoom the map."
        EditTool.ADD -> "Tap to add a point at the end."
        EditTool.DRAW -> "Draw with one finger; two fingers move the map."
        EditTool.MOVE -> "Drag a point to move it."
        EditTool.PROPORTIONAL -> "Drag a point; nearby points along the line follow, less the further away."
        EditTool.INSERT -> "Tap the line to add a point between two others."
        EditTool.DELETE -> "Tap a point to delete it."
    }

/** The editing tools as chips, with a button for the point and influence options. */
@Composable
fun EditToolbar(tools: List<EditTool>, selected: EditTool, onSelect: (EditTool) -> Unit, onOptions: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (tool in tools) {
                FilterChip(
                    selected = tool == selected,
                    onClick = { onSelect(tool) },
                    label = { Text(tool.label) },
                    leadingIcon = { Icon(tool.icon, contentDescription = null, Modifier.size(18.dp)) },
                )
            }
        }
        IconButton(onClick = onOptions) { Icon(Icons.Filled.Tune, contentDescription = "Point options") }
    }
}

/** Point size and color, and the reach of proportional moves; changes apply right away. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditOptionsSheet(settings: PointEditSettings, onChange: (PointEditSettings) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).navigationBarsPadding().padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Point options", style = MaterialTheme.typography.titleLarge)
            Text("Point size: ${settings.pointSizeDp.roundToInt()}", style = MaterialTheme.typography.bodyMedium)
            Slider(
                value = settings.pointSizeDp,
                onValueChange = { onChange(settings.copy(pointSizeDp = it)) },
                valueRange = PointEditSettings.MIN_POINT_SIZE..PointEditSettings.MAX_POINT_SIZE,
            )
            Text("Point color", style = MaterialTheme.typography.bodyMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for (color in PointColor.entries) {
                    val selected = color == settings.pointColor
                    Box(
                        Modifier
                            .size(36.dp)
                            .background(Color(color.argb), CircleShape)
                            .border(if (selected) 3.dp else 1.dp, if (selected) MaterialTheme.colorScheme.onSurface else Color.White, CircleShape)
                            .clickable(onClickLabel = color.label) { onChange(settings.copy(pointColor = color)) },
                    )
                }
            }
            Text("Proportional reach: ${settings.influenceMeters.roundToInt()} m along the line", style = MaterialTheme.typography.bodyMedium)
            // A square-root scale gives fine control for short reaches.
            Slider(
                value = kotlin.math.sqrt(settings.influenceMeters).toFloat(),
                onValueChange = { onChange(settings.copy(influenceMeters = (it * it).toDouble())) },
                valueRange = kotlin.math.sqrt(PointEditSettings.MIN_INFLUENCE).toFloat()..kotlin.math.sqrt(PointEditSettings.MAX_INFLUENCE).toFloat(),
            )
            Text(
                "With the proportional tool, points this far along the line from the dragged one follow it, fading " +
                    "smoothly to not moving at all.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
