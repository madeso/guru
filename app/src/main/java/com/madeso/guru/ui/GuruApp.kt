package com.madeso.guru.ui

import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.BarChart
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
import androidx.compose.runtime.getValue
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
import com.madeso.guru.ui.activities.ActivitiesScreen
import com.madeso.guru.ui.detail.ActivityMapScreen
import com.madeso.guru.ui.detail.DetailScreen
import com.madeso.guru.ui.detail.DetailViewModel
import com.madeso.guru.ui.gear.GearScreen
import com.madeso.guru.ui.health.HealthConnectScreen
import com.madeso.guru.ui.settings.MapProvidersScreen
import com.madeso.guru.ui.health.HealthPrivacyScreen
import com.madeso.guru.ui.routes.RoutePlannerScreen
import com.madeso.guru.ui.routes.RoutePlannerViewModel
import com.madeso.guru.ui.routes.RoutesScreen
import com.madeso.guru.ui.settings.SettingsScreen
import com.madeso.guru.ui.stats.StatsScreen
import com.madeso.guru.ui.track.TrackScreen

object Routes {
    const val TRACK = "track"
    const val ACTIVITIES = "activities"
    const val SETTINGS = "settings"
    const val STATS = "stats"
    const val ROUTES = "routes"
    const val GEAR = "gear"
    const val MAP_PROVIDERS = "map-providers"
    const val HEALTH_CONNECT = "health-connect"
    const val HEALTH_PRIVACY = "health-connect/privacy"
    const val DETAIL = "activity/{${DetailViewModel.ARG_ID}}"
    const val ACTIVITY_MAP = "activity/{${DetailViewModel.ARG_ID}}/map"
    const val PLANNER = "route?${RoutePlannerViewModel.ARG_ID}={${RoutePlannerViewModel.ARG_ID}}"

    fun detail(id: Long) = "activity/$id"
    fun activityMap(id: Long) = "activity/$id/map"
    fun planner(id: Long? = null) = if (id == null) "route" else "route?${RoutePlannerViewModel.ARG_ID}=$id"
}

private data class TopLevelDestination(val route: String, val label: String, val icon: ImageVector)

private val TopLevelDestinations = listOf(
    TopLevelDestination(Routes.TRACK, "Track", Icons.Filled.PlayCircle),
    TopLevelDestination(Routes.ROUTES, "Routes", Icons.Filled.Route),
    TopLevelDestination(Routes.ACTIVITIES, "Activities", Icons.AutoMirrored.Filled.List),
    TopLevelDestination(Routes.STATS, "Stats", Icons.Filled.BarChart),
    TopLevelDestination(Routes.SETTINGS, "Settings", Icons.Filled.Settings),
)

@Composable
fun GuruApp(
    navController: NavHostController = rememberNavController(),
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
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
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
        val edgeToEdge = currentDestination?.route == Routes.ACTIVITY_MAP
        NavHost(
            navController = navController,
            startDestination = Routes.TRACK,
            modifier = if (edgeToEdge) Modifier else Modifier.padding(padding).consumeWindowInsets(padding),
        ) {
            composable(Routes.TRACK) {
                TrackScreen(onFinished = { id -> navController.navigate(Routes.detail(id)) })
            }
            composable(Routes.ACTIVITIES) {
                ActivitiesScreen(onOpenActivity = { id -> navController.navigate(Routes.detail(id)) })
            }
            composable(Routes.ROUTES) {
                RoutesScreen(
                    onOpenRoute = { id -> navController.navigate(Routes.planner(id)) },
                    onNewRoute = { navController.navigate(Routes.planner()) },
                )
            }
            composable(Routes.STATS) { StatsScreen() }
            composable(Routes.SETTINGS) {
                SettingsScreen(
                    onOpenGear = { navController.navigate(Routes.GEAR) },
                    onOpenHealthConnect = { navController.navigate(Routes.HEALTH_CONNECT) },
                    onOpenMapProviders = { navController.navigate(Routes.MAP_PROVIDERS) },
                )
            }
            composable(Routes.HEALTH_CONNECT) {
                HealthConnectScreen(
                    onBack = { navController.popBackStack() },
                    onOpenPrivacy = { navController.navigate(Routes.HEALTH_PRIVACY) },
                )
            }
            composable(Routes.HEALTH_PRIVACY) { HealthPrivacyScreen(onBack = { navController.popBackStack() }) }
            composable(Routes.GEAR) { GearScreen(onBack = { navController.popBackStack() }) }
            composable(Routes.MAP_PROVIDERS) { MapProvidersScreen(onBack = { navController.popBackStack() }) }
            composable(
                Routes.DETAIL,
                arguments = listOf(navArgument(DetailViewModel.ARG_ID) { type = NavType.LongType }),
            ) { entry ->
                val activityId = entry.arguments?.getLong(DetailViewModel.ARG_ID) ?: 0L
                DetailScreen(
                    onBack = { navController.popBackStack() },
                    onOpenRoute = { id -> navController.navigate(Routes.planner(id)) },
                    onOpenMap = { navController.navigate(Routes.activityMap(activityId)) },
                )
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
