package com.madeso.guru.ui.settings

import android.Manifest
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.madeso.guru.data.db.ActivityEntity
import com.madeso.guru.data.settings.AppSettings
import com.madeso.guru.data.settings.CollectionView
import com.madeso.guru.data.settings.GpsAccuracy
import com.madeso.guru.data.settings.HealthConnectSettings
import com.madeso.guru.data.settings.LocationProviderType
import com.madeso.guru.data.settings.MapStyle
import com.madeso.guru.data.settings.StartScreen
import com.madeso.guru.data.settings.ThemeMode
import com.madeso.guru.data.settings.effectiveWeekStart
import com.madeso.guru.domain.ActivityCalendar
import com.madeso.guru.domain.ActivityType
import com.madeso.guru.domain.BodyProfile
import com.madeso.guru.domain.Formatters
import com.madeso.guru.domain.GhostMode
import com.madeso.guru.domain.HealthDataType
import com.madeso.guru.domain.HealthStatus
import com.madeso.guru.domain.HomeAgain
import com.madeso.guru.domain.HomeAgainAction
import com.madeso.guru.domain.MapColors
import com.madeso.guru.domain.RowField
import com.madeso.guru.domain.ServerUrls
import com.madeso.guru.domain.Sex
import com.madeso.guru.domain.UnitSystem
import com.madeso.guru.domain.WeekStart
import com.madeso.guru.heartrate.BluetoothPermissions
import com.madeso.guru.heartrate.hasBluetoothPermissions
import com.madeso.guru.location.hasLocationPermission
import com.madeso.guru.ui.activities.ActivityRowCard
import com.madeso.guru.ui.activities.RowContext
import com.madeso.guru.ui.activities.rowDisplay
import com.madeso.guru.ui.common.TitleTopBar
import com.madeso.guru.ui.common.icon
import com.madeso.guru.ui.common.plural
import com.madeso.guru.ui.health.HealthConnectDeleteChoice
import com.madeso.guru.ui.health.removesFromHealthConnect
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    onOpenGear: () -> Unit,
    onOpenPresets: () -> Unit,
    onOpenIntervals: () -> Unit,
    onOpenPlans: () -> Unit,
    onOpenHealthConnect: () -> Unit,
    onOpenMapProviders: () -> Unit,
    onOpenOfflineMaps: () -> Unit,
    onOpenTroubleshooting: () -> Unit,
    viewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.Factory),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val isTracking by viewModel.isTracking.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var confirmDeleteAll by remember { mutableStateOf(false) }
    val hasHealthConnectData by viewModel.hasHealthConnectData.collectAsStateWithLifecycle()
    val errorCount by viewModel.errorCount.collectAsStateWithLifecycle()
    var showScan by remember { mutableStateOf(false) }

    var editHomeWifi by remember { mutableStateOf(false) }
    fun useCurrentWifi() {
        scope.launch {
            val name = viewModel.useCurrentWifiAsHome()
            Toast.makeText(
                context,
                name?.let { "Home Wi-Fi set to $it" }
                    ?: "No Wi-Fi name found. Connect to the network and make sure Location is on.",
                Toast.LENGTH_LONG,
            ).show()
        }
    }
    // Android only reveals the Wi-Fi name with the location permission.
    val wifiPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) useCurrentWifi() else Toast.makeText(context, "Location permission is needed to read the Wi-Fi name", Toast.LENGTH_LONG).show()
    }

    val bluetoothPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        if (context.hasBluetoothPermissions()) {
            showScan = true
        } else {
            Toast.makeText(context, "Bluetooth permission is required to find sensors", Toast.LENGTH_SHORT).show()
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/gpx+xml"),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val count = viewModel.exportAll(uri)
                val message = if (count == null) "Export failed" else "Exported $count activities"
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    Scaffold(topBar = { TitleTopBar("Settings") }) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            SectionTitle("General")
            ChoiceSetting("Units", UnitSystem.entries, settings.units, viewModel::setUnits) {
                if (it == UnitSystem.METRIC) "Metric" else "Imperial"
            }
            ChoiceSetting("Theme", ThemeMode.entries, settings.themeMode, viewModel::setThemeMode) { it.label }
            ChoiceSetting("Week starts on", WeekStart.entries, settings.effectiveWeekStart(), viewModel::setWeekStart) { it.label }
            SwitchSetting("Show week numbers in statistics", settings.statsWeekNumbers, viewModel::setStatsWeekNumbers)
            Description(
                "Used for weekly statistics. Week numbers are ISO weeks when weeks start on Monday, and US weeks " +
                    "(week 1 holds 1 January) when they start on Sunday. " + if (settings.weekStart == null) {
                    "Until you choose, it follows your phone's region."
                } else {
                    "Weeks run ${settings.effectiveWeekStart().firstDay.getDisplayName(TextStyle.FULL, Locale.ENGLISH)} to " +
                        "${settings.effectiveWeekStart().lastDay.getDisplayName(TextStyle.FULL, Locale.ENGLISH)}."
                },
            )
            ChoiceSetting("Map", MapStyle.entries, settings.mapStyle, viewModel::setMapStyle) { it.label }
            Description(
                if (settings.mapStyle == MapStyle.SIMPLE) {
                    "Draws the route offline without map tiles."
                } else {
                    "Shows the route on OpenStreetMap. Tiles are downloaded over the internet and cached."
                },
            )
            SwitchSetting("Keep screen on while tracking", settings.keepScreenOn, viewModel::setKeepScreenOn)
            SwitchSetting("Rotate map to direction of travel", settings.rotateMap, viewModel::setRotateMap)
            Description(
                if (settings.rotateMap) {
                    "While tracking, the map turns so the way you're moving points up. An arrow shows where north is."
                } else {
                    "The tracking map keeps north up."
                },
            )
            ChoiceSetting("Activities open as", CollectionView.entries, settings.activitiesView, viewModel::setActivitiesView) { it.label }
            ChoiceSetting(
                "Routes open as",
                listOf(CollectionView.LIST, CollectionView.MAP),
                settings.routesView,
                viewModel::setRoutesView,
            ) { it.label }
            Description("Switch views any time from the menu on those tabs.")

            HorizontalDivider()
            SectionTitle("Activity list")
            val row = settings.activityRow
            // A sample activity laid out like the list will show it.
            ActivityRowCard(
                icon = ActivityType.RUN.icon,
                display = rowDisplay(
                    SAMPLE_ACTIVITY,
                    row,
                    settings.units,
                    RowContext(routeName = "River loop", healthStatus = HealthStatus.SHARED, gear = listOf("Trail shoes")),
                ),
                weather = null,
                units = settings.units,
                onClick = {},
            )
            SwitchSetting("Time of day in the title", row.timeOfDay) { viewModel.setActivityRow(row.copy(timeOfDay = it)) }
            Description("For example \"Morning run\" instead of \"Run\".")
            SwitchSetting("Followed route's name as the title", row.routeName) { viewModel.setActivityRow(row.copy(routeName = it)) }
            Description("When the activity followed a saved route, its name replaces the activity type.")
            DropdownSetting("Under the title", RowField.entries, row.bottomLeft, { viewModel.setActivityRow(row.copy(bottomLeft = it)) }) { it.label }
            DropdownSetting("Top right", RowField.entries, row.topRight, { viewModel.setActivityRow(row.copy(topRight = it)) }) { it.label }
            DropdownSetting("Bottom right", RowField.entries, row.bottomRight, { viewModel.setActivityRow(row.copy(bottomRight = it)) }) { it.label }

            HorizontalDivider()
            SectionTitle("Activity calendar")
            DropdownSetting(
                "Recent weeks: weeks before this one",
                ActivityCalendar.PAST_WEEK_OPTIONS,
                settings.calendarPastWeeks,
                viewModel::setCalendarPastWeeks,
            ) { plural(it, "week", "weeks") }
            DropdownSetting(
                "Recent weeks: weeks after this one",
                ActivityCalendar.FUTURE_WEEK_OPTIONS,
                settings.calendarFutureWeeks,
                viewModel::setCalendarFutureWeeks,
            ) { plural(it, "week", "weeks") }
            ChoiceSetting("Ghost activities", GhostMode.entries, settings.ghostMode, viewModel::setGhostMode) { it.label }
            Description(
                "Ghosts are last week's activities shown faded on the same weekday of this and upcoming weeks, as a " +
                    "reminder of your routine. " + when (settings.ghostMode) {
                        GhostMode.ALL -> "All activities get ghosts."
                        GhostMode.SOME -> "Only the types chosen below get ghosts."
                        GhostMode.NONE -> "No ghosts are shown."
                    },
            )
            if (settings.ghostMode == GhostMode.SOME) {
                val types by viewModel.activityTypes.collectAsStateWithLifecycle()
                if (types.isEmpty()) Description("Types appear here once you have activities.")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (type in types) {
                        val shown = type !in settings.ghostHiddenTypes
                        FilterChip(
                            selected = shown,
                            onClick = { viewModel.setGhostShown(type, !shown) },
                            label = { Text(type.label) },
                            leadingIcon = { Icon(type.icon, contentDescription = null, Modifier.size(18.dp)) },
                        )
                    }
                }
            }
            DropdownSetting("Start screen", StartScreen.entries, settings.startScreen, viewModel::setStartScreen) { it.label }
            SwitchSetting("Open Track while recording", settings.trackWhileRecording, viewModel::setTrackWhileRecording)
            Description(
                if (settings.trackWhileRecording) {
                    "While an activity is being recorded, Guru opens on Track instead of the start screen."
                } else {
                    "Guru always opens on the start screen, even while an activity is being recorded."
                },
            )

            HorizontalDivider()
            SectionTitle("OpenStreetMap")
            Text(settings.tileProvider.name, style = MaterialTheme.typography.bodyLarge)
            Description(
                settings.tileProvider.description.ifBlank { "Your own tile server. Check its usage policy before using it." } +
                    " Shown on the map: " + settings.tileProvider.attribution.ifBlank { "no attribution" } + ".",
            )
            OutlinedButton(onClick = onOpenMapProviders, modifier = Modifier.fillMaxWidth()) { Text("Map providers") }
            OutlinedButton(onClick = onOpenOfflineMaps, modifier = Modifier.fillMaxWidth()) { Text("Offline maps") }
            Description("Load map tiles: ${settings.mapDataMode.label.lowercase()}. Download areas, import map files and manage map data.")
            Description(
                "Pick a tile server, edit one or add your own. Used for OpenStreetMap maps and the route planner. " +
                    "Built-in providers don't need an API key.",
            )
            ChoiceSetting("Map colors", MapColors.entries, settings.mapColors, viewModel::setMapColors) { it.label }
            Description(mapColorsDescription(settings.mapColors))
            UrlField(
                label = "Routing",
                value = settings.routingServerUrl,
                default = ServerUrls.DEFAULT_ROUTING_URL,
                onCommit = viewModel::setRoutingServerUrl,
            )
            Description(
                "OSRM server for Foot and Bike routing in the route planner. Requests go to " +
                    "<url>/routed-foot/ and <url>/routed-bike/, as on routing.openstreetmap.de.",
            )

            HorizontalDivider()
            SectionTitle("Profile")
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                NumberField(
                    label = "Weight",
                    value = settings.weightKg?.let { Formatters.weight(it, settings.units) } ?: "",
                    suffix = Formatters.weightUnitLabel(settings.units),
                    decimal = true,
                    onCommit = { viewModel.setWeight(it, settings.units) },
                    modifier = Modifier.weight(1f),
                )
                NumberField(
                    label = "Birth year",
                    value = settings.birthYear?.toString() ?: "",
                    suffix = null,
                    decimal = false,
                    onCommit = viewModel::setBirthYear,
                    modifier = Modifier.weight(1f),
                )
            }
            ChoiceSetting("Sex", listOf(null) + Sex.entries, settings.sex, viewModel::setSex) {
                it?.label ?: "Not set"
            }
            Description(
                "Used to estimate calories and water loss. Without a weight, " +
                    "${BodyProfile.DEFAULT_WEIGHT_KG.toInt()} kg is assumed. With a heart rate sensor, birth year " +
                    "and sex enable heart rate based calories. Stored only on this device.",
            )

            HorizontalDivider()
            SectionTitle("Gear")
            OutlinedButton(onClick = onOpenGear, modifier = Modifier.fillMaxWidth()) { Text("Manage gear") }
            Description("Shoes, bikes and other equipment. Pick gear when starting an activity to track its distance.")
            SectionTitle("Intervals")
            OutlinedButton(onClick = onOpenIntervals, modifier = Modifier.fillMaxWidth()) { Text("Manage intervals") }
            Description("Interval programs such as run 4 minutes, walk 90 seconds. Pick one when starting an activity.")
            SectionTitle("Training plans")
            OutlinedButton(onClick = onOpenPlans, modifier = Modifier.fillMaxWidth()) { Text("Manage training plans") }
            Description("Weeks of workouts, such as a beginner 5K plan. Followed plans show on the calendar and offer the day's workout as a start preset.")
            SectionTitle("Start presets")
            OutlinedButton(onClick = onOpenPresets, modifier = Modifier.fillMaxWidth()) { Text("Manage start presets") }
            Description("Saved combinations of activity type, route and gear to quickly fill in the Track screen.")

            HorizontalDivider()
            SectionTitle("Health Connect")
            Description(healthConnectDescription(settings.healthConnect))
            OutlinedButton(onClick = onOpenHealthConnect, modifier = Modifier.fillMaxWidth()) {
                Text("Health Connect sharing")
            }

            HorizontalDivider()
            SectionTitle("Home again")
            SwitchSetting("React when I get home", settings.homeAgainEnabled, viewModel::setHomeAgainEnabled)
            Description(
                "When your phone joins your home Wi-Fi, once the activity has been tracked for the time below, Guru " +
                    "${settings.homeAgainAction.description}. Starting at home doesn't trigger it right away. The " +
                    "network name stays on this phone.",
            )
            if (settings.homeAgainEnabled) {
                Text(
                    settings.homeWifi?.let { "Home Wi-Fi: $it" } ?: "No home Wi-Fi chosen yet",
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (settings.homeWifi == null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(
                        onClick = {
                            if (context.hasLocationPermission()) {
                                useCurrentWifi()
                            } else {
                                wifiPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
                            }
                        },
                        modifier = Modifier.weight(1f),
                    ) { Text("Use current Wi-Fi") }
                    OutlinedButton(onClick = { editHomeWifi = true }, modifier = Modifier.weight(1f)) { Text("Enter name") }
                }
                DropdownSetting(
                    "Stop after at least",
                    HomeAgain.MINUTE_OPTIONS,
                    settings.homeAgainMinutes,
                    viewModel::setHomeAgainMinutes,
                ) { "$it min of tracking" }
                DropdownSetting(
                    "When home",
                    HomeAgainAction.entries,
                    settings.homeAgainAction,
                    viewModel::setHomeAgainAction,
                ) { it.label }
                Description("Paused time doesn't count. Location must be on for Android to tell Guru the Wi-Fi name.")
            }

            HorizontalDivider()
            SectionTitle("Weather")
            SwitchSetting("Look up weather for activities", settings.weatherEnabled, viewModel::setWeatherEnabled)
            Description(
                if (settings.weatherEnabled) {
                    "After each activity, its start position (rounded to about 1 km) and time are sent to " +
                        "Open-Meteo.com to look up the weather, temperature, what it felt like and wind. Free, " +
                        "no account. Older activities can be looked up from their page."
                } else {
                    "Off: nothing is sent. You can still enter the weather by hand with Edit activity. When on, " +
                        "the start position (rounded to about 1 km) and time of each activity are sent to Open-Meteo.com."
                },
            )

            HorizontalDivider()
            SectionTitle("GPS")
            ChoiceSetting(
                "Location provider",
                LocationProviderType.entries,
                settings.locationProvider,
                viewModel::setLocationProvider,
            ) { it.label }
            Description(providerDescription(settings, viewModel.playServicesAvailable))
            ChoiceSetting("Accuracy", GpsAccuracy.entries, settings.gpsAccuracy, viewModel::setGpsAccuracy) { it.label }
            Description(
                if (settings.gpsAccuracy == GpsAccuracy.HIGH) {
                    "Uses GPS for the most precise route; uses more battery."
                } else {
                    "Saves battery at the cost of a less precise route."
                },
            )
            ChoiceSetting(
                "Update interval",
                AppSettings.GPS_INTERVAL_OPTIONS,
                settings.gpsIntervalSeconds,
                viewModel::setGpsIntervalSeconds,
            ) { "$it s" }
            if (isTracking) Description("GPS changes apply to the next activity.")

            HorizontalDivider()
            SectionTitle("Heart rate")
            if (!viewModel.heartRateSupported) {
                Description("This device does not support Bluetooth LE heart rate sensors.")
            } else {
                val sensor = settings.heartRateSensor
                Text(
                    sensor?.name ?: "No sensor paired",
                    style = MaterialTheme.typography.bodyLarge,
                )
                Description(
                    if (sensor == null) {
                        "Pair a Bluetooth heart rate sensor, such as a chest strap or a watch that broadcasts " +
                            "heart rate, to record heart rate with your activities."
                    } else {
                        "Heart rate is recorded during activities when the sensor is in range."
                    },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(
                        onClick = {
                            if (context.hasBluetoothPermissions()) {
                                showScan = true
                            } else {
                                bluetoothPermissionLauncher.launch(BluetoothPermissions)
                            }
                        },
                        modifier = Modifier.weight(1f),
                    ) { Text(if (sensor == null) "Find sensor" else "Change sensor") }
                    if (sensor != null) {
                        OutlinedButton(
                            onClick = { viewModel.setHeartRateSensor(null) },
                            modifier = Modifier.weight(1f),
                        ) { Text("Forget sensor") }
                    }
                }
                if (isTracking) Description("Sensor changes apply to the next activity.")
            }

            HorizontalDivider()
            SectionTitle("Data")
            OutlinedButton(
                onClick = { exportLauncher.launch("guru-activities-${LocalDate.now()}.gpx") },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Export all activities (GPX)") }
            OutlinedButton(
                onClick = { confirmDeleteAll = true },
                enabled = !isTracking,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) { Text("Delete all data") }
            if (isTracking) Description("Finish the current activity before deleting data.")

            HorizontalDivider()
            SectionTitle("Troubleshooting")
            OutlinedButton(onClick = onOpenTroubleshooting, modifier = Modifier.fillMaxWidth()) { Text("Error log") }
            Description(
                if (errorCount == 0) {
                    "No errors recorded."
                } else {
                    plural(errorCount, "error", "errors") + " recorded, such as failed Health Connect syncs. " +
                        "Export them as JSON to help debugging."
                },
            )
        }
    }

    if (editHomeWifi) {
        var name by remember { mutableStateOf(settings.homeWifi.orEmpty()) }
        AlertDialog(
            onDismissRequest = { editHomeWifi = false },
            title = { Text("Home Wi-Fi") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Network name (SSID)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.setHomeWifi(name)
                    editHomeWifi = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editHomeWifi = false }) { Text("Cancel") } },
        )
    }

    if (showScan) {
        HeartRateScanDialog(
            isBluetoothEnabled = viewModel::isBluetoothEnabled,
            scan = viewModel::scanHeartRateSensors,
            onSelect = {
                viewModel.setHeartRateSensor(it)
                showScan = false
            },
            onDismiss = { showScan = false },
        )
    }

    if (confirmDeleteAll) {
        var alsoFromHealthConnect by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { confirmDeleteAll = false },
            title = { Text("Delete all data?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("All activities, planned routes, gear, start presets, intervals and training plans will be permanently removed from this device.")
                    if (hasHealthConnectData) {
                        HealthConnectDeleteChoice(
                            settings.healthConnect.deleteBehavior,
                            alsoFromHealthConnect,
                            { alsoFromHealthConnect = it },
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDeleteAll = false
                    val removeThere = hasHealthConnectData &&
                        settings.healthConnect.deleteBehavior.removesFromHealthConnect(alsoFromHealthConnect)
                    scope.launch {
                        val error = viewModel.deleteAll(removeThere)
                        Toast.makeText(context, error ?: "All data deleted", Toast.LENGTH_SHORT).show()
                    }
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDeleteAll = false }) { Text("Cancel") } },
        )
    }
}

