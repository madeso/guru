package com.madeso.guru.ui.routes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Route
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.madeso.guru.data.db.RouteEntity
import com.madeso.guru.domain.Formatters
import com.madeso.guru.domain.LatLon
import com.madeso.guru.domain.RouteFollowStats
import com.madeso.guru.domain.RouteRowField
import com.madeso.guru.domain.RouteRowSettings
import com.madeso.guru.domain.RowMap
import com.madeso.guru.domain.UnitSystem
import com.madeso.guru.ui.activities.ActivityRowCard
import com.madeso.guru.ui.activities.RowDisplay
import com.madeso.guru.ui.common.BackTopBar
import com.madeso.guru.ui.common.formatDateTime
import com.madeso.guru.ui.settings.Description
import com.madeso.guru.ui.settings.DropdownSetting
import com.madeso.guru.ui.settings.SectionTitle
import com.madeso.guru.ui.settings.SettingsViewModel
import com.madeso.guru.ui.settings.SwitchSetting

/** The row for [route] laid out as [settings] says; [stats] is how often it was followed. */
fun routeRowDisplay(route: RouteEntity, settings: RouteRowSettings, units: UnitSystem, stats: RouteFollowStats?): RowDisplay {
    fun value(field: RouteRowField): String? = when (field) {
        RouteRowField.NONE -> null
        RouteRowField.DISTANCE -> Formatters.distance(route.distanceMeters, units)
        RouteRowField.LAST_EDITED -> formatDateTime(route.updatedAt)
        RouteRowField.TIMES_FOLLOWED -> when (val count = stats?.count ?: 0) {
            0 -> "Never followed"
            1 -> "Followed once"
            else -> "Followed $count times"
        }
        RouteRowField.LAST_FOLLOWED -> stats?.lastStart?.let { "Last " + formatDateTime(it) }
        RouteRowField.FASTEST -> stats?.fastestMs?.let { "Best " + Formatters.duration(it) }
    }
    return RowDisplay(route.name, value(settings.bottomLeft), value(settings.topRight), value(settings.bottomRight))
}

/** How routes show in the list: the three info slots and the map, with a live preview. Opened from the Routes menu. */
@Composable
fun RouteDisplayScreen(onBack: () -> Unit, viewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.Factory)) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val row = settings.routeRow
    Scaffold(topBar = { BackTopBar("Route display", onBack) }) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionTitle("Preview")
            ActivityRowCard(
                icon = Icons.Filled.Route,
                display = routeRowDisplay(SAMPLE_ROUTE, row, settings.units, SAMPLE_STATS),
                weather = null,
                units = settings.units,
                onClick = {},
                mapLine = SAMPLE_LINE,
                mapKind = row.map,
                mapAsRoute = !row.trackColor,
            )
            HorizontalDivider()
            SectionTitle("Details")
            DropdownSetting("Under the name", RouteRowField.entries, row.bottomLeft, { viewModel.setRouteRow(row.copy(bottomLeft = it)) }) { it.label }
            DropdownSetting("Top right", RouteRowField.entries, row.topRight, { viewModel.setRouteRow(row.copy(topRight = it)) }) { it.label }
            DropdownSetting("Bottom right", RouteRowField.entries, row.bottomRight, { viewModel.setRouteRow(row.copy(bottomRight = it)) }) { it.label }
            Description(
                "Times followed, last followed and fastest time count finished activities that followed the route. " +
                    "A field with nothing to show, such as the fastest time of a route never followed, is left empty.",
            )
            HorizontalDivider()
            SectionTitle("Map")
            DropdownSetting("Map in the row", RowMap.entries, row.map, { viewModel.setRouteRow(row.copy(map = it)) }) { it.label }
            Description(
                "Shows the route under the details: drawn on its own, or on the map tiles chosen under Maps (which " +
                    "downloads tiles like any other map).",
            )
            SwitchSetting("Use the tracked path color", row.trackColor, { viewModel.setRouteRow(row.copy(trackColor = it)) })
            Description(
                "Draws routes in the list, on the Routes map and on their details page in the tracked path color instead of the route color. " +
                    "Both are set under Settings → Maps → Line colors.",
            )
        }
    }
}

private val SAMPLE_ROUTE = RouteEntity(id = 0, name = "River loop", updatedAt = System.currentTimeMillis() - 3 * 86_400_000L, distanceMeters = 5_200.0)

private val SAMPLE_STATS = RouteFollowStats(count = 4, lastStart = System.currentTimeMillis() - 86_400_000L, fastestMs = 27 * 60_000L + 40_000L)

/** A small loop for the preview's map. */
private val SAMPLE_LINE: List<LatLon> = (0..24).map { i ->
    val angle = 2 * Math.PI * i / 24
    LatLon(59.3293 + 0.006 * kotlin.math.sin(angle), 18.0686 + 0.012 * kotlin.math.cos(angle) + 0.002 * kotlin.math.sin(3 * angle))
}
