package com.madeso.guru.ui.track

import androidx.compose.material.icons.filled.Edit
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import com.madeso.guru.domain.ActivityType
import com.madeso.guru.ui.common.BackTopBar
import com.madeso.guru.ui.common.icon
import com.madeso.guru.ui.theme.GuruTheme

/** All activity types under category headers, with search. Picking one returns it to the previous screen. */
@Composable
fun ActivityTypePickerScreen(
    selected: ActivityType?,
    onBack: () -> Unit,
    onPicked: (ActivityType) -> Unit,
    onEditTypes: (() -> Unit)? = null,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val catalog = com.madeso.guru.domain.ActivityTypes.catalog
    val groups = remember(query, catalog) { ActivityType.search(query) }
    val focusManager = LocalFocusManager.current

    Scaffold(
        topBar = {
            BackTopBar(
                "Activity type",
                onBack,
                menu = listOfNotNull(onEditTypes?.let { com.madeso.guru.ui.common.MenuAction("Edit activity types", Icons.Filled.Edit, onClick = it) }),
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search activities") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, contentDescription = "Clear search") }
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )
            if (groups.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.TopCenter) {
                    Text("No activity types match \"$query\"", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                return@Column
            }
            LazyColumn(Modifier.fillMaxSize()) {
                for ((category, types) in groups) {
                    stickyHeader(key = "header-${category.key}") {
                        Text(
                            category.label,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surface)
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                                .semantics { heading() },
                        )
                    }
                    items(types, key = { it.name }) { type ->
                        val isSelected = type == selected
                        ListItem(
                            headlineContent = { Text(type.label) },
                            leadingContent = { Icon(type.icon, contentDescription = null) },
                            trailingContent = {
                                if (isSelected) Icon(Icons.Filled.Check, contentDescription = "Selected")
                            },
                            colors = if (isSelected) {
                                ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                            } else {
                                ListItemDefaults.colors()
                            },
                            modifier = Modifier.clickable { onPicked(type) },
                        )
                    }
                }
            }
        }
    }
}

/** Saved state key of the type returned by the picker to the screen that opened it. */
private const val PICKED_ACTIVITY_TYPE = "picked_activity_type"

/**
 * Connects a screen to the activity type picker: [open] shows the picker, and a type picked there arrives
 * once as [picked] until [consume] is called.
 */
class ActivityTypePick(
    val picked: ActivityType?,
    val open: (current: ActivityType) -> Unit,
    val consume: () -> Unit,
) {
    companion object {
        /** For previews and screens shown outside navigation. */
        val None = ActivityTypePick(null, {}, {})
    }
}

/** An [ActivityTypePick] for the screen of [entry]; [route] builds the picker's route. */
@Composable
fun rememberActivityTypePick(
    entry: NavBackStackEntry,
    navController: NavController,
    route: (ActivityType) -> String,
): ActivityTypePick {
    val handle = entry.savedStateHandle
    val pickedName by handle.getStateFlow<String?>(PICKED_ACTIVITY_TYPE, null).collectAsStateWithLifecycle()
    return ActivityTypePick(
        picked = ActivityType.fromName(pickedName),
        open = { current -> navController.navigate(route(current)) },
        consume = { handle[PICKED_ACTIVITY_TYPE] = null },
    )
}

/** Returns [type] to the screen below the picker and closes the picker. */
fun NavController.returnPickedActivityType(type: ActivityType) {
    previousBackStackEntry?.savedStateHandle?.set(PICKED_ACTIVITY_TYPE, type.name)
    popBackStack()
}

/** Applies a type returned by the picker once. */
@Composable
fun PickedActivityTypeEffect(pick: ActivityTypePick, onPicked: (ActivityType) -> Unit) {
    LaunchedEffect(pick.picked) {
        pick.picked?.let {
            onPicked(it)
            pick.consume()
        }
    }
}

@Preview
@Composable
private fun ActivityTypePickerPreview() {
    GuruTheme { ActivityTypePickerScreen(selected = ActivityType.RUN, onBack = {}, onPicked = {}) }
}