private fun mapColorsDescription(colors: MapColors): String = when (colors) {
    MapColors.NORMAL -> "Tiles are shown as the server draws them."
    MapColors.GRAYSCALE -> "Tiles are shown in gray so routes stand out."
    MapColors.NIGHT -> "Tiles are darkened with their colors kept, for use at night."
    MapColors.AUTO -> "Night colors while the app uses a dark theme, normal otherwise."
} + " Recoloring happens on this device and works with any tile server."

private fun healthConnectDescription(hc: HealthConnectSettings): String = when {
    !hc.enabled -> "Off. Nothing is shared with Health Connect."
    hc.writeTypes.isEmpty() -> "On, but no data types are selected."
    else -> "Sharing " + HealthDataType.entries.filter { it in hc.writeTypes }.joinToString { it.label.lowercase() } +
        if (hc.autoSync) ", automatically." else ", when you sync an activity."
}

private fun providerDescription(settings: AppSettings, playServicesAvailable: Boolean): String = when {
    settings.locationProvider == LocationProviderType.PLATFORM ->
        "Android's built-in LocationManager. Works on every device without Google services; " +
            "first fix may take longer and it can use a bit more battery."
    playServicesAvailable ->
        "Google Play Services fused location. Faster fixes and better battery use by combining GPS, Wi-Fi and " +
            "cell data; requires Google Play Services."
    else -> "Google Play Services is not available on this device, so Android's LocationManager is used instead."
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
}

