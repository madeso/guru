package com.madeso.guru.ui.detail

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.madeso.guru.data.db.HeartRateSampleEntity
import com.madeso.guru.domain.Timeline

/** Gaps longer than this (e.g. pauses or lost sensor contact) break the line. */
const val HEART_RATE_MAX_GAP_MS = 10_000L

/** The sample recorded closest to [time], if one is within [HEART_RATE_MAX_GAP_MS] of it. */
fun List<HeartRateSampleEntity>.sampleAt(time: Long): HeartRateSampleEntity? =
    getOrNull(Timeline.nearest(size, time) { this[it].time })?.takeIf { kotlin.math.abs(it.time - time) <= HEART_RATE_MAX_GAP_MS }

/**
 * Draws heart rate over time, labelled with the highest and lowest values. [selectedTime] (epoch millis) is marked
 * with its value; touching or dragging the chart reports the time under the finger through [onSelect].
 */
@Composable
fun HeartRateChart(
    samples: List<HeartRateSampleEntity>,
    modifier: Modifier = Modifier,
    selectedTime: Long? = null,
    onSelect: ((Long) -> Unit)? = null,
) {
    if (samples.size < 2) return
    val color = MaterialTheme.colorScheme.error
    val marker = MaterialTheme.colorScheme.onSurface
    val labelStyle = MaterialTheme.typography.labelSmall
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val minBpm = samples.minOf { it.bpm }
    val maxBpm = samples.maxOf { it.bpm }
    val startTime = samples.first().time
    val timeRange = (samples.last().time - startTime).coerceAtLeast(1L)
    val selected = selectedTime?.let { samples.sampleAt(it) }
    val input = if (onSelect == null) {
        Modifier
    } else {
        fun report(x: Float, width: Int) = onSelect(startTime + ((x / width).coerceIn(0f, 1f) * timeRange).toLong())
        Modifier
            .pointerInput(samples) { detectTapGestures { report(it.x, size.width) } }
            .pointerInput(samples) {
                detectHorizontalDragGestures(
                    onDragStart = { report(it.x, size.width) },
                    onHorizontalDrag = { change, _ -> report(change.position.x, size.width) },
                )
            }
    }
    Box(modifier) {
        Canvas(Modifier.fillMaxSize().padding(vertical = 16.dp).then(input)) {
            val bpmRange = (maxBpm - minBpm).coerceAtLeast(1).toFloat()
            fun x(time: Long) = (time - startTime) / timeRange.toFloat() * size.width
            fun y(bpm: Int) = size.height - (bpm - minBpm) / bpmRange * size.height
            val path = Path()
            var previousTime: Long? = null
            for (sample in samples) {
                if (previousTime == null || sample.time - previousTime > HEART_RATE_MAX_GAP_MS) {
                    path.moveTo(x(sample.time), y(sample.bpm))
                } else {
                    path.lineTo(x(sample.time), y(sample.bpm))
                }
                previousTime = sample.time
            }
            drawPath(path, color, style = Stroke(width = 2.dp.toPx(), join = StrokeJoin.Round))
            if (selectedTime != null && selectedTime in startTime..samples.last().time) {
                val px = x(selectedTime)
                drawLine(marker, Offset(px, 0f), Offset(px, size.height), strokeWidth = 1.dp.toPx())
                selected?.let { drawCircle(color, radius = 4.dp.toPx(), center = Offset(x(it.time), y(it.bpm))) }
            }
        }
        Text("$maxBpm bpm", style = labelStyle, color = labelColor, modifier = Modifier.align(Alignment.TopStart))
        Text("$minBpm bpm", style = labelStyle, color = labelColor, modifier = Modifier.align(Alignment.BottomStart))
        if (selected != null) {
            Text(
                "${selected.bpm} bpm",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = color,
                modifier = Modifier.align(Alignment.TopEnd),
            )
        }
    }
}
