package com.madeso.guru.ui.detail

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.madeso.guru.data.db.HeartRateSampleEntity

/** Gaps longer than this (e.g. pauses or lost sensor contact) break the line. */
private const val MAX_GAP_MS = 10_000L

/** Draws heart rate over time, labelled with the highest and lowest values. */
@Composable
fun HeartRateChart(samples: List<HeartRateSampleEntity>, modifier: Modifier = Modifier) {
    if (samples.size < 2) return
    val color = MaterialTheme.colorScheme.error
    val labelStyle = MaterialTheme.typography.labelSmall
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val minBpm = samples.minOf { it.bpm }
    val maxBpm = samples.maxOf { it.bpm }
    Box(modifier) {
        Canvas(Modifier.fillMaxSize().padding(vertical = 16.dp)) {
            val startTime = samples.first().time
            val timeRange = (samples.last().time - startTime).coerceAtLeast(1L).toFloat()
            val bpmRange = (maxBpm - minBpm).coerceAtLeast(1).toFloat()
            val path = Path()
            var previousTime: Long? = null
            for (sample in samples) {
                val x = (sample.time - startTime) / timeRange * size.width
                val y = size.height - (sample.bpm - minBpm) / bpmRange * size.height
                if (previousTime == null || sample.time - previousTime > MAX_GAP_MS) {
                    path.moveTo(x, y)
                } else {
                    path.lineTo(x, y)
                }
                previousTime = sample.time
            }
            drawPath(path, color, style = Stroke(width = 2.dp.toPx(), join = StrokeJoin.Round))
        }
        Text("$maxBpm bpm", style = labelStyle, color = labelColor, modifier = Modifier.align(Alignment.TopStart))
        Text("$minBpm bpm", style = labelStyle, color = labelColor, modifier = Modifier.align(Alignment.BottomStart))
    }
}
