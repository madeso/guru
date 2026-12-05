package com.madeso.guru.ui.map

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.madeso.guru.domain.EditTool
import com.madeso.guru.domain.MapLineColors
import com.madeso.guru.domain.PointColor
import com.madeso.guru.domain.PointEditSettings
import com.madeso.guru.ui.common.ColorSwatch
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

/**
 * The editing tools in two rows of labelled buttons that fit without scrolling, the selected one highlighted,
 * with a button for the line and point options last.
 */
@Composable
fun EditToolbar(tools: List<EditTool>, selected: EditTool, onSelect: (EditTool) -> Unit, onOptions: () -> Unit, modifier: Modifier = Modifier) {
    // The tools, then the options button, split evenly over two rows.
    val count = tools.size + 1
    val perRow = (count + 1) / 2
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        for (start in 0 until count step perRow) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (i in start until start + perRow) {
                    val tool = tools.getOrNull(i)
                    when {
                        tool != null -> ToolButton(tool.label, tool.icon, tool == selected, Modifier.weight(1f)) { onSelect(tool) }
                        i == tools.size -> ToolButton("Options", Icons.Filled.Tune, false, Modifier.weight(1f), onOptions)
                        else -> Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolButton(label: String, icon: ImageVector, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.small,
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
        contentColor = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
        modifier = modifier.semantics { this.selected = selected },
    ) {
        Column(Modifier.padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, contentDescription = null, Modifier.size(20.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** "Move: drag a point to move it.", shown on the map for the selected tool. */
val EditTool.labelAndHint: String get() = "$label: ${hint.replaceFirstChar { it.lowercase() }}"

/**
 * Line color, point size and color, and the reach of proportional moves; changes apply right away.
 * [defaultLineColor] is the map's own line color, used while no editing line color is chosen.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditOptionsSheet(
    settings: PointEditSettings,
    defaultLineColor: Color,
    onChange: (PointEditSettings) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).navigationBarsPadding().padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text("Line and point options", style = MaterialTheme.typography.titleLarge)
            Text(
                if (settings.lineColor == null) "Line color: same as on other maps" else "Line color",
                style = MaterialTheme.typography.bodyMedium,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ColorSwatch(
                    defaultLineColor,
                    Modifier.size(30.dp).clickable(onClickLabel = "Same as on other maps") { onChange(settings.copy(lineColor = null)) },
                    selected = settings.lineColor == null,
                )
                for (color in MapLineColors.PALETTE) {
                    ColorSwatch(
                        Color(color),
                        Modifier.size(30.dp).clickable { onChange(settings.copy(lineColor = color)) },
                        selected = color == settings.lineColor,
                    )
                }
            }
            Text("Point size: ${settings.pointSizeDp.roundToInt()}", style = MaterialTheme.typography.bodyMedium)
            Slider(
                value = settings.pointSizeDp,
                onValueChange = { onChange(settings.copy(pointSizeDp = it)) },
                valueRange = PointEditSettings.MIN_POINT_SIZE..PointEditSettings.MAX_POINT_SIZE,
            )
            Text("Point color", style = MaterialTheme.typography.bodyMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (color in PointColor.entries) {
                    val selected = color == settings.pointColor
                    Box(
                        Modifier
                            .size(30.dp)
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
