package com.madeso.guru.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.madeso.guru.ui.activities.ActivitiesScreen
import com.madeso.guru.ui.detail.DetailScreen
import com.madeso.guru.ui.detail.DetailViewModel
import com.madeso.guru.ui.settings.SettingsScreen
import com.madeso.guru.ui.track.TrackScreen
import kotlinx.coroutines.launch

object Routes {
    const val TRACK = "track"
    const val ACTIVITIES = "activities"
    const val SETTINGS = "settings"
    const val DETAIL = "activity/{${DetailViewModel.ARG_ID}}"

    fun detail(id: Long) = "activity/$id"
}

private data class DrawerDestination(val route: String, val label: String, val icon: ImageVector)

private val DrawerDestinations = listOf(
    DrawerDestination(Routes.TRACK, "Track", Icons.Filled.PlayCircle),
    DrawerDestination(Routes.ACTIVITIES, "Activities", Icons.AutoMirrored.Filled.List),
    DrawerDestination(Routes.SETTINGS, "Settings", Icons.Filled.Settings),
)

@Composable
fun GuruApp(navController: NavHostController = rememberNavController()) {
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val openDrawer: () -> Unit = { scope.launch { drawerState.open() } }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = currentRoute != Routes.DETAIL || drawerState.isOpen,
        drawerContent = {
            ModalDrawerSheet {
                Text(
                    "Guru",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(horizontal = 28.dp, vertical = 24.dp),
                )
                HorizontalDivider()
                for (destination in DrawerDestinations) {
                    NavigationDrawerItem(
                        label = { Text(destination.label) },
                        icon = { Icon(destination.icon, contentDescription = null) },
                        selected = currentRoute == destination.route,
                        onClick = {
                            scope.launch { drawerState.close() }
                            navController.navigate(destination.route) {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
                    )
                }
            }
        },
    ) {
        NavHost(navController = navController, startDestination = Routes.TRACK) {
            composable(Routes.TRACK) {
                TrackScreen(
                    onOpenDrawer = openDrawer,
                    onFinished = { id -> navController.navigate(Routes.detail(id)) },
                )
            }
            composable(Routes.ACTIVITIES) {
                ActivitiesScreen(
                    onOpenDrawer = openDrawer,
                    onOpenActivity = { id -> navController.navigate(Routes.detail(id)) },
                )
            }
            composable(Routes.SETTINGS) { SettingsScreen(onOpenDrawer = openDrawer) }
            composable(
                Routes.DETAIL,
                arguments = listOf(navArgument(DetailViewModel.ARG_ID) { type = NavType.LongType }),
            ) {
                DetailScreen(onBack = { navController.popBackStack() })
            }
        }
    }
}
