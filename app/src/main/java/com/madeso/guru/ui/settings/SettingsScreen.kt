package com.madeso.guru.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Close
import com.madeso.guru.domain.SettingsSearch
import android.Manifest
import android.widget.Toast
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.GpsOff
import androidx.compose.material.icons.filled.LibraryMusic
import com.madeso.guru.domain.Encouragement
import com.madeso.guru.tracking.AlertNotifications
import com.madeso.guru.ui.common.TestIconButton
import com.madeso.guru.ui.common.TestKind
import com.madeso.guru.ui.common.rememberNotificationTester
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
import androidx.compose.material3.Checkbox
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
import com.madeso.guru.domain.HomeAgainNotify
import com.madeso.guru.domain.HomeAgainTrigger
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
import androidx.compose.material.icons.filled.Category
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
    GPS_ALERTS("gps-alerts", "GPS signal alerts"),
    ROUTE_GUIDANCE("route-guidance", "Route guidance"),
    WEATHER("weather", "Weather"),
    VOICE("voice", "Voice"),
    GOALS("goals", "Goals"),
    ENCOURAGEMENT("encouragement", "Encouragement"),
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
    onOpenTimeEstimates: () -> Unit,
    onOpenActivityTypes: () -> Unit,
    onOpenTypeMapping: () -> Unit,
    onOpenPresets: () -> Unit,
    onOpenIntervals: () -> Unit,
    onOpenPlans: () -> Unit,
    onOpenHealthConnect: () -> Unit,
    onOpenTroubleshooting: () -> Unit,
    onOpenMelodies: () -> Unit,
    viewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.Factory),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val errorCount by viewModel.errorCount.collectAsStateWithLifecycle()

    var query by rememberSaveable { mutableStateOf("") }
    BackHandler(enabled = query.isNotEmpty()) { query = "" }
    fun open(target: SettingsTarget) = when (target) {
        is SettingsTarget.Section -> onOpenSection(target.section)
        SettingsTarget.Gear -> onOpenGear()
        SettingsTarget.TimeEstimates -> onOpenTimeEstimates()
        SettingsTarget.ActivityTypes -> onOpenActivityTypes()
        SettingsTarget.TypeMapping -> onOpenTypeMapping()
        SettingsTarget.Intervals -> onOpenIntervals()
        SettingsTarget.Plans -> onOpenPlans()
        SettingsTarget.Presets -> onOpenPresets()
        SettingsTarget.HealthConnect -> onOpenHealthConnect()
        SettingsTarget.ErrorLog -> onOpenTroubleshooting()
        SettingsTarget.Melodies -> onOpenMelodies()
    }

    Scaffold(topBar = { TitleTopBar("Settings") }) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState())) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search settings") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = if (query.isNotEmpty()) {
                    { IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, contentDescription = "Clear search") } }
                } else {
                    null
                },
                singleLine = true,
                shape = MaterialTheme.shapes.extraLarge,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )
            if (query.isNotBlank()) {
                val results = remember(query) { SettingsSearch.search(query, SettingsIndex.entries) }
                if (results.isEmpty()) {
                    Text(
                        "No settings match \u201c${query.trim()}\u201d",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
                for (result in results) {
                    ListItem(
                        headlineContent = { Text(result.title) },
                        supportingContent = { Text(result.path, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        modifier = Modifier.clickable { open(result.value) },
                    )
                }
                return@Column
            }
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
                Icons.Filled.GpsOff,
                SettingsSection.GPS_ALERTS.title,
                if (settings.gpsAlerts.enabled) {
                    "On, lost after ${com.madeso.guru.domain.GpsAlerts.secondsLabel(settings.gpsAlerts.lostSeconds)}"
                } else {
                    "Off; a sound or speech when GPS is lost or back"
                },
            ) { onOpenSection(SettingsSection.GPS_ALERTS) }
            SettingsEntry(
                Icons.Filled.Route,
                SettingsSection.ROUTE_GUIDANCE.title,
                if (settings.routeAlerts.enabled) "On; off route, back on route and turns" else "Off; only shown on the tracking screen",
            ) { onOpenSection(SettingsSection.ROUTE_GUIDANCE) }
            SettingsEntry(
                Icons.Filled.WbSunny,
                SettingsSection.WEATHER.title,
                if (settings.weatherEnabled) "Looked up on Open-Meteo after each activity" else "Off, nothing is sent",
            ) { onOpenSection(SettingsSection.WEATHER) }

            SettingsGroup("Training")
            val types = com.madeso.guru.domain.ActivityTypes.catalog
            SettingsEntry(
                Icons.Filled.Category,
                "Activity types",
                plural(types.types.size, "type", "types") + " in " + plural(types.categories.size, "category", "categories"),
                onOpenActivityTypes,
            )
            SettingsEntry(Icons.AutoMirrored.Filled.DirectionsBike, "Gear", "Shoes, bikes and other equipment", onOpenGear)
            SettingsEntry(Icons.Filled.Schedule, "Time estimates", "Speed and breaks for how long routes take", onOpenTimeEstimates)
            SettingsEntry(Icons.Filled.Timer, "Intervals", "Programs such as run 4 minutes, walk 90 seconds", onOpenIntervals)
            SettingsEntry(
                Icons.Filled.RecordVoiceOver,
                SettingsSection.VOICE.title,
                if (settings.intervalVoice) "Speech rate, test, what intervals say, wording" else "Intervals don't speak; speech rate, test",
            ) { onOpenSection(SettingsSection.VOICE) }
            SettingsEntry(
                Icons.Filled.Flag,
                SettingsSection.GOALS.title,
                "When reached: " + settings.goalAction.label.lowercase() + if (settings.rememberGoal) ", remembered" else "",
            ) { onOpenSection(SettingsSection.GOALS) }
            SettingsEntry(
                Icons.Filled.Campaign,
                SettingsSection.ENCOURAGEMENT.title,
                if (settings.encouragementEnabled) {
                    "On, " + Encouragement.describe(settings.encouragementDistanceMeters, settings.encouragementMinutes, settings.units)
                } else {
                    "Off; spoken feedback every so far or so long"
                },
            ) { onOpenSection(SettingsSection.ENCOURAGEMENT) }
            SettingsEntry(
                Icons.Filled.LibraryMusic,
                "Melodies",
                if (settings.songs.isEmpty()) {
                    "${com.madeso.guru.domain.Songs.BUILT_IN.size} built in; make your own"
                } else {
                    "${settings.songs.size} of your own, ${com.madeso.guru.domain.Songs.BUILT_IN.size} built in"
                },
                onOpenMelodies,
            )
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
    onOpenSound: (com.madeso.guru.domain.SoundUse) -> Unit = {},
    viewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.Factory),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val isTracking by viewModel.isTracking.collectAsStateWithLifecycle()
    Scaffold(topBar = { BackTopBar(section.title, onBack) }) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            // The example map stays in view while scrolling, so every map setting can be seen as it changes.
            if (section == SettingsSection.MAPS) {
                MapSettingsExample(settings.mapStyle, Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp))
            }
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                when (section) {
                    SettingsSection.GENERAL -> GeneralSettings(settings, viewModel)
                    SettingsSection.CALENDAR -> CalendarSettings(settings, viewModel)
                    SettingsSection.MAPS -> MapSettings(settings, viewModel, onOpenMapProviders, onOpenOfflineMaps)
                    SettingsSection.PROFILE -> ProfileSettings(settings, viewModel)
                    SettingsSection.TRACKING -> TrackingSettings(settings, viewModel, isTracking)
                    SettingsSection.HEART_RATE -> HeartRateSettings(settings, viewModel, isTracking)
                    SettingsSection.HOME_AGAIN -> HomeAgainSettings(settings, viewModel) { onOpenSound(com.madeso.guru.domain.SoundUse.HOME_AGAIN) }
                    SettingsSection.GPS_ALERTS -> GpsAlertSettings(settings, viewModel, onOpenSound)
                    SettingsSection.ROUTE_GUIDANCE -> RouteGuidanceSettings(settings, viewModel, onOpenSound)
                    SettingsSection.WEATHER -> WeatherSettings(settings, viewModel)
                    SettingsSection.VOICE -> VoiceSettings(settings, viewModel) { onOpenSound(com.madeso.guru.domain.SoundUse.INTERVAL) }
                    SettingsSection.GOALS -> GoalSettings(settings, viewModel) { onOpenSound(com.madeso.guru.domain.SoundUse.GOAL) }
                    SettingsSection.ENCOURAGEMENT -> EncouragementSettings(settings, viewModel) { onOpenSound(com.madeso.guru.domain.SoundUse.ENCOURAGEMENT) }
                    SettingsSection.DATA -> DataSettings(settings, viewModel, isTracking)
                }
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
    Description("The map above shows an example activity with these settings: the route, the tracked path with a pause, and your position.")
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

    HorizontalDivider()
    SectionTitle("Line colors")
    MapLineColorSettings(settings.mapLineColors, settings.mapStyle, viewModel::setMapLineColors)
    Description(
        "Colors of the tracked path, the planned route (drawn see-through under the path) and your position with " +
            "the circle showing how accurate GPS is. Default follows the app theme and map colors.",
    )
    HorizontalDivider()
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
private fun HomeAgainSettings(settings: AppSettings, viewModel: SettingsViewModel, onOpenSound: () -> Unit = {}) {
    val context = LocalContext.current
    var editHomeWifi by remember { mutableStateOf(false) }
    var chooseNetworks by remember { mutableStateOf(false) }
    // Android only reveals Wi-Fi names (connected or scanned) with the location permission.
    val wifiPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) {
            Toast.makeText(
                context,
                "Without the location permission Android hides Wi-Fi names, so only remembered networks are listed",
                Toast.LENGTH_LONG,
            ).show()
        }
        chooseNetworks = true
    }

    SwitchSetting("React when I get home", settings.homeAgainEnabled, viewModel::setHomeAgainEnabled)
    val reaching = when (settings.homeAgainTrigger) {
        HomeAgainTrigger.CONNECTED -> "joins"
        HomeAgainTrigger.IN_RANGE -> "comes in range of"
    }
    Description(
        "When your phone $reaching one of your home Wi-Fi networks, once the activity has been tracked for the " +
            "time below, Guru ${HomeAgain.describe(settings.homeAgainAction, settings.homeAgainNotify, settings.homeAgainNotifySeconds)}. " +
            "Starting at home doesn't trigger it right away. The network names stay on this phone.",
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
                        chooseNetworks = true
                    } else {
                        wifiPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
                    }
                },
                modifier = Modifier.weight(1f),
            ) { Text("Choose network") }
            OutlinedButton(onClick = { editHomeWifi = true }, modifier = Modifier.weight(1f)) { Text("Enter name") }
        }
        Description(
            "Add every place you finish at, such as home, a cabin or work. Android doesn't let apps read the " +
                "phone's saved Wi-Fi networks, so Choose network lists the one you're on, those in range and " +
                "ones Guru has remembered. Location must be on for Android to tell Guru Wi-Fi names.",
        )
        SwitchSetting("Remember networks I connect to", settings.rememberWifis, viewModel::setRememberWifis)
        Description(
            "Keeps the names of the last ${HomeAgain.MAX_REMEMBERED} Wi-Fi networks the phone joined while Home " +
                "again was watching, on this phone only, to offer them in Choose network. Turning it off forgets them.",
        )
        HorizontalDivider()
        DropdownSetting(
            "I'm home",
            HomeAgainTrigger.entries,
            settings.homeAgainTrigger,
            viewModel::setHomeAgainTrigger,
        ) { it.label }
        Description(settings.homeAgainTrigger.description)
        CustomNumberSetting(
            title = "Stop after at least",
            options = HomeAgain.MINUTE_OPTIONS,
            selected = settings.homeAgainMinutes,
            onSelect = viewModel::setHomeAgainMinutes,
            label = { "$it min of tracking" },
            customTitle = "Minimum tracking time",
            customSuffix = "min",
            parse = HomeAgain::parseMinutes,
            invalidMessage = "Enter 1 to ${HomeAgain.MAX_MINUTES} minutes",
        )
        DropdownSetting(
            "When home",
            HomeAgainAction.CHOICES,
            settings.homeAgainAction,
            viewModel::setHomeAgainAction,
        ) { it.label }
        // Completing ends the activity, so it can't remind again; a stored "repeat" then notifies once.
        val notify = HomeAgain.effectiveNotify(settings.homeAgainAction, settings.homeAgainNotify)
        DropdownSetting(
            "Notify me",
            HomeAgainNotify.choicesFor(settings.homeAgainAction),
            notify,
            viewModel::setHomeAgainNotify,
        ) { it.labelFor(settings.homeAgainAction) }
        val testNotification = rememberNotificationTester(AlertNotifications.HOME_AGAIN_CHANNEL_ID)
        OutlinedButton(onClick = {
            testNotification {
                AlertNotifications.showHomeAgain(
                    context,
                    AlertNotifications.Summary("Run", 5_200.0, 32 * 60_000L, settings.units),
                    settings.homeWifis.firstOrNull() ?: "Home",
                    settings.homeAgainAction,
                )
            }
        }) {
            Icon(TestKind.NOTIFICATION.icon, contentDescription = null)
            Text("Test notification", Modifier.padding(start = 8.dp))
        }
        if (notify == HomeAgainNotify.REPEAT) {
            DropdownSetting(
                "Notify every",
                HomeAgain.NOTIFY_SECONDS_OPTIONS,
                settings.homeAgainNotifySeconds,
                viewModel::setHomeAgainNotifySeconds,
            ) { HomeAgain.durationLabel(it) }
            val use = com.madeso.guru.domain.SoundUse.HOME_AGAIN
            SwitchSetting(
                use.switchLabel,
                settings.homeAgainRepeatSound,
                onCheckedChange = { viewModel.setSoundOn(use, it) },
                test = TestKind.SOUND to { com.madeso.guru.sound.Sounds.play(context, settings, use) },
            )
            com.madeso.guru.ui.sound.SoundChoiceItem(settings, use, onOpenSound)
            Description(
                "The first notification on getting home plays the notification's own sound (set in Android's " +
                    "notification settings for Guru's \"Home again\" notifications). The reminders after it update " +
                    "the notification quietly and play the sound above instead.",
            )
        }
        Description(
            when {
                notify != HomeAgainNotify.REPEAT -> "Paused time doesn't count."
                settings.homeAgainAction.pauses ->
                    "Paused time doesn't count. The reminder repeats until you complete the activity, also if you resume it."
                else -> "Paused time doesn't count. The reminder repeats until you pause or complete the activity."
            },
        )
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
    if (chooseNetworks) {
        HomeWifiPickerDialog(settings, viewModel, onDismiss = { chooseNetworks = false })
    }
}

