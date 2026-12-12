package com.madeso.guru.ui

import com.madeso.guru.ui.duplicates.DuplicateCompareScreen
import com.madeso.guru.ui.duplicates.DuplicateCompareViewModel
import android.net.Uri
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.madeso.guru.data.settings.StartScreen
import com.madeso.guru.data.settings.StartTarget
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.madeso.guru.domain.DisplayIcon
import com.madeso.guru.ui.activities.ActivitiesScreen
import com.madeso.guru.ui.activities.ActivityDisplayScreen
import com.madeso.guru.ui.detail.ActivityEditScreen
import com.madeso.guru.ui.detail.ActivityMapScreen
import com.madeso.guru.ui.detail.DetailScreen
import com.madeso.guru.ui.detail.DetailViewModel
import com.madeso.guru.ui.detail.TrackEditScreen
import com.madeso.guru.ui.gear.GearScreen
import com.madeso.guru.ui.estimates.TimeEstimatesScreen
import com.madeso.guru.ui.routes.RouteMatchesScreen
import com.madeso.guru.ui.routes.RouteMatchMapScreen
import com.madeso.guru.ui.routes.RouteMatchesViewModel
import com.madeso.guru.ui.health.HealthConnectScreen
import com.madeso.guru.ui.types.ActivityTypeEditorScreen
import com.madeso.guru.ui.types.ActivityTypeEditorViewModel
import com.madeso.guru.ui.types.ActivityTypesScreen
import com.madeso.guru.ui.types.HealthTypeMappingScreen
import com.madeso.guru.ui.icons.DisplayIconPickerArgs
import com.madeso.guru.ui.icons.DisplayIconPickerScreen
import com.madeso.guru.ui.icons.rememberDisplayIconPick
import com.madeso.guru.ui.icons.returnPickedDisplayIcon
import com.madeso.guru.ui.intervals.IntervalEditorScreen
import com.madeso.guru.ui.estimates.TimeEstimateBreakScreen
import com.madeso.guru.ui.estimates.TimeEstimateEditorViewModel
import com.madeso.guru.ui.estimates.TimeEstimateProfileScreen
import com.madeso.guru.ui.intervals.IntervalEditorViewModel
import com.madeso.guru.ui.intervals.IntervalSectionScreen
import com.madeso.guru.ui.intervals.IntervalTypesScreen
import com.madeso.guru.ui.intervals.IntervalsScreen
import com.madeso.guru.ui.offline.DownloadAreaScreen
import com.madeso.guru.ui.offline.OfflineMapsScreen
import com.madeso.guru.ui.plans.PlanEventEditorScreen
import com.madeso.guru.ui.plans.PlanEventEditorViewModel
import com.madeso.guru.ui.plans.PlanExportScreen
import com.madeso.guru.ui.plans.PlanExportViewModel
import com.madeso.guru.ui.plans.PlanImportScreen
import com.madeso.guru.ui.plans.PlanScreen
import com.madeso.guru.ui.plans.PlanViewModel
import com.madeso.guru.ui.plans.PlansScreen
import com.madeso.guru.ui.settings.MapProvidersScreen
import com.madeso.guru.ui.health.HealthPrivacyScreen
import com.madeso.guru.ui.health.HealthSharingScreen
import com.madeso.guru.ui.health.HealthImportScreen
import com.madeso.guru.ui.health.HealthImportViewModel
import com.madeso.guru.ui.routes.RoutePlannerScreen
import com.madeso.guru.ui.routes.RouteMapScreen
import com.madeso.guru.ui.routes.RoutePreviewScreen
import com.madeso.guru.ui.routes.RoutePreviewViewModel
import com.madeso.guru.ui.routes.RoutePlannerViewModel
import com.madeso.guru.ui.routes.RoutesScreen
import com.madeso.guru.ui.settings.SettingsScreen
import com.madeso.guru.ui.settings.SettingsSection
import com.madeso.guru.ui.settings.SettingsSectionScreen
import com.madeso.guru.ui.presets.PresetEditorScreen
import com.madeso.guru.ui.presets.PresetEditorViewModel
import com.madeso.guru.ui.presets.PresetsScreen
import com.madeso.guru.ui.sound.AlertSoundScreen
import com.madeso.guru.ui.sound.MelodiesScreen
import com.madeso.guru.ui.sound.MelodyEditorScreen
import com.madeso.guru.ui.sound.MelodySongScreen
import com.madeso.guru.ui.sound.MelodyTrackScreen
import com.madeso.guru.ui.sound.MelodyEditorViewModel
import com.madeso.guru.ui.stats.StatsScreen
import com.madeso.guru.ui.sync.SyncHistoryScreen
import com.madeso.guru.ui.sync.SyncRunScreen
import com.madeso.guru.ui.sync.SyncRunViewModel
import com.madeso.guru.domain.ActivityType
import com.madeso.guru.domain.StartPresets
import com.madeso.guru.domain.ActivityGoals
import com.madeso.guru.domain.StartSelection
import com.madeso.guru.ui.transfer.ActivityExportScreen
import com.madeso.guru.ui.transfer.ActivityExportViewModel
import com.madeso.guru.ui.transfer.ActivityImportScreen
import com.madeso.guru.ui.track.ActivityTypePickerScreen
import com.madeso.guru.ui.track.StartOptionsScreen
import com.madeso.guru.ui.track.TrackScreen
import com.madeso.guru.ui.track.TrackViewModel
import com.madeso.guru.ui.track.rememberActivityTypePick
import com.madeso.guru.ui.track.returnPickedActivityType
import com.madeso.guru.ui.troubleshooting.TroubleshootingScreen

object Routes {
    const val TRACK = "track"

