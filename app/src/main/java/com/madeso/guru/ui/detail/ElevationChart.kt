package com.madeso.guru.ui.detail

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.madeso.guru.domain.ElevationProfile
import com.madeso.guru.domain.Formatters
import com.madeso.guru.domain.GpsInfo
import com.madeso.guru.domain.UnitSystem
import com.madeso.guru.ui.common.Stat
import com.madeso.guru.ui.common.StatRow

/** The activity's height over distance, with its range, climb and descent; touch the chart to read a point. */
@Composable
fun ElevationCard(profile: ElevationProfile, units: UnitSystem, modifier: Modifier = Modifier) {
    fun height(m: Double) = GpsInfo.length(m, units)
    // Distance along the activity the finger is on; null shows the summary line instead.
    var selected by remember(profile) { mutableStateOf<Double?>(null) }
    ElevatedCard(modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Height profile", style = MaterialTheme.typography.titleMedium)
            StatRow(
                listOf(
                    Stat("Climb", height(profile.climbMeters)),
                    Stat("Descent", height(profile.descentMeters)),
                    Stat("Lowest", height(profile.minMeters)),
                    Stat("Highest", height(profile.maxMeters)),
                ),
            )
            val point = selected?.let(profile::at)
            Text(
                if (point != null) {
                    "${height(point.altitudeMeters)} at ${Formatters.distance(point.distanceMeters, units)}"
                } else {
                    "Touch the chart to see the height at a point"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ElevationChart(
                profile,
                units,
                selected = selected,
                onSelect = { selected = it },
                modifier = Modifier.fillMaxWidth().height(160.dp),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                val labelStyle = MaterialTheme.typography.labelSmall
                val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                Text(Formatters.distance(0.0, units), style = labelStyle, color = labelColor)
                Text(Formatters.distance(profile.totalDistanceMeters, units), style = labelStyle, color = labelColor)
            }
            Text(
                "From GPS heights, smoothed; they can be off by tens of meters. Ascent above comes from the barometer when the phone has one.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ElevationChart(
    profile: ElevationProfile,
    units: UnitSystem,
    selected: Double?,
    onSelect: (Double?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val line = MaterialTheme.colorScheme.primary
    val fill = line.copy(alpha = 0.2f)
    val marker = MaterialTheme.colorScheme.onSurface
    val labelStyle = MaterialTheme.typography.labelSmall
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val total = profile.totalDistanceMeters
    // Leave some room above and below so a flat profile doesn't look like a cliff.
    val range = (profile.maxMeters - profile.minMeters).coerceAtLeast(MIN_RANGE_METERS)
    val bottom = (profile.minMeters + profile.maxMeters) / 2 - range / 2
    Box(
        modifier.semantics {
            contentDescription = "Height profile from ${GpsInfo.length(profile.minMeters, units)} to ${GpsInfo.length(profile.maxMeters, units)}"
        },
    ) {
        Canvas(
            Modifier
                .fillMaxSize()
                .padding(vertical = 16.dp)
                .pointerInput(profile) {
                    detectTapGestures { onSelect(it.x / size.width * total) }
                }
                .pointerInput(profile) {
                    detectHorizontalDragGestures(
                        onDragStart = { onSelect(it.x / size.width * total) },
                        onHorizontalDrag = { change, _ -> onSelect((change.position.x / size.width).coerceIn(0f, 1f) * total) },
                    )
                },
        ) {
            fun x(d: Double) = (d / total * size.width).toFloat()
            fun y(h: Double) = (size.height - (h - bottom) / range * size.height).toFloat()
            val path = Path()
            profile.samples.forEachIndexed { i, s ->
                if (i == 0) path.moveTo(x(s.distanceMeters), y(s.altitudeMeters)) else path.lineTo(x(s.distanceMeters), y(s.altitudeMeters))
            }
            val area = Path().apply {
                addPath(path)
                lineTo(x(total), size.height)
                lineTo(0f, size.height)
                close()
            }
            drawPath(area, fill)
            drawPath(path, line, style = Stroke(width = 2.dp.toPx(), join = StrokeJoin.Round))
            selected?.let { d ->
                val s = profile.at(d)
                val px = x(s.distanceMeters)
                drawLine(marker, Offset(px, 0f), Offset(px, size.height), strokeWidth = 1.dp.toPx())
                drawCircle(line, radius = 4.dp.toPx(), center = Offset(px, y(s.altitudeMeters)))
            }
        }
        Text(GpsInfo.length(bottom + range, units), style = labelStyle, color = labelColor, modifier = Modifier.align(Alignment.TopStart))
        Text(GpsInfo.length(bottom, units), style = labelStyle, color = labelColor, modifier = Modifier.align(Alignment.BottomStart))
    }
}

private const val MIN_RANGE_METERS = 20.0
