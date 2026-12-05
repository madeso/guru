package com.madeso.guru.ui.activities

import com.madeso.guru.ui.duplicates.PotentialDuplicateChip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.madeso.guru.data.db.ActivityEntity
import com.madeso.guru.domain.ActivityDisplay
import com.madeso.guru.domain.ActivityRowSettings
import com.madeso.guru.domain.ActivityWeather
import com.madeso.guru.domain.Formatters
import com.madeso.guru.domain.HealthStatus
import com.madeso.guru.domain.RowField
import com.madeso.guru.domain.RowMap
import com.madeso.guru.domain.LatLon
import com.madeso.guru.domain.RoutePoint
import com.madeso.guru.data.settings.MapStyle
import com.madeso.guru.ui.map.RouteMap
import com.madeso.guru.domain.UnitSystem
import com.madeso.guru.ui.common.WeatherBadge
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** What one activity row shows: its title and the text of its three info slots (null: empty). */
data class RowDisplay(
    val title: String,
    val bottomLeft: String?,
    val topRight: String?,
    val bottomRight: String?,
)

private val timeFormatter: DateTimeFormatter = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)

private fun formatTime(epochMs: Long, zone: ZoneId): String = timeFormatter.format(Instant.ofEpochMilli(epochMs).atZone(zone))

/** Everything about an activity a row may show besides the activity itself. */
data class RowContext(
    val routeName: String? = null,
    val healthStatus: HealthStatus = HealthStatus.NOT_SHARED,
    val source: String? = null,
    val gear: List<String> = emptyList(),
)

/** The row for [activity] laid out as [settings] says. */
fun rowDisplay(
    activity: ActivityEntity,
    settings: ActivityRowSettings,
    units: UnitSystem,
    context: RowContext,
    zone: ZoneId = ZoneId.systemDefault(),
): RowDisplay {
    fun value(field: RowField): String? = when (field) {
        RowField.NONE -> null
        RowField.DISTANCE -> Formatters.distance(activity.distanceMeters, units)
        RowField.DURATION -> Formatters.duration(activity.durationMs)
        RowField.START_TIME -> formatTime(activity.startTime, zone)
        RowField.END_TIME -> activity.endTime?.let { formatTime(it, zone) }
        RowField.CALORIES -> activity.calories?.let { Formatters.calories(it) }
        RowField.STEPS -> activity.steps?.let { Formatters.steps(it) + " steps" }
        RowField.AVG_SPEED -> Formatters.speed(activity.durationMs, activity.distanceMeters, units)
        RowField.HEALTH_CONNECT -> when (context.healthStatus) {
            HealthStatus.NOT_SHARED -> null
            HealthStatus.SHARED -> "In Health Connect"
            HealthStatus.SYNC_FAILED -> "Sync failed"
            else -> "From ${context.source ?: "Health Connect"}"
        }
        RowField.GEAR -> context.gear.takeIf { it.isNotEmpty() }?.joinToString(", ")
    }
    return RowDisplay(
        title = ActivityDisplay.title(
            activity.type,
            Instant.ofEpochMilli(activity.startTime).atZone(zone).toLocalTime(),
            context.routeName,
            settings,
        ),
        bottomLeft = value(settings.bottomLeft),
        topRight = value(settings.topRight),
        bottomRight = value(settings.bottomRight),
    )
}

/** An activity in the list: icon, title and the configured info slots, with the weather if known. */
@Composable
fun ActivityRowCard(
    icon: ImageVector,
    display: RowDisplay,
    weather: ActivityWeather?,
    units: UnitSystem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onDuplicate: (() -> Unit)? = null,
    /** The track to show under the details as [mapKind] says; nothing when null or empty (no GPS points). */
    mapLine: List<LatLon>? = null,
    mapKind: RowMap = RowMap.NONE,
    /** Draws [mapLine] as a planned route, in the route color, instead of as a tracked path. */
    mapAsRoute: Boolean = false,
) {
    Card(modifier = modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.size(16.dp))
            Column(Modifier.weight(1f)) {
                // Two lines, so titles such as "Afternoon mountain bike ride" or a long route name aren't cut short.
                Text(display.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    display.bottomLeft?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                    if (weather != null) {
                        Spacer(Modifier.size(8.dp))
                        WeatherBadge(weather, units)
                    }
                }
                onDuplicate?.let { PotentialDuplicateChip(it) }
            }
            Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(start = 8.dp)) {
                display.topRight?.let { Text(it, style = MaterialTheme.typography.titleMedium, maxLines = 1) }
                display.bottomRight?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }
        val line = mapLine.orEmpty()
        if (mapKind != RowMap.NONE && line.isNotEmpty()) {
            Box(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp).fillMaxWidth().height(ROW_MAP_HEIGHT)) {
                RouteMap(
                    points = if (mapAsRoute) emptyList() else line.map { RoutePoint(it.latitude, it.longitude, 0) },
                    plannedRoute = if (mapAsRoute) line else emptyList(),
                    style = if (mapKind == RowMap.MAP) MapStyle.OSM else MapStyle.SIMPLE,
                    followLatest = false,
                    modifier = Modifier.fillMaxSize(),
                    interactive = false,
                )
                // The map takes no gestures; taps open the activity and drags scroll the list.
                Box(Modifier.matchParentSize().clickable(onClick = onClick))
            }
        }
    }
}

private val ROW_MAP_HEIGHT = 140.dp
