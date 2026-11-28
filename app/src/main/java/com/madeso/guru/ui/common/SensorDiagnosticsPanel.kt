package com.madeso.guru.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.madeso.guru.heartrate.LinkState
import com.madeso.guru.heartrate.SensorDiagnostics
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay

/** The wall clock, ticking every second, for "3 s ago". */
@Composable
fun rememberNow(): Long {
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            value = System.currentTimeMillis()
            delay(1_000)
        }
    }
    return now
}

/** "3 s ago", "2 min 5 s ago", "1 h 4 min ago". */
fun ago(time: Long, now: Long): String {
    val seconds = ((now - time) / 1000).coerceAtLeast(0)
    return when {
        seconds < 60 -> "$seconds s ago"
        seconds < 3600 -> "${seconds / 60} min ${seconds % 60} s ago"
        else -> "${seconds / 3600} h ${seconds % 3600 / 60} min ago"
    }
}

/** One line for the tracking screen: the connection state and the time since the last reading. */
fun sensorSummary(d: SensorDiagnostics, now: Long): String = buildString {
    append(d.state.label)
    append(" • last reading ")
    append(d.lastReadingAt?.let { ago(it, now) } ?: "none yet")
}

private val clockFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")

private fun clock(time: Long) = clockFormat.format(Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()))

/**
 * Everything known about the heart rate sensor connection, for troubleshooting: state, addresses, readings,
 * who uses the connection, the last problem and a log of recent steps (collapsed until opened).
 */
@Composable
fun SensorDiagnosticsPanel(d: SensorDiagnostics, modifier: Modifier = Modifier, title: String? = "Sensor details") {
    val now = rememberNow()
    var showLog by rememberSaveable { mutableStateOf(false) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        title?.let { Text(it, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary) }
        val rows = listOfNotNull(
            "Sensor" to (d.sensorName ?: "none paired"),
            "State" to d.state.label,
            "Last reading" to (d.lastReadingAt?.let { "${d.lastBpm} bpm, ${ago(it, now)}" } ?: "none yet"),
            "Readings" to d.readings.toString(),
            "Saved address" to (d.savedAddress ?: "-"),
            d.address?.takeIf { it != d.savedAddress }?.let { "Address in use" to it },
            "Connections" to d.connections.toString(),
            d.openedAt?.takeIf { d.closedAt == null }?.let { "Open since" to "${clock(it)} (${ago(it, now)})" },
            d.closedAt?.let { "Closed" to "${clock(it)} (${ago(it, now)})" },
            "Used by" to d.users.distinct().joinToString().ifEmpty { "nothing" },
        )
        for ((label, value) in rows) DetailRow(label, value)
        d.lastProblem?.let { problem ->
            Text(
                "Last problem" + (d.lastProblemAt?.let { " (${ago(it, now)})" } ?: "") + ": $problem",
                style = MaterialTheme.typography.bodySmall,
                color = if (d.state == LinkState.RECEIVING) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
            )
        }
        if (d.log.isNotEmpty()) {
            TextButton(onClick = { showLog = !showLog }) {
                Text(if (showLog) "Hide log" else "Show log (${d.log.size})")
            }
            if (showLog) {
                for (line in d.log.asReversed()) {
                    Text(
                        "${clock(line.time)}  ${line.text}",
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(110.dp),
        )
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f).padding(start = 4.dp))
    }
}
