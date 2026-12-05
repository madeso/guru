package com.madeso.guru.ui.track

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Surface
import com.madeso.guru.domain.HomeAgainTrigger
import com.madeso.guru.domain.WeatherFormat
import kotlin.math.roundToInt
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backpack
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.OutlinedCard
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.draw.clip
import com.madeso.guru.ui.settings.EncouragementFrequency
import androidx.compose.material3.Switch
import com.madeso.guru.domain.Encouragement
import com.madeso.guru.domain.StartCountdowns
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Home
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
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.madeso.guru.domain.ActivityGoal
import com.madeso.guru.domain.ActivityGoals
import com.madeso.guru.domain.ActivityType
import com.madeso.guru.domain.IntervalPlan
import com.madeso.guru.domain.UnitSystem
import com.madeso.guru.ui.common.BackTopBar
import com.madeso.guru.ui.common.SensorDiagnosticsPanel
import com.madeso.guru.ui.common.icon
import com.madeso.guru.ui.gear.GearPicker
import com.madeso.guru.ui.gear.GearSelectionDialog
import com.madeso.guru.ui.intervals.IntervalBar
import com.madeso.guru.ui.intervals.IntervalMenu
import com.madeso.guru.ui.intervals.IntervalPicker
import com.madeso.guru.ui.plans.PlanEventChip

