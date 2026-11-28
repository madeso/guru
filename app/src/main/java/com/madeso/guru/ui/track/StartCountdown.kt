package com.madeso.guru.ui.track

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.madeso.guru.data.settings.AppSettings
import com.madeso.guru.ui.theme.GuruTheme

/** How long the ring takes to step down to the next second. */
private const val RING_STEP_MS = 500

/**
 * Round button showing the seconds left before the activity starts, with a ring that steps down each
 * second and a heartbeat pulse on every tick. [remaining] 0 shows "Go". Tapping the button cancels.
 */
@Composable
fun StartCountdown(remaining: Int, total: Int, title: String, onCancel: () -> Unit, modifier: Modifier = Modifier) {
    val progress by animateFloatAsState(
        targetValue = if (total > 0) remaining.toFloat() / total else 0f,
        animationSpec = tween(durationMillis = RING_STEP_MS, easing = FastOutSlowInEasing),
        label = "countdown ring",
    )
    val pulse = remember { Animatable(1f) }
    LaunchedEffect(remaining) {
        // A double thump, like a heartbeat, once per second.
        pulse.snapTo(1f)
        pulse.animateTo(
            1f,
            keyframes {
                durationMillis = 600
                1.14f at 100
                0.97f at 220
                1.08f at 340
                1f at 600
            },
        )
    }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f), shadowElevation = 4.dp) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(
                    "Tap the button to cancel",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Box(contentAlignment = Alignment.Center) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f), shadowElevation = 6.dp) {
                CircularProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.size(148.dp).padding(6.dp),
                    strokeWidth = 8.dp,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                )
            }
            Button(
                onClick = onCancel,
                shape = CircleShape,
                contentPadding = PaddingValues(0.dp),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 6.dp),
                modifier = Modifier
                    .size(108.dp)
                    .scale(pulse.value)
                    .semantics { contentDescription = "Cancel start" },
            ) {
                Text(
                    if (remaining > 0) remaining.toString() else "Go",
                    style = MaterialTheme.typography.displayMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }
    }
}

/** Off or a number of seconds to count down before starting, as chips. */
@Composable
fun CountdownOptions(selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Countdown", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(end = 4.dp))
        for (seconds in AppSettings.COUNTDOWN_OPTIONS) {
            FilterChip(
                selected = seconds == selected,
                onClick = { onSelect(seconds) },
                label = { Text(if (seconds == 0) "Off" else "$seconds s") },
            )
        }
    }
}

@Preview
@Composable
private fun StartCountdownPreview() {
    GuruTheme { StartCountdown(remaining = 2, total = 5, title = "Starting Run", onCancel = {}) }
}
