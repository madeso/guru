package com.madeso.guru.ui.settings

import android.Manifest
import android.widget.Toast
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.madeso.guru.ui.common.SensorDiagnosticsPanel
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.automirrored.filled.DirectionsBike
import androidx.compose.material.icons.automirrored.filled.EventNote
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.ListItem
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import com.madeso.guru.ui.common.BackTopBar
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
import com.madeso.guru.domain.BodyProfile
import com.madeso.guru.domain.Formatters
import com.madeso.guru.domain.GhostMode
import com.madeso.guru.domain.HealthDataType
import com.madeso.guru.domain.HomeAgain
import com.madeso.guru.domain.HomeAgainAction
import com.madeso.guru.domain.MapColors
import com.madeso.guru.domain.ServerUrls
import com.madeso.guru.domain.Sex
import com.madeso.guru.domain.UnitSystem
import com.madeso.guru.domain.WeekStart
import com.madeso.guru.heartrate.BluetoothPermissions
import com.madeso.guru.heartrate.hasBluetoothPermissions
import com.madeso.guru.location.hasLocationPermission
import com.madeso.guru.ui.common.TitleTopBar
import com.madeso.guru.ui.common.icon
import com.madeso.guru.ui.common.plural
import com.madeso.guru.ui.health.HealthConnectDeleteChoice
import com.madeso.guru.ui.health.removesFromHealthConnect
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.launch

/** A settings sub-screen, opened from the category list on [SettingsScreen]. */
enum class SettingsSection(val id: String, val title: String) {
    GENERAL("general", "General"),
    CALENDAR("calendar", "Activities and calendar"),
    MAPS("maps", "Maps"),
    PROFILE("profile", "Profile"),
    TRACKING("tracking", "GPS and tracking"),
    HEART_RATE("heart-rate", "Heart rate sensor"),
    HOME_AGAIN("home-again", "Home again"),
    WEATHER("weather", "Weather"),
    VOICE("voice", "Voice"),
    DATA("data", "Export and delete"),
    ;

    companion object {
        fun fromId(id: String?): SettingsSection = entries.firstOrNull { it.id == id } ?: GENERAL
    }
}

