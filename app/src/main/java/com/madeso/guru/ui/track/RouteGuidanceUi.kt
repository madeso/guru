package com.madeso.guru.ui.track

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.TurnLeft
import androidx.compose.material.icons.filled.TurnRight
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.madeso.guru.domain.Formatters
import com.madeso.guru.domain.GpsInfo
import com.madeso.guru.domain.PlannedRoute
import com.madeso.guru.domain.RouteFollowStatus
import com.madeso.guru.domain.RouteFollowing
import com.madeso.guru.domain.TimeEstimates
import com.madeso.guru.domain.UnitSystem
import com.madeso.guru.tracking.TrackingState
import kotlin.math.roundToInt

/** Below this much active time the average speed is too unsteady to estimate the time left. */
private const val MIN_ESTIMATE_MS = 60_000L

/**
 * The speed to estimate the time left with: the average over the activity so far, or the current GPS speed early
 * on; null when neither is known.
 */
internal fun guidanceSpeed(state: TrackingState.Active, elapsedMs: Long): Double? =
    if (elapsedMs >= MIN_ESTIMATE_MS && state.distanceMeters > 0) {
        state.distanceMeters / (elapsedMs / 1000.0)
    } else {
        state.fix?.speedMetersPerSecond?.toDouble()
    }

/** What matters most right now, with its icon and whether it is a warning. */
private data class Headline(val icon: ImageVector, val text: String, val warning: Boolean)

private fun headline(status: RouteFollowStatus, units: UnitSystem): Headline? {
    fun length(m: Double) = if (m < 1000) GpsInfo.length(m, units) else Formatters.distance(m, units)
    val toTurn = status.distanceToTurn
    return when {
        !status.joined -> Headline(Icons.Filled.Route, "${length(status.offRouteMeters)} to the route", warning = false)
        !status.onRoute -> Headline(Icons.Filled.Warning, "Off route, ${length(status.offRouteMeters)} away", warning = true)
        status.wrongWay -> Headline(Icons.Filled.SwapVert, "Going against the route", warning = true)
        status.nextTurn != null && toTurn != null && toTurn <= NEXT_TURN_SHOWN_METERS -> Headline(
            if (status.nextTurn.left) Icons.Filled.TurnLeft else Icons.Filled.TurnRight,
            "Turn ${if (status.nextTurn.left) "left" else "right"} in ${length(toTurn)}",
            warning = false,
        )
        else -> null
    }
}

/** Turns are shown this far ahead; they are announced at the warning distance set in Route guidance. */
private const val NEXT_TURN_SHOWN_METERS = 500.0

/**
 * The followed route: where the user is on it, how much was followed, what is left (and the time left at
 * [speedMetersPerSecond]), plus the next turn, or a warning when off route or going the wrong way.
 */
@Composable
internal fun RoutePanel(route: PlannedRoute, status: RouteFollowStatus?, speedMetersPerSecond: Double?, units: UnitSystem, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Route, contentDescription = null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.size(8.dp))
            Text(
                route.name.ifBlank { "Route" } + if (status?.reversed == true && status.directionKnown) " (in reverse)" else "",
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                if (status == null) {
                    Formatters.distance(route.distanceMeters, units)
                } else {
                    "${Formatters.distance(status.alongMeters, units)} of ${Formatters.distance(status.routeLengthMeters, units)}"
                },
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (status == null) return@Column
        LinearProgressIndicator(progress = { status.fraction.toFloat() }, modifier = Modifier.fillMaxWidth())
        headline(status, units)?.let { HeadlineRow(it) }
        val timeLeft = RouteFollowing.timeLeftMs(status.remainingMeters, speedMetersPerSecond)
        Row(Modifier.fillMaxWidth()) {
            GuidanceValue("Followed", "${Formatters.distance(status.coveredMeters, units)} • ${percent(status.coveredFraction)}", Modifier.weight(1f))
            GuidanceValue("Left", Formatters.distance(status.remainingMeters, units), Modifier.weight(1f))
            GuidanceValue("Time left", timeLeft?.let { "~" + TimeEstimates.formatTotal(it / 1000) } ?: "–", Modifier.weight(1f))
        }
    }
}

/** A single line for the collapsed stats: the headline, or the distance left. */
@Composable
internal fun RouteGuidanceChip(route: PlannedRoute, status: RouteFollowStatus?, speedMetersPerSecond: Double?, units: UnitSystem, modifier: Modifier = Modifier) {
    val line = status?.let { headline(it, units) } ?: Headline(
        Icons.Filled.Route,
        if (status == null) {
            "${route.name.ifBlank { "Route" }} • ${Formatters.distance(route.distanceMeters, units)}"
        } else {
            val timeLeft = RouteFollowing.timeLeftMs(status.remainingMeters, speedMetersPerSecond)
            "${Formatters.distance(status.remainingMeters, units)} left" + (timeLeft?.let { " • ~" + TimeEstimates.formatTotal(it / 1000) } ?: "")
        },
        warning = false,
    )
    Surface(modifier, shape = MaterialTheme.shapes.large, color = floatingColor(), shadowElevation = 2.dp) {
        HeadlineRow(line, Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
    }
}

@Composable
private fun HeadlineRow(headline: Headline, modifier: Modifier = Modifier) {
    val color = if (headline.warning) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(headline.icon, contentDescription = null, Modifier.size(20.dp), tint = color)
        Spacer(Modifier.size(8.dp))
        Text(
            headline.text,
            style = MaterialTheme.typography.titleSmall,
            color = if (headline.warning) color else Color.Unspecified,
        )
    }
}

@Composable
private fun GuidanceValue(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(value, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun percent(value: Double) = "${(value * 100).roundToInt()}%"