/** Picks home networks among the connected one, those in range and remembered ones. */
@Composable
private fun HomeWifiPickerDialog(settings: AppSettings, viewModel: SettingsViewModel, onDismiss: () -> Unit) {
    var connected by remember { mutableStateOf<String?>(null) }
    var looking by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        connected = viewModel.currentWifi()
        looking = false
    }
    val nearbyFlow = remember { viewModel.nearbyWifis() }
    val nearby by nearbyFlow.collectAsState(initial = emptyList())
    val choices = HomeAgain.choices(connected, nearby, settings.knownWifis, settings.homeWifis)
    var selected by remember { mutableStateOf(emptySet<String>()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose home Wi-Fi") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (choices.isEmpty()) {
                    Text(
                        if (looking) "Looking for networks…" else "No networks found yet. Turn on Wi-Fi and Location, or enter the name.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                for (choice in choices) {
                    val checked = choice.isHome || choice.name in selected
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !choice.isHome) {
                                selected = if (choice.name in selected) selected - choice.name else selected + choice.name
                            }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = checked, onCheckedChange = null, enabled = !choice.isHome)
                        Column(Modifier.padding(start = 12.dp)) {
                            Text(choice.name, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                listOfNotNull(
                                    "Connected now".takeIf { choice.connected },
                                    "In range".takeIf { choice.inRange && !choice.connected },
                                    "Connected before".takeIf { choice.remembered && !choice.connected },
                                    "Already a home".takeIf { choice.isHome },
                                ).joinToString(" • "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                Text(
                    "Android doesn't share the phone's saved networks with apps." +
                        if (settings.rememberWifis) {
                            " Guru remembers the last ${HomeAgain.MAX_REMEMBERED} networks it saw the phone connect to."
                        } else {
                            " Turn on Remember networks I connect to, to have Guru list networks you joined before."
                        },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
                if (settings.knownWifis.isNotEmpty()) {
                    TextButton(onClick = viewModel::forgetKnownWifis) { Text("Forget remembered networks") }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                viewModel.addHomeWifis(selected)
                onDismiss()
            }, enabled = selected.isNotEmpty()) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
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

/**
 * A dropdown of suggested [options] plus "Custom…", which asks for any value [parse] accepts. A selected
 * value that isn't one of the suggestions is listed as well, so it stays visible and choosable.
 */
@Composable
internal fun <T> CustomNumberSetting(
    title: String,
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    label: (T) -> String,
    customTitle: String,
    customSuffix: String,
    parse: (String) -> T?,
    invalidMessage: String,
    customText: (T) -> String = { it.toString() },
    decimal: Boolean = false,
) {
    var expanded by remember { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf(false) }
    val shown = if (selected in options) options else options + selected
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Box {
            OutlinedButton(onClick = { expanded = true }) {
                Text(label(selected), maxLines = 1)
                Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                for (option in shown) {
                    DropdownMenuItem(
                        text = { Text(label(option)) },
                        onClick = {
                            expanded = false
                            onSelect(option)
                        },
                    )
                }
                DropdownMenuItem(
                    text = { Text("Custom…") },
                    onClick = {
                        expanded = false
                        editing = true
                    },
                )
            }
        }
    }
    if (editing) {
        var text by rememberSaveable { mutableStateOf(customText(selected)) }
        val value = parse(text)
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text(customTitle) },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    suffix = { Text(customSuffix) },
                    singleLine = true,
                    isError = value == null,
                    supportingText = if (value == null) {
                        { Text(invalidMessage) }
                    } else {
                        null
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    value?.let(onSelect)
                    editing = false
                }, enabled = value != null) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editing = false }) { Text("Cancel") } },
        )
    }
}

@Composable
internal fun SwitchSetting(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) =
    SwitchSetting(title, checked, onCheckedChange = onCheckedChange, test = null)

/** A switch with a button that tries the notification or sound out, also while it is off, so the user can decide. */
@Composable
internal fun SwitchSetting(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    test: Pair<TestKind, () -> Unit>?,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        test?.let { (kind, onTest) -> TestIconButton(kind, "Test: $title", onTest) }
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

