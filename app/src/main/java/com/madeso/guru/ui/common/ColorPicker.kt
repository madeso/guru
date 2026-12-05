package com.madeso.guru.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** A round colour sample, ringed more strongly when [selected]. */
@Composable
fun ColorSwatch(color: Color, modifier: Modifier = Modifier, selected: Boolean = false) {
    Box(
        modifier
            .size(28.dp)
            .background(color, CircleShape)
            .border(if (selected) 3.dp else 1.dp, MaterialTheme.colorScheme.onSurface, CircleShape),
    )
}

/**
 * Picks one of [palette] (ARGB ints). With [defaultColor] set, a first swatch stands for the default, which
 * [onPick] reports as null; [selected] is null while the default is chosen.
 */
@Composable
fun ColorDialog(
    title: String,
    palette: List<Int>,
    selected: Int?,
    onDismiss: () -> Unit,
    onPick: (Int?) -> Unit,
    defaultColor: Color? = null,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (defaultColor != null) {
                        ColorSwatch(defaultColor, Modifier.size(40.dp).clickable { onPick(null) }, selected = selected == null)
                    }
                    for (color in palette) {
                        ColorSwatch(Color(color), Modifier.size(40.dp).clickable { onPick(color) }, selected = color == selected)
                    }
                }
                if (defaultColor != null) {
                    Text(
                        "The first one is the default.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}