/** The Settings tab: a compact list of categories, each opening its own screen. */
@Composable
fun SettingsScreen(
    onOpenSection: (SettingsSection) -> Unit,
    onOpenGear: () -> Unit,
    onOpenPresets: () -> Unit,
    onOpenIntervals: () -> Unit,
    onOpenPlans: () -> Unit,
    onOpenHealthConnect: () -> Unit,
    onOpenTroubleshooting: () -> Unit,
    viewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.Factory),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val errorCount by viewModel.errorCount.collectAsStateWithLifecycle()

    Scaffold(topBar = { TitleTopBar("Settings") }) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState())) {
            SettingsGroup("App")
            SettingsEntry(
                Icons.Filled.Tune,
                SettingsSection.GENERAL.title,
                listOf(
                    if (settings.units == UnitSystem.METRIC) "Metric" else "Imperial",
                    "${settings.themeMode.label.lowercase()} theme",
                    "opens on ${settings.startScreen.label}",
                ).joinToString(", "),
            ) { onOpenSection(SettingsSection.GENERAL) }
            SettingsEntry(
                Icons.Filled.CalendarMonth,
                SettingsSection.CALENDAR.title,
                "List, map or calendar, recent weeks, ghost activities",
            ) { onOpenSection(SettingsSection.CALENDAR) }
            SettingsEntry(
                Icons.Filled.Map,
                SettingsSection.MAPS.title,
                if (settings.mapStyle == MapStyle.SIMPLE) {
                    "Simple offline map"
                } else {
                    "${settings.tileProvider.name}, ${settings.mapColors.label.lowercase()} colors, offline maps"
                },
            ) { onOpenSection(SettingsSection.MAPS) }
            SettingsEntry(Icons.Filled.Person, SettingsSection.PROFILE.title, profileSummary(settings)) {
                onOpenSection(SettingsSection.PROFILE)
            }

            SettingsGroup("Tracking")
            SettingsEntry(
                Icons.Filled.GpsFixed,
                SettingsSection.TRACKING.title,
                "${settings.locationProvider.label}, ${settings.gpsAccuracy.label.lowercase()} accuracy, " +
                    "every ${settings.gpsIntervalSeconds} s",
            ) { onOpenSection(SettingsSection.TRACKING) }
            SettingsEntry(
                Icons.Filled.Favorite,
                SettingsSection.HEART_RATE.title,
                if (!viewModel.heartRateSupported) {
                    "Not supported on this device"
                } else {
                    settings.heartRateSensor?.name ?: "No sensor paired"
                },
            ) { onOpenSection(SettingsSection.HEART_RATE) }
            SettingsEntry(
                Icons.Filled.Home,
                SettingsSection.HOME_AGAIN.title,
                when {
                    !settings.homeAgainEnabled -> "Off"
                    settings.homeWifis.isEmpty() -> "On, but no home Wi-Fi chosen yet"
                    else -> "On, home Wi-Fi: ${settings.homeWifis.joinToString()}"
                },
            ) { onOpenSection(SettingsSection.HOME_AGAIN) }
            SettingsEntry(
                Icons.Filled.WbSunny,
                SettingsSection.WEATHER.title,
                if (settings.weatherEnabled) "Looked up on Open-Meteo after each activity" else "Off, nothing is sent",
            ) { onOpenSection(SettingsSection.WEATHER) }

            SettingsGroup("Training")
            SettingsEntry(Icons.AutoMirrored.Filled.DirectionsBike, "Gear", "Shoes, bikes and other equipment", onOpenGear)
            SettingsEntry(Icons.Filled.Timer, "Intervals", "Programs such as run 4 minutes, walk 90 seconds", onOpenIntervals)
            SettingsEntry(
                Icons.Filled.RecordVoiceOver,
                SettingsSection.VOICE.title,
                if (settings.intervalVoice) "Speech rate, test, what intervals say" else "Intervals don't speak; speech rate, test",
            ) { onOpenSection(SettingsSection.VOICE) }
            SettingsEntry(Icons.AutoMirrored.Filled.EventNote, "Training plans", "Weeks of workouts, such as a beginner 5K", onOpenPlans)
            SettingsEntry(Icons.Filled.PlayCircle, "Start presets", "Activity type, route and gear to start with", onOpenPresets)

            SettingsGroup("Sharing and data")
            SettingsEntry(
                Icons.Filled.HealthAndSafety,
                "Health Connect",
                healthConnectDescription(settings.healthConnect),
                onOpenHealthConnect,
            )
            SettingsEntry(Icons.Filled.Storage, SettingsSection.DATA.title, "Export all activities as GPX, delete all data") {
                onOpenSection(SettingsSection.DATA)
            }
            SettingsEntry(
                Icons.Filled.BugReport,
                "Error log",
                if (errorCount == 0) "No errors recorded" else plural(errorCount, "error", "errors") + " recorded",
                onOpenTroubleshooting,
            )
        }
    }
}

@Composable
private fun SettingsGroup(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
    )
}

@Composable
private fun SettingsEntry(icon: ImageVector, title: String, summary: String, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(summary, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        leadingContent = { Icon(icon, contentDescription = null) },
        modifier = Modifier.clickable(onClick = onClick),
    )
}

private fun profileSummary(settings: AppSettings): String {
    val parts = listOfNotNull(
        settings.weightKg?.let { Formatters.weight(it, settings.units) + " " + Formatters.weightUnitLabel(settings.units) },
        settings.birthYear?.let { "born $it" },
        settings.sex?.label,
    )
    return if (parts.isEmpty()) "Weight, birth year and sex, for calorie estimates" else parts.joinToString(", ")
}

/** One category of settings, opened from [SettingsScreen]. */
@Composable
fun SettingsSectionScreen(
    section: SettingsSection,
    onBack: () -> Unit,
    onOpenMapProviders: () -> Unit,
    onOpenOfflineMaps: () -> Unit,
    viewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.Factory),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val isTracking by viewModel.isTracking.collectAsStateWithLifecycle()
    Scaffold(topBar = { BackTopBar(section.title, onBack) }) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            when (section) {
                SettingsSection.GENERAL -> GeneralSettings(settings, viewModel)
                SettingsSection.CALENDAR -> CalendarSettings(settings, viewModel)
                SettingsSection.MAPS -> MapSettings(settings, viewModel, onOpenMapProviders, onOpenOfflineMaps)
                SettingsSection.PROFILE -> ProfileSettings(settings, viewModel)
                SettingsSection.TRACKING -> TrackingSettings(settings, viewModel, isTracking)
                SettingsSection.HEART_RATE -> HeartRateSettings(settings, viewModel, isTracking)
                SettingsSection.HOME_AGAIN -> HomeAgainSettings(settings, viewModel)
                SettingsSection.WEATHER -> WeatherSettings(settings, viewModel)
                SettingsSection.VOICE -> VoiceSettings(settings, viewModel)
                SettingsSection.DATA -> DataSettings(settings, viewModel, isTracking)
            }
        }
    }
}