/**
 * The compact start options on the Track screen: icons for the activity type, route, interval and chosen gear,
 * encouragement (a popup with on/off and how often), the countdown, and More for [StartOptionsScreen]. A chosen interval's colored bar is shown under the row.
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
    goal: ActivityGoal?,
    rememberGoal: Boolean,
    onGoalSet: (ActivityGoal?, remember: Boolean) -> Unit,
    gear: List<GearUsage>,
    selectedGear: Set<Long>,
    onGearSelected: (Set<Long>) -> Unit,
    countdownSeconds: Int,
    onCountdownSelected: (Int) -> Unit,
    /** For encouragement: whether it is on and how often. */
    settings: AppSettings,
    encouragement: EncouragementActions,
    units: UnitSystem,
    onMore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var routeMenu by remember { mutableStateOf(false) }
    var intervalMenu by remember { mutableStateOf(false) }
    var gearDialog by remember { mutableStateOf(false) }
    var countdownDialog by remember { mutableStateOf(false) }
    var encouragementDialog by rememberSaveable { mutableStateOf(false) }
    var goalDialog by rememberSaveable { mutableStateOf(false) }
    val route = routes.firstOrNull { it.id == selectedRouteId }
    val chosenGear = gear.filter { it.gear.id in selectedGear }
    val selectedColors = IconButtonDefaults.filledTonalIconButtonColors()

    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            // The option icons scroll sideways on a narrow screen, so the countdown and More stay visible.
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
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
                // A goal is for activities without an interval.
                if (selectedInterval == null) {
                    if (goal != null) {
                        FilledTonalIconButton(onClick = { goalDialog = true }) {
                            Icon(Icons.Filled.Flag, contentDescription = "Goal: ${ActivityGoals.describe(goal, units)}. Change")
                        }
                    } else {
                        IconButton(onClick = { goalDialog = true }) {
                            Icon(Icons.Filled.Flag, contentDescription = "Set a goal")
                        }
                    }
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
                if (settings.encouragementEnabled) {
                    FilledTonalIconButton(onClick = { encouragementDialog = true }) {
                        Icon(Icons.Filled.Campaign, contentDescription = "Encouragement on. Change")
                    }
                } else {
                    IconButton(onClick = { encouragementDialog = true }) {
                        Icon(Icons.Filled.Campaign, contentDescription = "Encouragement off. Change")
                    }
                }
            }
            // Just the label, narrower than a TextButton's minimum width, to leave room for the icons.
            Box(
                Modifier
                    .heightIn(min = 48.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClickLabel = "Change countdown") { countdownDialog = true }
                    .semantics { contentDescription = "Countdown ${countdownLabel(countdownSeconds)}" }
                    .padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(countdownLabel(countdownSeconds), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
            IconButton(onClick = onMore) { Icon(Icons.Filled.MoreHoriz, contentDescription = "All start options") }
        }
        selectedInterval?.let {
            IntervalBar(it.sections.map { s -> s.color to s.goal }, Modifier.padding(horizontal = 4.dp))
        }
    }

    if (goalDialog) {
        GoalDialog(
            initial = goal,
            remember = rememberGoal,
            defaultSpeed = type.showsSpeed,
            units = units,
            onDismiss = { goalDialog = false },
            onConfirm = { g, keep ->
                onGoalSet(g, keep)
                goalDialog = false
            },
        )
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
    if (encouragementDialog) EncouragementDialog(settings, encouragement, onDismiss = { encouragementDialog = false })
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


private fun countdownLabel(seconds: Int) = StartCountdowns.label(seconds)

/** Picks the countdown before starting: off, a suggestion, or Custom… for any number of seconds. */
@Composable
fun CountdownDialog(selected: Int, onDismiss: () -> Unit, onSelect: (Int) -> Unit) {
    var custom by rememberSaveable { mutableStateOf(false) }
    if (custom) {
        CustomCountdownDialog(selected, onDismiss = onDismiss, onConfirm = onSelect)
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Countdown before starting") },
        text = {
            Column(Modifier.selectableGroup()) {
                for (seconds in StartCountdowns.choices(selected)) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .selectable(seconds == selected, role = Role.RadioButton) { onSelect(seconds) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = seconds == selected, onClick = null)
                        Spacer(Modifier.width(12.dp))
                        Text(if (seconds == 0) "Off" else if (seconds <= 60) "$seconds seconds" else StartCountdowns.label(seconds))
                    }
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .selectable(false, role = Role.RadioButton) { custom = true }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = false, onClick = null)
                    Spacer(Modifier.width(12.dp))
                    Text("Custom…")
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
            val goal by viewModel.selectedGoal.collectAsStateWithLifecycle()
            var goalDialog by rememberSaveable { mutableStateOf(false) }
            GoalPicker(
                goal,
                settings.units,
                enabled = selectedInterval == null,
                onEdit = { goalDialog = true },
                onClear = { viewModel.setGoal(null, settings.rememberGoal) },
            )
            if (goalDialog) {
                GoalDialog(
                    initial = goal,
                    remember = settings.rememberGoal,
                    defaultSpeed = selectedType.showsSpeed,
                    units = settings.units,
                    onDismiss = { goalDialog = false },
                    onConfirm = { g, keep ->
                        viewModel.setGoal(g, keep)
                        goalDialog = false
                    },
                )
            }
            GearPicker(gear, selectedGear, settings.units, onSelect = viewModel::setSelectedGear)
            var encouragementDialog by rememberSaveable { mutableStateOf(false) }
            OptionCard(
                Icons.Filled.Campaign,
                "Encouragement",
                if (settings.encouragementEnabled) encouragementSummary(settings) else "Off",
                onClick = { encouragementDialog = true },
            )
            if (encouragementDialog) {
                EncouragementDialog(settings, viewModel.encouragementActions, onDismiss = { encouragementDialog = false })
            }
            var countdownDialog by rememberSaveable { mutableStateOf(false) }
            OptionCard(
                Icons.Filled.HourglassEmpty,
                "Countdown before starting",
                settings.startCountdownSeconds.let { if (it in 1..60) "$it seconds" else StartCountdowns.label(it) },
                onClick = { countdownDialog = true },
            )
            if (countdownDialog) {
                CountdownDialog(
                    selected = settings.startCountdownSeconds,
                    onDismiss = { countdownDialog = false },
                    onSelect = {
                        viewModel.setStartCountdownSeconds(it)
                        countdownDialog = false
                    },
                )
            }
            val readings by viewModel.sensorReadings.collectAsStateWithLifecycle()
            SensorSection(readings, settings.units)
            if (settings.heartRateSensor != null) {
                val diagnostics by viewModel.sensorDiagnostics.collectAsStateWithLifecycle()
                SensorDiagnosticsPanel(diagnostics, title = "Heart rate sensor details")
            }
            if (settings.homeAgainEnabled && settings.homeWifis.isNotEmpty()) {
                InfoLine(
                    Icons.Filled.Home,
                    "Home again: ${settings.homeAgainAction.label.lowercase()} " +
                        (if (settings.homeAgainTrigger == HomeAgainTrigger.IN_RANGE) "near " else "on joining ") +
                        settings.homeWifis.joinToString(" or ") { "\"$it\"" } +
                        " after ${settings.homeAgainMinutes} min",
                    MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

/** Live sensor readings before starting: the heart rate sensor, then the phone's own sensors it has. */
@Composable
private fun SensorSection(readings: StartSensorReadings, units: UnitSystem) {
    val lines = listOfNotNull(
        readings.heartRate?.let {
            Triple(Icons.Filled.Favorite, "${it.name}: ${heartRateText(it)}", MaterialTheme.colorScheme.error)
        },
        readings.pressureHpa?.let {
            Triple(Icons.Filled.Speed, "Air pressure: ${it.roundToInt()} hPa", MaterialTheme.colorScheme.primary)
        },
        readings.temperatureC?.let {
            Triple(Icons.Filled.Thermostat, "Air temperature: ${WeatherFormat.temperature(it, units)}", MaterialTheme.colorScheme.primary)
        },
        readings.humidityPercent?.let {
            Triple(Icons.Filled.WaterDrop, "Humidity: ${it.roundToInt()}%", MaterialTheme.colorScheme.primary)
        },
    )
    if (lines.isEmpty()) return
    Text("Sensors", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
    for ((icon, text, tint) in lines) InfoLine(icon, text, tint)
    readings.heartRate?.problem?.let {
        Text(
            "No heart rate yet. Last attempt: $it. If it asks to pair, accept. On a Fitbit or watch, open Share " +
                "heart rate in its app and keep it on \"Waiting to connect\", or turn on Always visible.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
    }
}

/** E.g. "72 bpm", "Connecting…". */
fun heartRateText(preview: HeartRatePreview): String = when (preview) {
    is HeartRatePreview.Connecting -> "Connecting…"
    is HeartRatePreview.Connected -> preview.bpm?.let { "$it bpm" } ?: "Waiting for data…"
    is HeartRatePreview.Unavailable -> "Not available"
}

/**
 * The paired heart rate sensor at the top of the start screen: a heart and the current heart rate. Tapping it
 * opens the start options, which list all sensor readings.
 */
@Composable
fun HeartRatePill(preview: HeartRatePreview, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        shadowElevation = 4.dp,
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                if (preview is HeartRatePreview.Connected) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(20.dp),
            )
            val bpm = (preview as? HeartRatePreview.Connected)?.bpm
            Text(
                bpm?.toString() ?: heartRateText(preview),
                style = if (bpm != null) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge,
                modifier = Modifier.semantics { contentDescription = "Heart rate: ${heartRateText(preview)}. Show sensors" },
            )
            if (bpm != null) Text("bpm", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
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

/** A start option as a card, like [GoalPicker]: icon, what it is, its current value; tapping changes it. */
@Composable
private fun OptionCard(icon: ImageVector, label: String, value: String, onClick: () -> Unit) {
    OutlinedCard(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.size(12.dp))
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelMedium)
                Text(value, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
        }
    }
}

/** E.g. "Every 1 km and every 5 min". */
private fun encouragementSummary(settings: AppSettings): String =
    if (settings.encouragementDistanceMeters <= 0 && settings.encouragementMinutes <= 0) {
        "On, but no distance or time is set"
    } else {
        Encouragement.describe(settings.encouragementDistanceMeters, settings.encouragementMinutes, settings.units)
            .replaceFirstChar { it.uppercase() }
    }

/** Encouragement on or off and how often, from the start bar or Start options. */
@Composable
fun EncouragementDialog(settings: AppSettings, actions: EncouragementActions, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Encouragement") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                EncouragementControls(settings, actions)
                Text(
                    "What is said and the sound are set in Settings › Encouragement.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}

/** Changes encouragement on the Track screen; it's the setting, so it carries over to later activities. */
class EncouragementActions(
    val onEnabled: (Boolean) -> Unit,
    val onDistance: (Int) -> Unit,
    val onMinutes: (Int) -> Unit,
)

/** Encouragement on or off, and how often while on, in [EncouragementDialog]. */
@Composable
fun EncouragementControls(settings: AppSettings, actions: EncouragementActions) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        EncouragementOption(settings, onChange = actions.onEnabled)
        if (settings.encouragementEnabled) {
            EncouragementFrequency(
                distanceMeters = settings.encouragementDistanceMeters,
                minutes = settings.encouragementMinutes,
                units = settings.units,
                onDistance = actions.onDistance,
                onMinutes = actions.onMinutes,
            )
        }
    }
}

/** Encouragement on or off for the next activity; how often is shown under it, what is said is set in Settings. */
@Composable
private fun EncouragementOption(settings: AppSettings, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(settings.encouragementEnabled, role = Role.Switch) { onChange(!settings.encouragementEnabled) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Campaign, contentDescription = null)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text("Encouragement", style = MaterialTheme.typography.labelLarge)
            val often = settings.encouragementDistanceMeters > 0 || settings.encouragementMinutes > 0
            Text(
                when {
                    !settings.encouragementEnabled -> "Off"
                    !often -> "Set a distance or a time below"
                    else -> encouragementSummary(settings)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = settings.encouragementEnabled, onCheckedChange = null)
    }
}