@Composable
private fun Description(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun <T> ChoiceSetting(
    title: String,
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    label: (T) -> String,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            options.forEachIndexed { index, option ->
                SegmentedButton(
                    selected = option == selected,
                    onClick = { onSelect(option) },
                    shape = SegmentedButtonDefaults.itemShape(index, options.size),
                ) { Text(label(option), maxLines = 1) }
            }
        }
    }
}

/** A setting with too many options for segmented buttons. */
@Composable
private fun <T> DropdownSetting(
    title: String,
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    label: (T) -> String,
) {
    var expanded by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Box {
            OutlinedButton(onClick = { expanded = true }) {
                Text(label(selected), maxLines = 1)
                Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                for (option in options) {
                    DropdownMenuItem(
                        text = { Text(label(option)) },
                        onClick = {
                            expanded = false
                            onSelect(option)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SwitchSetting(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

/**
 * Commits when focus leaves the field or Done is pressed; invalid input reverts to [value] with a
 * message. Clearing the field or pressing reset restores [default].
 */
@Composable
private fun UrlField(label: String, value: String, default: String, onCommit: (String) -> Boolean) {
    var text by remember(value) { mutableStateOf(value) }
    val focusManager = LocalFocusManager.current
    val context = LocalContext.current
    OutlinedTextField(
        value = text,
        onValueChange = { text = it },
        label = { Text(label) },
        singleLine = true,
        trailingIcon = if (value != default) {
            {
                IconButton(onClick = {
                    text = default
                    onCommit(default)
                }) { Icon(Icons.Filled.Restore, contentDescription = "Reset to default") }
            }
        } else {
            null
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
        modifier = Modifier.fillMaxWidth().onFocusChanged {
            if (it.isFocused || text == value) return@onFocusChanged
            if (!onCommit(text)) {
                text = value
                Toast.makeText(context, "Invalid URL, kept the previous one", Toast.LENGTH_SHORT).show()
            } else if (text.isBlank()) {
                text = default
            }
        },
    )
}

/** Commits when focus leaves the field or Done is pressed; invalid input reverts to [value]. */
@Composable
private fun NumberField(
    label: String,
    value: String,
    suffix: String?,
    decimal: Boolean,
    onCommit: (String) -> Boolean,
    modifier: Modifier = Modifier,
) {
    var text by remember(value) { mutableStateOf(value) }
    val focusManager = LocalFocusManager.current
    OutlinedTextField(
        value = text,
        onValueChange = { text = it },
        label = { Text(label) },
        suffix = suffix?.let { { Text(it) } },
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number,
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
        modifier = modifier.onFocusChanged {
            if (!it.isFocused && text != value && !onCommit(text)) text = value
        },
    )
}

/** A 5 km morning run following a route, for the activity list preview. */
private val SAMPLE_ACTIVITY = ActivityEntity(
    id = 0,
    type = ActivityType.RUN,
    startTime = java.time.LocalDate.now().atTime(7, 30).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli(),
    endTime = java.time.LocalDate.now().atTime(8, 2).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli(),
    durationMs = 32 * 60_000L,
    distanceMeters = 5_200.0,
    steps = 5_400,
    calories = 410.0,
    routeId = 1,
)
