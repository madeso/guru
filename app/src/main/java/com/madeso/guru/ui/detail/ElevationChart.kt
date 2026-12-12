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
import com.madeso.guru.data.db.HeartRateSampleEntity
import com.madeso.guru.domain.ElevationProfile
import com.madeso.guru.domain.ElevationSample
import com.madeso.guru.domain.Formatters
import com.madeso.guru.domain.GpsInfo
import com.madeso.guru.domain.UnitSystem
import com.madeso.guru.ui.common.Stat
import com.madeso.guru.ui.common.StatRow

/**
 * The activity's height over distance, with its range, climb and descent. [selectedTime] (epoch millis, shared with
 * the heart rate chart and the map) is marked; touching the chart reports the time of the point under the finger.
 * [heartRate] adds the heart rate at the selected point to the readout.
 */
@Composable
fun ElevationCard(
    profile: ElevationProfile,
    units: UnitSystem,
    activityStart: Long,
    heartRate: List<HeartRateSampleEntity>,
    selectedTime: Long?,
    onSelect: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    fun height(m: Double) = GpsInfo.length(m, units)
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
            val point = selectedTime?.let(profile::atTime)
            Text(
                if (point != null) {
                    listOfNotNull(
                        height(point.altitudeMeters),
                        Formatters.distance(point.distanceMeters, units),
                        Formatters.duration(point.time - activityStart),
                        selectedTime.let { heartRate.sampleAt(it) }?.let { "${it.bpm} bpm" },
                    ).joinToString(" • ")
                } else {
                    "Touch the chart to see the height at a point"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ElevationChart(
                profile,
                units,
                selected = point,
                onSelect = { distance -> onSelect(profile.at(distance).time) },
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
    selected: ElevationSample?,
    onSelect: (Double) -> Unit,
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
            selected?.let { s ->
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
