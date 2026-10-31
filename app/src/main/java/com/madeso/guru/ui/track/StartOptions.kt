package com.madeso.guru.ui.track

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Route
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.madeso.guru.data.db.RouteEntity
import com.madeso.guru.domain.ActivityCategory
import com.madeso.guru.domain.ActivityType
import com.madeso.guru.domain.Formatters
import com.madeso.guru.domain.UnitSystem
import com.madeso.guru.ui.common.icon

/**
 * Category chips above the activity types of the chosen category. The category follows [selected]
 * when it changes from outside, e.g. when a preset is applied. [modifier] lays out the type chips.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ActivityTypePicker(
    selected: ActivityType,
    onSelect: (ActivityType) -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedCategory by rememberSaveable(selected) { mutableStateOf(selected.category) }
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (category in ActivityCategory.entries) {
            FilterChip(
                selected = category == selectedCategory,
                onClick = { selectedCategory = category },
                label = { Text(category.label) },
                leadingIcon = { Icon(category.icon, contentDescription = null, Modifier.size(18.dp)) },
            )
        }
    }
    HorizontalDivider()
    FlowRow(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (type in ActivityType.inCategory(selectedCategory)) {
            FilterChip(
                selected = type == selected,
                onClick = { onSelect(type) },
                label = { Text(type.label) },
                leadingIcon = { Icon(type.icon, contentDescription = null, Modifier.size(18.dp)) },
            )
        }
    }
}

@Composable
fun RoutePicker(
    routes: List<RouteEntity>,
    selected: RouteEntity?,
    units: UnitSystem,
    onSelect: (RouteEntity?) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedCard(
            onClick = { expanded = true },
            enabled = routes.isNotEmpty(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Route, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.size(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Follow route", style = MaterialTheme.typography.labelMedium)
                    Text(
                        when {
                            routes.isEmpty() -> "No routes planned yet"
                            selected == null -> "None"
                            else -> "${selected.name} • ${Formatters.distance(selected.distanceMeters, units)}"
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (selected != null) {
                    IconButton(onClick = { onSelect(null) }) {
                        Icon(Icons.Filled.Close, contentDescription = "Don't follow a route")
                    }
                } else if (routes.isNotEmpty()) {
                    Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
                }
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text("None") },
                onClick = {
                    onSelect(null)
                    expanded = false
                },
            )
            for (route in routes) {
                DropdownMenuItem(
                    text = { Text("${route.name} • ${Formatters.distance(route.distanceMeters, units)}") },
                    onClick = {
                        onSelect(route)
                        expanded = false
                    },
                )
            }
        }
    }
}