    /** Every start option, editing the view model of the [TRACK] entry below it. */
    const val START_OPTIONS = "track/options"
    const val ACTIVITIES = "activities"
    const val SETTINGS = "settings"
    const val ARG_SECTION = "section"
    const val SETTINGS_SECTION = "settings/{$ARG_SECTION}"
    fun settingsSection(section: SettingsSection) = "settings/${section.id}"
    const val STATS = "stats"
    const val PRESETS = "presets"
    const val PRESET_EDITOR = "preset/edit?" +
        "${PresetEditorViewModel.ARG_ID}={${PresetEditorViewModel.ARG_ID}}&" +
        "${PresetEditorViewModel.ARG_TYPE}={${PresetEditorViewModel.ARG_TYPE}}&" +
        "${PresetEditorViewModel.ARG_ROUTE}={${PresetEditorViewModel.ARG_ROUTE}}&" +
        "${PresetEditorViewModel.ARG_GEAR}={${PresetEditorViewModel.ARG_GEAR}}&" +
        "${PresetEditorViewModel.ARG_INTERVAL}={${PresetEditorViewModel.ARG_INTERVAL}}&" +
        "${PresetEditorViewModel.ARG_GOAL}={${PresetEditorViewModel.ARG_GOAL}}"
    const val ROUTES = "routes"
    const val GEAR = "gear"
    const val TIME_ESTIMATES = "time-estimates"
    const val TIME_ESTIMATE_EDITOR = "time-estimates/edit?${TimeEstimateEditorViewModel.ARG_ID}={${TimeEstimateEditorViewModel.ARG_ID}}"
    fun editTimeEstimate(id: Long) = "time-estimates/edit?${TimeEstimateEditorViewModel.ARG_ID}=$id"

    /** A break of the profile open in [TIME_ESTIMATE_EDITOR], which it shares the editor's view model with. */
    const val TIME_ESTIMATE_BREAK = "time-estimates/break?key={key}"
    const val ACTIVITY_TYPES = "activity-types"
    const val ACTIVITY_TYPE_EDITOR = "activity-types/edit?${ActivityTypeEditorViewModel.ARG_KEY}={${ActivityTypeEditorViewModel.ARG_KEY}}"
    fun activityTypeEditor(key: String?) = "activity-types/edit" + (key?.let { "?${ActivityTypeEditorViewModel.ARG_KEY}=${android.net.Uri.encode(it)}" } ?: "")
    const val HEALTH_TYPE_MAP = "health-connect/types"
    const val MAP_PROVIDERS = "map-providers"
    const val ARG_SOUND_USE = "use"
    const val SOUND = "sound/{$ARG_SOUND_USE}"
    fun sound(use: com.madeso.guru.domain.SoundUse) = "sound/${use.id}"
    const val MELODIES = "melodies"
    const val MELODY_EDITOR = "melody?${MelodyEditorViewModel.ARG_ID}={${MelodyEditorViewModel.ARG_ID}}&" +
        "${MelodyEditorViewModel.ARG_FOR}={${MelodyEditorViewModel.ARG_FOR}}"

    /** The melody editor for [id]; null for a new melody. */
    const val MELODY_SONG = "melody/song"
    const val MELODY_TRACK = "melody/track?index={index}"
    fun melodyTrack(index: Int) = "melody/track?index=$index"
    /** A new melody ([id] null) or a copy of a built-in one made from [forUse]'s sound screen becomes its melody. */
    fun editMelody(id: String?, forUse: com.madeso.guru.domain.SoundUse? = null) =
        "melody?${MelodyEditorViewModel.ARG_ID}=" + android.net.Uri.encode(id.orEmpty()) +
            "&${MelodyEditorViewModel.ARG_FOR}=" + forUse?.id.orEmpty()
    const val OFFLINE_MAPS = "offline-maps"
    const val INTERVALS = "intervals"
    const val INTERVAL_TYPES = "intervals/types"
    const val INTERVAL_EDITOR = "intervals/edit?${IntervalEditorViewModel.ARG_ID}={${IntervalEditorViewModel.ARG_ID}}&" +
        "${IntervalEditorViewModel.ARG_HIDDEN}={${IntervalEditorViewModel.ARG_HIDDEN}}&" +
        "${IntervalEditorViewModel.ARG_NAME}={${IntervalEditorViewModel.ARG_NAME}}"
    const val PLANS = "plans"

    /** A section of the interval open in [INTERVAL_EDITOR], which it shares the editor's view model with. */
    const val INTERVAL_SECTION = "intervals/section?key={key}"
    const val ACTIVITY_DISPLAY = "activities/display"
    const val ROUTE_DISPLAY = "routes/display"
    const val PLAN = "plan/{${PlanViewModel.ARG_ID}}"
    const val PLAN_EXPORT = "plan/{${PlanExportViewModel.ARG_ID}}/export"
    const val PLAN_IMPORT = "plan-import"
    const val PLAN_EVENT = "plan-event?${PlanEventEditorViewModel.ARG_PLAN}={${PlanEventEditorViewModel.ARG_PLAN}}&" +
        "${PlanEventEditorViewModel.ARG_EVENT}={${PlanEventEditorViewModel.ARG_EVENT}}&" +
        "${PlanEventEditorViewModel.ARG_WEEK}={${PlanEventEditorViewModel.ARG_WEEK}}"

