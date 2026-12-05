package com.madeso.guru.ui.common

import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.tooling.preview.Preview
import com.madeso.guru.ui.theme.GuruTheme

/** An entry in a top bar's menu, shown with its icon and label. */
data class MenuAction(
    val label: String,
    val icon: ImageVector,
    val enabled: Boolean = true,
    /** Drawn in the error color, for deleting and clearing. */
    val destructive: Boolean = false,
    /** Marks the current choice of a group of entries with a check mark. */
    val checked: Boolean = false,
    val onClick: () -> Unit,
)

/** Hamburger button that opens a menu of [actions]; draws nothing when there are none. */
@Composable
fun TopBarMenu(actions: List<MenuAction>) {
    if (actions.isEmpty()) return
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) { Icon(Icons.Filled.Menu, contentDescription = "Menu") }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            for (action in actions) {
                val colors = if (action.destructive) {
                    MenuDefaults.itemColors(
                        textColor = MaterialTheme.colorScheme.error,
                        leadingIconColor = MaterialTheme.colorScheme.error,
                    )
                } else {
                    MenuDefaults.itemColors()
                }
                DropdownMenuItem(
                    text = { Text(action.label) },
                    leadingIcon = { Icon(action.icon, contentDescription = null) },
                    trailingIcon = if (action.checked) {
                        { Icon(Icons.Filled.Check, contentDescription = "Selected") }
                    } else {
                        null
                    },
                    enabled = action.enabled,
                    colors = colors,
                    onClick = {
                        expanded = false
                        action.onClick()
                    },
                )
            }
        }
    }
}

@Preview
@Composable
private fun TopBarMenuPreview() {
    GuruTheme {
        Surface {
            TopBarMenu(
                listOf(
                    MenuAction("Export GPX", Icons.Filled.FileDownload) {},
                    MenuAction("Delete", Icons.Filled.Delete, destructive = true) {},
                ),
            )
        }
    }
}
