package com.madeso.guru.ui.intervals

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.madeso.guru.data.db.ActivityIntervalEntity
import com.madeso.guru.domain.Formatters
import com.madeso.guru.domain.Intervals
import com.madeso.guru.domain.UnitSystem
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private val clock: DateTimeFormatter = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)

/**
 * The sections done during an activity: name (with a line in its color as long as its share of the time), start
 * time, duration, distance and average heart rate.
 */
@Composable
fun IntervalTable(intervals: List<ActivityIntervalEntity>, units: UnitSystem, modifier: Modifier = Modifier) {
    val totalMs = intervals.sumOf { it.durationMs }.coerceAtLeast(1)
    OutlinedCard(modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Intervals", style = MaterialTheme.typography.titleSmall)
            IntervalBar(intervals.map { it.color to com.madeso.guru.domain.SectionGoal.Time(it.durationMs) }, height = 8.dp)
            Row {
                Header("Section", 2.2f, TextAlign.Start)
                Header("Start", 1.2f)
                Header("Time", 1.2f)
                Header("Distance", 1.4f)
                Header("HR", 0.9f)
            }
            HorizontalDivider()
            for (interval in intervals) {
                Row {
                    Column(Modifier.weight(2.2f).padding(end = 4.dp)) {
                        Text(
                            interval.name + if (interval.completed) "" else " (stopped)",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        // A line in the section's color, as long as its share of the interval's time.
                        Box(
                            Modifier
                                .fillMaxWidth((interval.durationMs.toFloat() / totalMs).coerceIn(0.05f, 1f))
                                .height(4.dp)
                                .background(Color(interval.color)),
                        )
                    }
                    Cell(clock.format(Instant.ofEpochMilli(interval.startTime).atZone(ZoneId.systemDefault())), 1.2f)
                    Cell(Formatters.duration(interval.durationMs), 1.2f)
                    Cell(Intervals.formatDistance(interval.distanceMeters, units), 1.4f)
                    Cell(interval.avgHeartRate?.toString() ?: "–", 0.9f)
                }
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.Header(text: String, weight: Float, align: TextAlign = TextAlign.End) {
    Text(text, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = align, modifier = Modifier.weight(weight))
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.Cell(text: String, weight: Float) {
    Text(text, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.End, modifier = Modifier.weight(weight))
}
