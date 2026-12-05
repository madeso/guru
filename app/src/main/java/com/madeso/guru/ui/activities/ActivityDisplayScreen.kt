package com.madeso.guru.ui.activities

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.madeso.guru.data.db.ActivityEntity
import com.madeso.guru.domain.ActivityType
import com.madeso.guru.domain.HealthStatus
import com.madeso.guru.domain.RowField
import com.madeso.guru.domain.RowMap
import com.madeso.guru.domain.LatLon
import com.madeso.guru.ui.common.BackTopBar
import com.madeso.guru.ui.common.icon
import com.madeso.guru.ui.settings.Description
import com.madeso.guru.ui.settings.DropdownSetting
import com.madeso.guru.ui.settings.SectionTitle
import com.madeso.guru.ui.settings.SettingsViewModel
import com.madeso.guru.ui.settings.SwitchSetting
import java.time.LocalDate
import java.time.ZoneId

/** How activities show in the list: the title and the three info slots, with a live preview. Opened from the Activities menu. */
@Composable
fun ActivityDisplayScreen(onBack: () -> Unit, viewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.Factory)) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val row = settings.activityRow
    Scaffold(topBar = { BackTopBar("Activity display", onBack) }) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionTitle("Preview")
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
                mapLine = SAMPLE_LINE,
                mapKind = row.map,
            )
            HorizontalDivider()
            SectionTitle("Title")
            SwitchSetting("Time of day in the title", row.timeOfDay) { viewModel.setActivityRow(row.copy(timeOfDay = it)) }
            Description("For example \"Morning run\" instead of \"Run\".")
            SwitchSetting("Followed route's name as the title", row.routeName) { viewModel.setActivityRow(row.copy(routeName = it)) }
            Description("When the activity followed a saved route, its name replaces the activity type.")
            HorizontalDivider()
            SectionTitle("Details")
            DropdownSetting("Under the title", RowField.entries, row.bottomLeft, { viewModel.setActivityRow(row.copy(bottomLeft = it)) }) { it.label }
            DropdownSetting("Top right", RowField.entries, row.topRight, { viewModel.setActivityRow(row.copy(topRight = it)) }) { it.label }
            DropdownSetting("Bottom right", RowField.entries, row.bottomRight, { viewModel.setActivityRow(row.copy(bottomRight = it)) }) { it.label }
            HorizontalDivider()
            SectionTitle("Map")
            DropdownSetting("Map in the row", RowMap.entries, row.map, { viewModel.setActivityRow(row.copy(map = it)) }) { it.label }
            Description(
                "Activities with GPS points show their track under the details: drawn on its own, or on the map tiles " +
                    "chosen under Maps (which downloads tiles like any other map).",
            )
        }
    }
}

/** A small loop for the preview's map. */
private val SAMPLE_LINE: List<LatLon> = (0..24).map { i ->
    val angle = 2 * Math.PI * i / 24
    LatLon(59.3293 + 0.006 * kotlin.math.sin(angle), 18.0686 + 0.012 * kotlin.math.cos(angle) + 0.002 * kotlin.math.sin(3 * angle))
}

/** A 5 km morning run following a route, for the preview. */
private val SAMPLE_ACTIVITY = ActivityEntity(
    id = 0,
    type = ActivityType.RUN,
    startTime = LocalDate.now().atTime(7, 30).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
    endTime = LocalDate.now().atTime(8, 2).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
    durationMs = 32 * 60_000L,
    distanceMeters = 5_200.0,
    steps = 5_400,
    calories = 410.0,
    routeId = 1,
)
