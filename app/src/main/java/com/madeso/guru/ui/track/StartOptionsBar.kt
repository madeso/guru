package com.madeso.guru.ui.track

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backpack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.madeso.guru.data.db.GearUsage
import com.madeso.guru.data.db.RouteEntity
import com.madeso.guru.data.settings.AppSettings
import com.madeso.guru.domain.ActivityType
import com.madeso.guru.domain.IntervalPlan
import com.madeso.guru.domain.UnitSystem
import com.madeso.guru.ui.common.BackTopBar
import com.madeso.guru.ui.common.icon
import com.madeso.guru.ui.gear.GearPicker
import com.madeso.guru.ui.gear.GearSelectionDialog
import com.madeso.guru.ui.intervals.IntervalBar
import com.madeso.guru.ui.intervals.IntervalMenu
import com.madeso.guru.ui.intervals.IntervalPicker
import com.madeso.guru.ui.plans.PlanEventChip

/**
 * The compact start options on the Track screen: icons for the activity type, route, interval and chosen gear,
 * the countdown, and More for [StartOptionsScreen]. A chosen interval's colored bar is shown under the row.
 */
@Composable
fun StartOptionsBar(
    type: ActivityType,
    onPickType: () -> Unit,
    routes: List<RouteEntity>,
    selectedRouteId: Long?,
    onRouteSelected: (Long?) -> Unit,
    intervals: List<IntervalPlan>,
    selectedInterval: IntervalPlan?,
    onIntervalSelected: (Long?) -> Unit,
    onOpenIntervals: () -> Unit,
    gear: List<GearUsage>,
    selectedGear: Set<Long>,
    onGearSelected: (Set<Long>) -> Unit,
    countdownSeconds: Int,
    onCountdownSelected: (Int) -> Unit,
    units: UnitSystem,
    onMore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var routeMenu by remember { mutableStateOf(false) }
    var intervalMenu by remember { mutableStateOf(false) }
    var gearDialog by remember { mutableStateOf(false) }
    var countdownDialog by remember { mutableStateOf(false) }
    val route = routes.firstOrNull { it.id == selectedRouteId }
    val chosenGear = gear.filter { it.gear.id in selectedGear }
    val selectedColors = IconButtonDefaults.filledTonalIconButtonColors()

    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            FilledTonalIconButton(onClick = onPickType) {
                Icon(type.icon, contentDescription = "Activity type: ${type.label}. Change")
            }
            if (routes.isNotEmpty()) {
                Box {
                    if (route != null) {
                        FilledTonalIconButton(onClick = { routeMenu = true }, colors = selectedColors) {
                            Icon(Icons.Filled.Route, contentDescription = "Following ${route.name}. Change route")
                        }
                    } else {
                        IconButton(onClick = { routeMenu = true }) {
                            Icon(Icons.Filled.Route, contentDescription = "Choose a route to follow")
                        }
                    }
                    RouteMenu(routeMenu, { routeMenu = false }, routes, units) { onRouteSelected(it?.id) }
                }
            }
            Box {
                if (selectedInterval != null) {
                    FilledTonalIconButton(onClick = { intervalMenu = true }) {
                        Icon(Icons.Filled.Timer, contentDescription = "Interval: ${selectedInterval.name}. Change")
                    }
                } else {
                    IconButton(onClick = { intervalMenu = true }) {
                        Icon(Icons.Filled.Timer, contentDescription = "Choose an interval")
                    }
                }
                IntervalMenu(intervalMenu, { intervalMenu = false }, intervals, onIntervalSelected, onOpenIntervals)
            }
            if (gear.isNotEmpty()) {
                if (chosenGear.isNotEmpty()) {
                    FilledTonalIconButton(onClick = { gearDialog = true }) {
                        Icon(
                            Icons.Filled.Backpack,
                            contentDescription = "Gear: ${chosenGear.joinToString { it.gear.name }}. Change",
                        )
                    }
                } else {
                    IconButton(onClick = { gearDialog = true }) {
                        Icon(Icons.Filled.Backpack, contentDescription = "Choose gear")
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { countdownDialog = true }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                Icon(Icons.Filled.HourglassEmpty, contentDescription = null, Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(countdownLabel(countdownSeconds), modifier = Modifier.semantics { contentDescription = "Countdown ${countdownLabel(countdownSeconds)}. Change" })
            }
            IconButton(onClick = onMore) { Icon(Icons.Filled.MoreHoriz, contentDescription = "All start options") }
        }
        selectedInterval?.let {
            IntervalBar(it.sections.map { s -> s.color to s.goal }, Modifier.padding(horizontal = 4.dp))
        }
    }

    if (gearDialog) {
        GearSelectionDialog(
            gear = gear,
            selected = selectedGear,
            units = units,
            onDismiss = { gearDialog = false },
            onConfirm = {
                onGearSelected(it)
                gearDialog = false
            },
        )
    }
    if (countdownDialog) {
        CountdownDialog(
            selected = countdownSeconds,
            onDismiss = { countdownDialog = false },
            onSelect = {
                onCountdownSelected(it)
                countdownDialog = false
            },
        )
    }
}


private fun countdownLabel(seconds: Int) = if (seconds == 0) "Off" else "$seconds s"

/** Picks the countdown before starting, from [AppSettings.COUNTDOWN_OPTIONS]. */
@Composable
fun CountdownDialog(selected: Int, onDismiss: () -> Unit, onSelect: (Int) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Countdown before starting") },
        text = {
            Column(Modifier.selectableGroup()) {
                for (seconds in AppSettings.COUNTDOWN_OPTIONS) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .selectable(seconds == selected, role = Role.RadioButton) { onSelect(seconds) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = seconds == selected, onClick = null)
                        Spacer(Modifier.width(12.dp))
                        Text(if (seconds == 0) "Off" else "$seconds seconds")
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/**
 * Every start option at full size, opened with More on the Track screen. It edits [viewModel], the Track
 * screen's own, so the choices apply there.
 */
@Composable
fun StartOptionsScreen(
    viewModel: TrackViewModel,
    onBack: () -> Unit,
    onOpenIntervals: () -> Unit,
    typePick: ActivityTypePick,
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val routes by viewModel.routes.collectAsStateWithLifecycle()
    val gear by viewModel.gear.collectAsStateWithLifecycle()
    val selectedType by viewModel.selectedType.collectAsStateWithLifecycle()
    val selectedRouteId by viewModel.selectedRouteId.collectAsStateWithLifecycle()
    val intervals by viewModel.intervals.collectAsStateWithLifecycle()
    val selectedInterval by viewModel.selectedInterval.collectAsStateWithLifecycle()
    val selectedPlanEvent by viewModel.selectedPlanEvent.collectAsStateWithLifecycle()
    val selectedGear by viewModel.selectedGear.collectAsStateWithLifecycle()
    PickedActivityTypeEffect(typePick) { viewModel.selectType(it) }

    Scaffold(topBar = { BackTopBar("Start options", onBack) }) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ActivityTypeField(selected = selectedType, onClick = { typePick.open(selectedType) })
            RoutePicker(routes, routes.firstOrNull { it.id == selectedRouteId }, settings.units, onSelect = { viewModel.selectRoute(it?.id) })
            selectedPlanEvent?.let { PlanEventChip(it.second, onClear = viewModel::clearPlanEvent) }
            IntervalPicker(intervals, selectedInterval, onSelect = viewModel::selectInterval, onManage = onOpenIntervals)
            GearPicker(gear, selectedGear, settings.units, onSelect = viewModel::setSelectedGear)
            CountdownOptions(selected = settings.startCountdownSeconds, onSelect = viewModel::setStartCountdownSeconds)
            settings.heartRateSensor?.let {
                InfoLine(Icons.Filled.Favorite, "Heart rate from ${it.name}", MaterialTheme.colorScheme.error)
            }
            if (settings.homeAgainEnabled && settings.homeWifis.isNotEmpty()) {
                InfoLine(
                    Icons.Filled.Home,
                    "Home again: ${settings.homeAgainAction.label.lowercase()} on joining " +
                        settings.homeWifis.joinToString(" or ") { "\"$it\"" } +
                        " after ${settings.homeAgainMinutes} min",
                    MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun InfoLine(icon: ImageVector, text: String, tint: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        Spacer(Modifier.size(8.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