    /** Saved state key of an interval saved in the interval editor, for the screen that opened it. */
    const val PICKED_INTERVAL = "picked_interval"
    const val DOWNLOAD_AREA = "offline-maps/download"
    const val HEALTH_CONNECT = "health-connect"
    const val HEALTH_PRIVACY = "health-connect/privacy"
    const val HEALTH_SHARING = "health-connect/sharing"
    const val HEALTH_IMPORT = "health-connect/import?${HealthImportViewModel.ARG_ALL}={${HealthImportViewModel.ARG_ALL}}"
    fun healthImport(allHistory: Boolean) = "health-connect/import?${HealthImportViewModel.ARG_ALL}=$allHistory"
    const val TROUBLESHOOTING = "troubleshooting"
    const val SYNC_HISTORY = "health-connect/history"
    const val SYNC_RUN = "health-connect/history/{${SyncRunViewModel.ARG_ID}}"
    const val DETAIL = "activity/{${DetailViewModel.ARG_ID}}"
    const val ACTIVITY_MAP = "activity/{${DetailViewModel.ARG_ID}}/map"
    const val ACTIVITY_EDIT = "activity/{${DetailViewModel.ARG_ID}}/edit"
    const val TRACK_EDIT = "activity/{${DetailViewModel.ARG_ID}}/track"
    const val ACTIVITY_EXPORT = "activity/{${ActivityExportViewModel.ARG_ID}}/export"
    const val ACTIVITY_IMPORT = "activity-import"
    const val ROUTE_PREVIEW = "route-preview/{${RoutePreviewViewModel.ARG_ID}}"
    const val ROUTE_MAP = "route-preview/{${RoutePreviewViewModel.ARG_ID}}/map"
    const val ROUTE_MATCHES = "route-preview/{${RoutePreviewViewModel.ARG_ID}}/matches"

    /** A match of [ROUTE_MATCHES] on a fullscreen map, sharing the match list's view model. */
    const val ROUTE_MATCH_MAP = "route-preview/{${RoutePreviewViewModel.ARG_ID}}/matches/{${RouteMatchesViewModel.ARG_ACTIVITY}}/map"
    const val ACTIVITY_TYPE_PICKER = "activity-type?selected={selected}"
    const val ARG_SELECTED_TYPE = "selected"
    const val PLANNER = "route?${RoutePlannerViewModel.ARG_ID}={${RoutePlannerViewModel.ARG_ID}}"

    fun detail(id: Long) = "activity/$id"
    const val DUPLICATE_COMPARE = "duplicates/{${DuplicateCompareViewModel.ARG_FIRST}}/{${DuplicateCompareViewModel.ARG_SECOND}}"
    fun compareDuplicates(first: Long, second: Long) = "duplicates/$first/$second"
    fun forStartScreen(screen: StartScreen): String = when (screen) {
        StartScreen.TRACK, StartScreen.LAST_USED -> TRACK
        StartScreen.ROUTES -> ROUTES
        StartScreen.ACTIVITIES -> ACTIVITIES
        StartScreen.SETTINGS -> SETTINGS
        StartScreen.STATS -> STATS
        StartScreen.PRESETS -> PRESETS
    }
    fun activityMap(id: Long) = "activity/$id/map"
    fun editActivity(id: Long) = "activity/$id/edit"
    fun editTrack(id: Long) = "activity/$id/track"
    fun exportActivity(id: Long) = "activity/$id/export"
    fun routePreview(id: Long) = "route-preview/$id"
    fun routeMap(id: Long) = "route-preview/$id/map"
    fun routeMatches(id: Long) = "route-preview/$id/matches"
    fun routeMatchMap(id: Long, activityId: Long) = "route-preview/$id/matches/$activityId/map"
    fun editInterval(id: Long = 0, hidden: Boolean = false, name: String? = null) =
        "intervals/edit?${IntervalEditorViewModel.ARG_ID}=$id&${IntervalEditorViewModel.ARG_HIDDEN}=$hidden" +
            (name?.let { "&${IntervalEditorViewModel.ARG_NAME}=${Uri.encode(it)}" } ?: "")
    fun plan(id: Long) = "plan/$id"
    fun exportPlan(id: Long) = "plan/$id/export"
    fun planEvent(planId: Long, eventId: Long, week: Int) =
        "plan-event?${PlanEventEditorViewModel.ARG_PLAN}=$planId&${PlanEventEditorViewModel.ARG_EVENT}=$eventId&${PlanEventEditorViewModel.ARG_WEEK}=$week"
    fun activityTypePicker(selected: ActivityType) = "activity-type?$ARG_SELECTED_TYPE=${selected.name}"
    fun syncRun(id: Long) = "health-connect/history/$id"
    fun editPreset(id: Long) = "preset/edit?${PresetEditorViewModel.ARG_ID}=$id"

    /** Editor for a new preset prefilled with the given start options. */
    fun newPreset(selection: StartSelection? = null): String {
        val args = buildList {
            if (selection == null) return@buildList
            add("${PresetEditorViewModel.ARG_TYPE}=${Uri.encode(selection.type.name)}")
            selection.routeId?.let { add("${PresetEditorViewModel.ARG_ROUTE}=$it") }
            if (selection.gearIds.isNotEmpty()) add("${PresetEditorViewModel.ARG_GEAR}=${StartPresets.encodeGearIds(selection.gearIds)}")
            selection.intervalId?.let { add("${PresetEditorViewModel.ARG_INTERVAL}=$it") }
            selection.goal?.takeIf { it.isSet }?.let { add("${PresetEditorViewModel.ARG_GOAL}=${Uri.encode(ActivityGoals.encode(it))}") }
        }
        return "preset/edit" + if (args.isEmpty()) "" else "?" + args.joinToString("&")
    }
    fun planner(id: Long? = null) = if (id == null) "route" else "route?${RoutePlannerViewModel.ARG_ID}=$id"
}

private data class TopLevelDestination(val screen: StartScreen, val label: String, val icon: ImageVector) {
    val route: String get() = Routes.forStartScreen(screen)
}