@Composable
private fun GeneralSettings(settings: AppSettings, viewModel: SettingsViewModel) {
    ChoiceSetting("Units", UnitSystem.entries, settings.units, viewModel::setUnits) {
        if (it == UnitSystem.METRIC) "Metric" else "Imperial"
    }
    ChoiceSetting("Theme", ThemeMode.entries, settings.themeMode, viewModel::setThemeMode) { it.label }
    ChoiceSetting("Week starts on", WeekStart.entries, settings.effectiveWeekStart(), viewModel::setWeekStart) { it.label }
    Description(
        if (settings.weekStart == null) {
            "Until you choose, it follows your phone's region."
        } else {
            "Weeks run ${settings.effectiveWeekStart().firstDay.getDisplayName(TextStyle.FULL, Locale.ENGLISH)} to " +
                "${settings.effectiveWeekStart().lastDay.getDisplayName(TextStyle.FULL, Locale.ENGLISH)}."
        },
    )
    SwitchSetting("Show week numbers in statistics", settings.statsWeekNumbers, viewModel::setStatsWeekNumbers)
    Description(
        "ISO weeks when weeks start on Monday, and US weeks (week 1 holds 1 January) when they start on Sunday.",
    )

    HorizontalDivider()
    DropdownSetting("Start screen", StartScreen.entries, settings.startScreen, viewModel::setStartScreen) { it.label }
    SwitchSetting("Open Track while recording", settings.trackWhileRecording, viewModel::setTrackWhileRecording)
    Description(
        if (settings.trackWhileRecording) {
            "While an activity is being recorded, Guru opens on Track instead of the start screen."
        } else {
            "Guru always opens on the start screen, even while an activity is being recorded."
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CalendarSettings(settings: AppSettings, viewModel: SettingsViewModel) {
    ChoiceSetting("Activities open as", CollectionView.entries, settings.activitiesView, viewModel::setActivitiesView) { it.label }
    ChoiceSetting(
        "Routes open as",
        listOf(CollectionView.LIST, CollectionView.MAP),
        settings.routesView,
        viewModel::setRoutesView,
    ) { it.label }
    Description("Switch views any time from the menu on those tabs.")

    HorizontalDivider()
    SectionTitle("Calendar")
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
    SwitchSetting("Show week numbers", settings.calendarWeekNumbers, viewModel::setCalendarWeekNumbers)
    Description("Numbered as in statistics: ISO weeks when weeks start on Monday, US numbering when they start on Sunday.")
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
}

@Composable
private fun MapSettings(
    settings: AppSettings,
    viewModel: SettingsViewModel,
    onOpenMapProviders: () -> Unit,
    onOpenOfflineMaps: () -> Unit,
) {
    ChoiceSetting("Map", MapStyle.entries, settings.mapStyle, viewModel::setMapStyle) { it.label }
    Description(
        if (settings.mapStyle == MapStyle.SIMPLE) {
            "Draws the route offline without map tiles."
        } else {
            "Shows the route on OpenStreetMap. Tiles are downloaded over the internet and cached."
        },
    )

    HorizontalDivider()
    SectionTitle("OpenStreetMap")
    Text(settings.tileProvider.name, style = MaterialTheme.typography.bodyLarge)
    Description(
        settings.tileProvider.description.ifBlank { "Your own tile server. Check its usage policy before using it." } +
            " Shown on the map: " + settings.tileProvider.attribution.ifBlank { "no attribution" } + ".",
    )
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedButton(onClick = onOpenMapProviders, modifier = Modifier.weight(1f)) { Text("Map providers") }
        OutlinedButton(onClick = onOpenOfflineMaps, modifier = Modifier.weight(1f)) { Text("Offline maps") }
    }
    Description(
        "Pick a tile server, edit one or add your own; built-in providers don't need an API key. Load map tiles: " +
            "${settings.mapDataMode.label.lowercase()}. Offline maps downloads areas, imports map files and manages map data.",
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
}

@Composable
private fun ProfileSettings(settings: AppSettings, viewModel: SettingsViewModel) {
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
}

@Composable
private fun TrackingSettings(settings: AppSettings, viewModel: SettingsViewModel, isTracking: Boolean) {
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
    SwitchSetting("Keep screen on while tracking", settings.keepScreenOn, viewModel::setKeepScreenOn)
    SwitchSetting("Rotate map to direction of travel", settings.rotateMap, viewModel::setRotateMap)
    Description(
        if (settings.rotateMap) {
            "While tracking, the map turns so the way you're moving points up. An arrow shows where north is."
        } else {
            "The tracking map keeps north up."
        },
    )
}

@Composable
private fun HeartRateSettings(settings: AppSettings, viewModel: SettingsViewModel, isTracking: Boolean) {
    if (!viewModel.heartRateSupported) {
        Description("This device does not support Bluetooth LE heart rate sensors.")
        return
    }
    val context = LocalContext.current
    var showScan by remember { mutableStateOf(false) }
    val bluetoothPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        if (context.hasBluetoothPermissions()) {
            showScan = true
        } else {
            Toast.makeText(context, "Bluetooth permission is required to find sensors", Toast.LENGTH_SHORT).show()
        }
    }

    val sensor = settings.heartRateSensor
    Text(sensor?.name ?: "No sensor paired", style = MaterialTheme.typography.bodyLarge)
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

    if (sensor != null) {
        // Connected while this page is shown, so the details below are live.
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        LaunchedEffect(sensor.name, lifecycle) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.watchSensor(sensor) }
        }
        val diagnostics by viewModel.sensorDiagnostics.collectAsStateWithLifecycle()
        HorizontalDivider()
        SensorDiagnosticsPanel(diagnostics)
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
}

@Composable
private fun HomeAgainSettings(settings: AppSettings, viewModel: SettingsViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var editHomeWifi by remember { mutableStateOf(false) }
    fun useCurrentWifi() {
        scope.launch {
            val name = viewModel.addCurrentWifiAsHome()
            Toast.makeText(
                context,
                name?.let { "Added $it as a home" }
                    ?: "No Wi-Fi name found. Connect to the network and make sure Location is on.",
                Toast.LENGTH_LONG,
            ).show()
        }
    }
    // Android only reveals the Wi-Fi name with the location permission.
    val wifiPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) useCurrentWifi() else Toast.makeText(context, "Location permission is needed to read the Wi-Fi name", Toast.LENGTH_LONG).show()
    }

    SwitchSetting("React when I get home", settings.homeAgainEnabled, viewModel::setHomeAgainEnabled)
    Description(
        "When your phone joins one of your home Wi-Fi networks, once the activity has been tracked for the time " +
            "below, Guru ${settings.homeAgainAction.description}. Starting at home doesn't trigger it right away. " +
            "The network names stay on this phone.",
    )
    if (settings.homeAgainEnabled) {
        SectionTitle("Homes")
        if (settings.homeWifis.isEmpty()) {
            Text(
                "No home Wi-Fi chosen yet",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.error,
            )
        }
        for (home in settings.homeWifis) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Wifi, contentDescription = null, Modifier.padding(end = 12.dp))
                Text(home, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                IconButton(onClick = { viewModel.removeHomeWifi(home) }) {
                    Icon(Icons.Filled.Delete, contentDescription = "Remove $home")
                }
            }
        }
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
            ) { Text("Add current Wi-Fi") }
            OutlinedButton(onClick = { editHomeWifi = true }, modifier = Modifier.weight(1f)) { Text("Enter name") }
        }
        Description(
            "Add every place you finish at, such as home, a cabin or work. Location must be on for Android to " +
                "tell Guru the Wi-Fi name.",
        )
        HorizontalDivider()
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
        Description("Paused time doesn't count.")
    }

    if (editHomeWifi) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { editHomeWifi = false },
            title = { Text("Add home Wi-Fi") },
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
                    viewModel.addHomeWifi(name)
                    editHomeWifi = false
                }, enabled = HomeAgain.normalizeSsid(name) != null) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { editHomeWifi = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun WeatherSettings(settings: AppSettings, viewModel: SettingsViewModel) {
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
}

@Composable
private fun DataSettings(settings: AppSettings, viewModel: SettingsViewModel, isTracking: Boolean) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var confirmDeleteAll by remember { mutableStateOf(false) }
    val hasHealthConnectData by viewModel.hasHealthConnectData.collectAsStateWithLifecycle()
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
internal fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
}

@Composable
internal fun Description(text: String) {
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
internal fun <T> DropdownSetting(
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
internal fun SwitchSetting(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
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