private val TopLevelDestinations = listOf(
    TopLevelDestination(StartScreen.TRACK, "Track", Icons.Filled.PlayCircle),
    TopLevelDestination(StartScreen.ROUTES, "Routes", Icons.Filled.Route),
    TopLevelDestination(StartScreen.ACTIVITIES, "Activities", Icons.AutoMirrored.Filled.List),
    TopLevelDestination(StartScreen.SETTINGS, "Settings", Icons.Filled.Settings),
)

@Composable
fun GuruApp(
    navController: NavHostController = rememberNavController(),
    /** Where the app opens; its tab is the start destination, so Back there leaves the app. */
    startTarget: StartTarget = StartTarget(StartScreen.TRACK),
    /** Whether [StartTarget.overlay] still has to be opened (only on a fresh launch). */
    openStartOverlay: Boolean = false,
    onStartOverlayOpened: () -> Unit = {},
    /** Called when a bottom bar tab becomes the current screen. */
    onTabShown: (StartScreen) -> Unit = {},
    /** Screen to open on top of the start screen, e.g. when launched from Health Connect. */
    deepLinkRoute: String? = null,
    onDeepLinkHandled: () -> Unit = {},
) {
    LaunchedEffect(deepLinkRoute) {
        if (deepLinkRoute != null) {
            navController.navigate(deepLinkRoute) { launchSingleTop = true }
            onDeepLinkHandled()
        }
    }
    LaunchedEffect(openStartOverlay) {
        val overlay = startTarget.overlay
        if (openStartOverlay && overlay != null) {
            navController.navigate(Routes.forStartScreen(overlay)) { launchSingleTop = true }
        }
        if (openStartOverlay) onStartOverlayOpened()
    }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val currentTab = TopLevelDestinations.firstOrNull { it.route == currentDestination?.route }?.screen
    LaunchedEffect(currentTab) {
        if (currentTab != null) onTabShown(currentTab)
    }
    val showBottomBar = TopLevelDestinations.any { it.route == currentDestination?.route }

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    for (destination in TopLevelDestinations) {
                        NavigationBarItem(
                            selected = currentDestination?.hierarchy?.any { it.route == destination.route } == true,
                            onClick = {
                                navController.navigate(destination.route) {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(destination.icon, contentDescription = null) },
                            label = { Text(destination.label) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        // Screens have their own Scaffolds; consume the outer insets so they aren't applied twice.
        // The fullscreen map draws under the system bars and handles the insets itself.
        // Track draws its map behind the status bar too, but stays above the bottom bar.
        val navHostModifier = when (currentDestination?.route) {
            Routes.ACTIVITY_MAP, Routes.ROUTE_MAP, Routes.ROUTE_MATCH_MAP -> Modifier
            Routes.TRACK -> PaddingValues(bottom = padding.calculateBottomPadding()).let {
                Modifier.padding(it).consumeWindowInsets(it)
            }
            else -> Modifier.padding(padding).consumeWindowInsets(padding)
        }
        NavHost(
            navController = navController,
            startDestination = Routes.forStartScreen(startTarget.tab),
            modifier = navHostModifier,
        ) {
            composable(Routes.TRACK) { entry ->
                TrackScreen(
                    onFinished = { id -> navController.navigate(Routes.detail(id)) },
                    onOpenPresets = { navController.navigate(Routes.PRESETS) },
                    onSavePreset = { navController.navigate(Routes.newPreset(it)) },
                    typePick = rememberActivityTypePick(entry, navController, Routes::activityTypePicker),
                    onOpenIntervals = { navController.navigate(Routes.INTERVALS) },
                    onOpenPlans = { navController.navigate(Routes.PLANS) },
                    onOpenStartOptions = { navController.navigate(Routes.START_OPTIONS) },
                )
            }
            composable(Routes.START_OPTIONS) { entry ->
                // Track's entry holds the selections being made.
                val track = remember(entry) { navController.getBackStackEntry(Routes.TRACK) }
                StartOptionsScreen(
                    viewModel = viewModel(track, factory = TrackViewModel.Factory),
                    onBack = { navController.popBackStack() },
                    onOpenIntervals = { navController.navigate(Routes.INTERVALS) },
                    typePick = rememberActivityTypePick(entry, navController, Routes::activityTypePicker),
                )
            }
            composable(Routes.INTERVAL_SECTION, arguments = listOf(navArgument("key") { type = NavType.LongType; defaultValue = 0L })) { entry ->
                // The editor's entry holds the draft being edited.
                val editor = remember(entry) { navController.getBackStackEntry(Routes.INTERVAL_EDITOR) }
                IntervalSectionScreen(
                    initialKey = entry.arguments?.getLong("key") ?: 0L,
                    onBack = { navController.popBackStack() },
                    viewModel = viewModel(editor, factory = IntervalEditorViewModel.Factory),
                )
            }
            composable(Routes.PLANS) {
                PlansScreen(
                    onBack = { navController.popBackStack() },
                    onOpen = { id -> navController.navigate(Routes.plan(id)) },
                    onImport = { navController.navigate(Routes.PLAN_IMPORT) },
                )
            }
            composable(Routes.PLAN_IMPORT) {
                PlanImportScreen(
                    onBack = { navController.popBackStack() },
                    onImported = { id -> navController.navigate(Routes.plan(id)) { popUpTo(Routes.PLAN_IMPORT) { inclusive = true } } },
                )
            }
            composable(Routes.PLAN_EXPORT, arguments = listOf(navArgument(PlanExportViewModel.ARG_ID) { type = NavType.LongType })) {
                PlanExportScreen(onBack = { navController.popBackStack() })
            }
            composable(Routes.PLAN, arguments = listOf(navArgument(PlanViewModel.ARG_ID) { type = NavType.LongType })) {
                PlanScreen(
                    onBack = { navController.popBackStack() },
                    onEditEvent = { planId, eventId, week -> navController.navigate(Routes.planEvent(planId, eventId, week)) },
                    onOpenActivity = { id -> navController.navigate(Routes.detail(id)) },
                    onStarted = { navController.goToTrack() },
                    onExport = { id -> navController.navigate(Routes.exportPlan(id)) },
                )
            }
            composable(
                Routes.PLAN_EVENT,
                arguments = listOf(
                    navArgument(PlanEventEditorViewModel.ARG_PLAN) { type = NavType.LongType; defaultValue = 0L },
                    navArgument(PlanEventEditorViewModel.ARG_EVENT) { type = NavType.LongType; defaultValue = 0L },
                    navArgument(PlanEventEditorViewModel.ARG_WEEK) { type = NavType.IntType; defaultValue = 1 },
                ),
            ) { entry ->
                val pickedInterval by entry.savedStateHandle.getStateFlow<Long?>(Routes.PICKED_INTERVAL, null).collectAsStateWithLifecycle()
                PlanEventEditorScreen(
                    onDone = { navController.popBackStack() },
                    onEditInterval = { id, name -> navController.navigate(Routes.editInterval(id, hidden = true, name = name)) },
                    typePick = rememberActivityTypePick(entry, navController, Routes::activityTypePicker),
                    pickedInterval = pickedInterval,
                    onPickedIntervalConsumed = { entry.savedStateHandle[Routes.PICKED_INTERVAL] = null },
                )
            }
            composable(Routes.INTERVALS) {
                IntervalsScreen(
                    onBack = { navController.popBackStack() },
                    onOpen = { id -> navController.navigate(Routes.editInterval(id)) },
                    onNew = { navController.navigate(Routes.editInterval()) },
                    onOpenTypes = { navController.navigate(Routes.INTERVAL_TYPES) },
                    onOpenSound = { navController.navigate(Routes.sound(com.madeso.guru.domain.SoundUse.INTERVAL)) },
                )
            }
            composable(Routes.INTERVAL_TYPES) { entry ->
                IntervalTypesScreen(onBack = { navController.popBackStack() }, iconPick = rememberDisplayIconPick(entry, navController, DisplayIconPickerArgs::route))
            }
            composable(
                Routes.INTERVAL_EDITOR,
                arguments = listOf(
                    navArgument(IntervalEditorViewModel.ARG_ID) { type = NavType.LongType; defaultValue = 0L },
                    navArgument(IntervalEditorViewModel.ARG_HIDDEN) { type = NavType.BoolType; defaultValue = false },
                    navArgument(IntervalEditorViewModel.ARG_NAME) { type = NavType.StringType; nullable = true; defaultValue = null },
                ),
            ) {
                IntervalEditorScreen(
                    onOpenSection = { key -> navController.navigate("intervals/section?key=$key") },
                    onDone = { navController.popBackStack() },
                    onSaved = { id ->
                        navController.previousBackStackEntry?.savedStateHandle?.set(Routes.PICKED_INTERVAL, id)
                        navController.popBackStack()
                    },
                )
            }
            composable(
                Routes.ACTIVITY_TYPE_PICKER,
                arguments = listOf(
                    navArgument(Routes.ARG_SELECTED_TYPE) {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                ),
            ) { entry ->
                ActivityTypePickerScreen(
                    selected = ActivityType.fromName(entry.arguments?.getString(Routes.ARG_SELECTED_TYPE)),
                    onBack = { navController.popBackStack() },
                    onPicked = { navController.returnPickedActivityType(it) },
                    onEditTypes = { navController.navigate(Routes.ACTIVITY_TYPES) },
                )
            }
            composable(Routes.ACTIVITIES) {
                ActivitiesScreen(
                    onOpenActivity = { id -> navController.navigate(Routes.detail(id)) },
                    onOpenStats = { navController.navigate(Routes.STATS) },
                    onOpenPlan = { id -> navController.navigate(Routes.plan(id)) },
                    onOpenDisplay = { navController.navigate(Routes.ACTIVITY_DISPLAY) },
                    onImportActivity = { navController.navigate(Routes.ACTIVITY_IMPORT) },
                    onOpenDuplicate = { a, b -> navController.navigate(Routes.compareDuplicates(a, b)) },
                )
            }
            composable(
                Routes.ACTIVITY_EXPORT,
                arguments = listOf(navArgument(ActivityExportViewModel.ARG_ID) { type = NavType.LongType }),
            ) { ActivityExportScreen(onBack = { navController.popBackStack() }) }
            composable(Routes.ACTIVITY_IMPORT) {
                ActivityImportScreen(
                    onBack = { navController.popBackStack() },
                    onImported = { id ->
                        navController.popBackStack()
                        navController.navigate(Routes.detail(id))
                    },
                )
            }
            composable(Routes.ACTIVITY_DISPLAY) { ActivityDisplayScreen(onBack = { navController.popBackStack() }) }
            composable(Routes.ROUTES) {
                RoutesScreen(
                    onOpenRoute = { id -> navController.navigate(Routes.routePreview(id)) },
                    onNewRoute = { navController.navigate(Routes.planner()) },
                    onOpenDisplay = { navController.navigate(Routes.ROUTE_DISPLAY) },
                )
            }
            composable(Routes.ROUTE_DISPLAY) { com.madeso.guru.ui.routes.RouteDisplayScreen(onBack = { navController.popBackStack() }) }
            composable(Routes.STATS) { StatsScreen(onBack = { navController.popBackStack() }) }
            composable(Routes.PRESETS) {
                PresetsScreen(
                    onBack = { navController.popBackStack() },
                    onNew = { navController.navigate(Routes.newPreset()) },
                    onEdit = { id -> navController.navigate(Routes.editPreset(id)) },
                    onUsed = { navController.goToTrack() },
                    onOpenPlan = { id -> navController.navigate(Routes.plan(id)) },
                )
            }
            composable(
                Routes.PRESET_EDITOR,
                arguments = listOf(
                    navArgument(PresetEditorViewModel.ARG_ID) { type = NavType.LongType; defaultValue = 0L },
                    navArgument(PresetEditorViewModel.ARG_TYPE) { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument(PresetEditorViewModel.ARG_ROUTE) { type = NavType.LongType; defaultValue = 0L },
                    navArgument(PresetEditorViewModel.ARG_GEAR) { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument(PresetEditorViewModel.ARG_INTERVAL) { type = NavType.LongType; defaultValue = 0L },
                    navArgument(PresetEditorViewModel.ARG_GOAL) { type = NavType.StringType; nullable = true; defaultValue = null },
                ),
            ) {
                PresetEditorScreen(
                    onDone = { navController.popBackStack() },
                    typePick = rememberActivityTypePick(it, navController, Routes::activityTypePicker),
                    iconPick = rememberDisplayIconPick(it, navController, DisplayIconPickerArgs::route),
                    onOpenIntervals = { navController.navigate(Routes.INTERVALS) },
                )
            }
            composable(Routes.SETTINGS) {
                SettingsScreen(
                    onOpenSection = { navController.navigate(Routes.settingsSection(it)) },
                    onOpenGear = { navController.navigate(Routes.GEAR) },
                    onOpenTimeEstimates = { navController.navigate(Routes.TIME_ESTIMATES) },
                    onOpenActivityTypes = { navController.navigate(Routes.ACTIVITY_TYPES) },
                    onOpenTypeMapping = { navController.navigate(Routes.HEALTH_TYPE_MAP) },
                    onOpenPresets = { navController.navigate(Routes.PRESETS) },
                    onOpenIntervals = { navController.navigate(Routes.INTERVALS) },
                    onOpenPlans = { navController.navigate(Routes.PLANS) },
                    onOpenHealthConnect = { navController.navigate(Routes.HEALTH_CONNECT) },
                    onOpenTroubleshooting = { navController.navigate(Routes.TROUBLESHOOTING) },
                    onOpenMelodies = { navController.navigate(Routes.MELODIES) },
                )
            }
            composable(
                Routes.SETTINGS_SECTION,
                arguments = listOf(navArgument(Routes.ARG_SECTION) { type = NavType.StringType }),
            ) { entry ->
                SettingsSectionScreen(
                    section = SettingsSection.fromId(entry.arguments?.getString(Routes.ARG_SECTION)),
                    onBack = { navController.popBackStack() },
                    onOpenMapProviders = { navController.navigate(Routes.MAP_PROVIDERS) },
                    onOpenOfflineMaps = { navController.navigate(Routes.OFFLINE_MAPS) },
                    onOpenSound = { navController.navigate(Routes.sound(it)) },
                )
            }
            composable(Routes.HEALTH_CONNECT) {
                HealthConnectScreen(
                    onBack = { navController.popBackStack() },
                    onOpenPrivacy = { navController.navigate(Routes.HEALTH_PRIVACY) },
                    onOpenHistory = { navController.navigate(Routes.SYNC_HISTORY) },
                    onOpenSharing = { navController.navigate(Routes.HEALTH_SHARING) },
                    onOpenImport = { navController.navigate(Routes.healthImport(it)) },
                    onOpenTypeMapping = { navController.navigate(Routes.HEALTH_TYPE_MAP) },
                )
            }
            composable(Routes.HEALTH_TYPE_MAP) { HealthTypeMappingScreen(onBack = { navController.popBackStack() }) }
            composable(Routes.ACTIVITY_TYPES) { entry ->
                ActivityTypesScreen(
                    onBack = { navController.popBackStack() },
                    onEdit = { navController.navigate(Routes.activityTypeEditor(it)) },
                    onOpenMapping = { navController.navigate(Routes.HEALTH_TYPE_MAP) },
                    iconPick = rememberDisplayIconPick(entry, navController, DisplayIconPickerArgs::route),
                )
            }
            composable(
                Routes.ACTIVITY_TYPE_EDITOR,
                arguments = listOf(navArgument(ActivityTypeEditorViewModel.ARG_KEY) { type = NavType.StringType; nullable = true; defaultValue = null }),
            ) { entry ->
                ActivityTypeEditorScreen(
                    onDone = { navController.popBackStack() },
                    iconPick = rememberDisplayIconPick(entry, navController, DisplayIconPickerArgs::route),
                )
            }
            composable(
                Routes.HEALTH_IMPORT,
                arguments = listOf(navArgument(HealthImportViewModel.ARG_ALL) { type = NavType.BoolType; defaultValue = false }),
            ) { HealthImportScreen(onBack = { navController.popBackStack() }) }
            composable(Routes.HEALTH_SHARING) { HealthSharingScreen(onBack = { navController.popBackStack() }) }
            composable(Routes.HEALTH_PRIVACY) { HealthPrivacyScreen(onBack = { navController.popBackStack() }) }
            composable(Routes.TIME_ESTIMATES) {
                TimeEstimatesScreen(onBack = { navController.popBackStack() }, onOpen = { id -> navController.navigate(Routes.editTimeEstimate(id)) })
            }
            composable(
                Routes.TIME_ESTIMATE_EDITOR,
                arguments = listOf(navArgument(TimeEstimateEditorViewModel.ARG_ID) { type = NavType.LongType; defaultValue = 0L }),
            ) { entry ->
                TimeEstimateProfileScreen(
                    onDone = { navController.popBackStack() },
                    onOpenBreak = { key -> navController.navigate("time-estimates/break?key=$key") },
                    iconPick = rememberDisplayIconPick(entry, navController, DisplayIconPickerArgs::route),
                )
            }
            composable(Routes.TIME_ESTIMATE_BREAK, arguments = listOf(navArgument("key") { type = NavType.LongType; defaultValue = 0L })) { entry ->
                // The editor's entry holds the draft being edited.
                val editor = remember(entry) { navController.getBackStackEntry(Routes.TIME_ESTIMATE_EDITOR) }
                TimeEstimateBreakScreen(
                    initialKey = entry.arguments?.getLong("key") ?: 0L,
                    onBack = { navController.popBackStack() },
                    viewModel = viewModel(editor, factory = TimeEstimateEditorViewModel.Factory),
                )
            }
            composable(Routes.GEAR) { entry ->
                GearScreen(onBack = { navController.popBackStack() }, iconPick = rememberDisplayIconPick(entry, navController, DisplayIconPickerArgs::route))
            }
            composable(
                DisplayIconPickerArgs.ROUTE,
                arguments = listOf(
                    navArgument(DisplayIconPickerArgs.SELECTED) { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument(DisplayIconPickerArgs.CLEAR) { type = NavType.StringType; nullable = true; defaultValue = null },
                ),
            ) { entry ->
                val args = entry.arguments
                DisplayIconPickerScreen(
                    selected = DisplayIcon.fromStored(args?.getString(DisplayIconPickerArgs.SELECTED)),
                    clearLabel = args?.getString(DisplayIconPickerArgs.CLEAR),
                    onBack = { navController.popBackStack() },
                    onPicked = { navController.returnPickedDisplayIcon(it) },
                )
            }
            composable(Routes.MAP_PROVIDERS) { MapProvidersScreen(onBack = { navController.popBackStack() }) }
            composable(
                Routes.SOUND,
                arguments = listOf(navArgument(Routes.ARG_SOUND_USE) { type = NavType.StringType }),
            ) { entry ->
                val use = com.madeso.guru.domain.SoundUse.fromId(entry.arguments?.getString(Routes.ARG_SOUND_USE))
                    ?: com.madeso.guru.domain.SoundUse.INTERVAL
                AlertSoundScreen(
                    use = use,
                    onBack = { navController.popBackStack() },
                    onEditMelody = { id -> navController.navigate(Routes.editMelody(id, use)) },
                    onOpenMelodies = { navController.navigate(Routes.MELODIES) },
                )
            }
            composable(Routes.MELODIES) {
                MelodiesScreen(
                    onBack = { navController.popBackStack() },
                    onEditMelody = { id -> navController.navigate(Routes.editMelody(id)) },
                )
            }
            composable(
                Routes.MELODY_EDITOR,
                arguments = listOf(
                    navArgument(MelodyEditorViewModel.ARG_ID) { type = NavType.StringType; defaultValue = "" },
                    navArgument(MelodyEditorViewModel.ARG_FOR) { type = NavType.StringType; defaultValue = "" },
                ),
            ) {
                MelodyEditorScreen(
                    onDone = { navController.popBackStack() },
                    onOpenSong = { navController.navigate(Routes.MELODY_SONG) },
                    onOpenTrack = { index -> navController.navigate(Routes.melodyTrack(index)) },
                )
            }
            composable(Routes.MELODY_SONG) { entry ->
                // The editor's entry holds the draft being edited.
                val editor = remember(entry) { navController.getBackStackEntry(Routes.MELODY_EDITOR) }
                MelodySongScreen(onBack = { navController.popBackStack() }, viewModel = viewModel(editor, factory = MelodyEditorViewModel.Factory))
            }
            composable(Routes.MELODY_TRACK, arguments = listOf(navArgument("index") { type = NavType.IntType; defaultValue = 0 })) { entry ->
                val editor = remember(entry) { navController.getBackStackEntry(Routes.MELODY_EDITOR) }
                MelodyTrackScreen(
                    index = entry.arguments?.getInt("index") ?: 0,
                    onBack = { navController.popBackStack() },
                    viewModel = viewModel(editor, factory = MelodyEditorViewModel.Factory),
                )
            }
            composable(Routes.OFFLINE_MAPS) {
                OfflineMapsScreen(
                    onBack = { navController.popBackStack() },
                    onDownloadArea = { navController.navigate(Routes.DOWNLOAD_AREA) },
                )
            }
            composable(Routes.DOWNLOAD_AREA) { DownloadAreaScreen(onDone = { navController.popBackStack() }) }
            composable(Routes.SYNC_HISTORY) {
                SyncHistoryScreen(
                    onBack = { navController.popBackStack() },
                    onOpenRun = { id -> navController.navigate(Routes.syncRun(id)) },
                )
            }
            composable(
                Routes.SYNC_RUN,
                arguments = listOf(navArgument(SyncRunViewModel.ARG_ID) { type = NavType.LongType }),
            ) {
                SyncRunScreen(
                    onBack = { navController.popBackStack() },
                    onOpenRun = { id -> navController.navigate(Routes.syncRun(id)) },
                    onOpenErrorLog = { navController.navigate(Routes.TROUBLESHOOTING) },
                )
            }
            composable(Routes.TROUBLESHOOTING) { TroubleshootingScreen(onBack = { navController.popBackStack() }) }
            composable(
                Routes.DETAIL,
                arguments = listOf(navArgument(DetailViewModel.ARG_ID) { type = NavType.LongType }),
            ) { entry ->
                val activityId = entry.arguments?.getLong(DetailViewModel.ARG_ID) ?: 0L
                DetailScreen(
                    onBack = { navController.popBackStack() },
                    onOpenRoute = { id -> navController.navigate(Routes.routePreview(id)) },
                    onOpenMap = { navController.navigate(Routes.activityMap(activityId)) },
                    onEdit = { navController.navigate(Routes.editActivity(activityId)) },
                    onExport = { navController.navigate(Routes.exportActivity(activityId)) },
                    onOpenPlan = { id -> navController.navigate(Routes.plan(id)) },
                    onOpenDuplicate = { a, b -> navController.navigate(Routes.compareDuplicates(a, b)) },
                )
            }
            composable(
                Routes.DUPLICATE_COMPARE,
                arguments = listOf(
                    navArgument(DuplicateCompareViewModel.ARG_FIRST) { type = NavType.LongType },
                    navArgument(DuplicateCompareViewModel.ARG_SECOND) { type = NavType.LongType },
                ),
            ) {
                DuplicateCompareScreen(
                    onBack = { navController.popBackStack() },
                    onOpenActivity = { id -> navController.navigate(Routes.detail(id)) },
                    onMerged = { kept ->
                        navController.popBackStack()
                        while (navController.currentDestination?.route == Routes.DETAIL) navController.popBackStack()
                        navController.navigate(Routes.detail(kept))
                    },
                )
            }
            composable(
                Routes.ACTIVITY_EDIT,
                arguments = listOf(navArgument(DetailViewModel.ARG_ID) { type = NavType.LongType }),
            ) { entry ->
                val activityId = entry.arguments?.getLong(DetailViewModel.ARG_ID) ?: 0L
                ActivityEditScreen(
                    onDone = { navController.popBackStack() },
                    onEditTrack = { navController.navigate(Routes.editTrack(activityId)) },
                    typePick = rememberActivityTypePick(entry, navController, Routes::activityTypePicker),
                )
            }
            composable(
                Routes.TRACK_EDIT,
                arguments = listOf(navArgument(DetailViewModel.ARG_ID) { type = NavType.LongType }),
            ) {
                TrackEditScreen(onDone = { navController.popBackStack() })
            }
            composable(
                Routes.ROUTE_PREVIEW,
                arguments = listOf(navArgument(RoutePreviewViewModel.ARG_ID) { type = NavType.LongType }),
            ) { entry ->
                val routeId = entry.arguments?.getLong(RoutePreviewViewModel.ARG_ID) ?: 0L
                RoutePreviewScreen(
                    onBack = { navController.popBackStack() },
                    onEdit = { navController.navigate(Routes.planner(routeId)) },
                    onOpenActivity = { id -> navController.navigate(Routes.detail(id)) },
                    onOpenMap = { navController.navigate(Routes.routeMap(routeId)) },
                    onOpenTimeEstimates = { navController.navigate(Routes.TIME_ESTIMATES) },
                    onFindMatches = { navController.navigate(Routes.routeMatches(routeId)) },
                )
            }
            composable(
                Routes.ROUTE_MATCHES,
                arguments = listOf(navArgument(RoutePreviewViewModel.ARG_ID) { type = NavType.LongType }),
            ) { entry ->
                val routeId = entry.arguments?.getLong(RoutePreviewViewModel.ARG_ID) ?: 0L
                RouteMatchesScreen(
                    onBack = { navController.popBackStack() },
                    onOpenActivity = { id -> navController.navigate(Routes.detail(id)) },
                    onOpenMap = { id -> navController.navigate(Routes.routeMatchMap(routeId, id)) },
                )
            }
            composable(
                Routes.ROUTE_MATCH_MAP,
                arguments = listOf(
                    navArgument(RoutePreviewViewModel.ARG_ID) { type = NavType.LongType },
                    navArgument(RouteMatchesViewModel.ARG_ACTIVITY) { type = NavType.LongType },
                ),
            ) { entry ->
                // The match list's entry holds the scan.
                val matches = remember(entry) { navController.getBackStackEntry(Routes.ROUTE_MATCHES) }
                RouteMatchMapScreen(
                    activityId = entry.arguments?.getLong(RouteMatchesViewModel.ARG_ACTIVITY) ?: 0L,
                    onBack = { navController.popBackStack() },
                    onOpenActivity = { id -> navController.navigate(Routes.detail(id)) },
                    viewModel = viewModel(matches, factory = RouteMatchesViewModel.Factory),
                )
            }
            composable(
                Routes.ROUTE_MAP,
                arguments = listOf(navArgument(RoutePreviewViewModel.ARG_ID) { type = NavType.LongType }),
            ) {
                RouteMapScreen(onBack = { navController.popBackStack() })
            }
            composable(
                Routes.ACTIVITY_MAP,
                arguments = listOf(navArgument(DetailViewModel.ARG_ID) { type = NavType.LongType }),
            ) {
                ActivityMapScreen(onBack = { navController.popBackStack() })
            }
            composable(
                Routes.PLANNER,
                arguments = listOf(
                    navArgument(RoutePlannerViewModel.ARG_ID) {
                        type = NavType.LongType
                        defaultValue = -1L
                    },
                ),
            ) {
                RoutePlannerScreen(onBack = { navController.popBackStack() })
            }
        }
    }
}


/** Back to the Track tab, dropping whatever was opened on top of it. */
private fun NavHostController.goToTrack() {
    navigate(Routes.TRACK) {
        popUpTo(graph.findStartDestination().id)
        launchSingleTop = true
    }
}
