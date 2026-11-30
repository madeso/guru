package com.madeso.guru.ui.settings

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.madeso.guru.data.settings.AppSettings
import com.madeso.guru.domain.Speech
import com.madeso.guru.domain.SpeechParam
import com.madeso.guru.domain.SpeechPart
import com.madeso.guru.domain.UnitSystem
import com.madeso.guru.tracking.Speaker
import com.madeso.guru.tracking.SpeakerState
import com.madeso.guru.ui.theme.GuruTheme
import java.util.Locale

/** A [Speaker] for this composition, shut down when it leaves. */
@Composable
fun rememberSpeaker(): Speaker {
    val context = LocalContext.current
    val speaker = remember { Speaker(context) }
    DisposableEffect(speaker) { onDispose { speaker.shutdown() } }
    return speaker
}

/** Text-to-speech: rate and pitch, a test with any text, and what is said at each new interval section. */
@Composable
internal fun VoiceSettings(settings: AppSettings, viewModel: SettingsViewModel) {
    val speaker = rememberSpeaker()
    val state by speaker.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    fun say(text: String) = speaker.speak(text, settings.speechRate, settings.speechPitch)

    SectionTitle("Text-to-speech")
    if (state == SpeakerState.UNAVAILABLE) {
        Text(
            "Text-to-speech isn't available. Install or choose a speech engine in Android's settings.",
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
    RateSlider("Speech rate", settings.speechRate, viewModel::setSpeechRate)
    RateSlider("Pitch", settings.speechPitch, viewModel::setSpeechPitch)
    OutlinedButton(onClick = {
        val opened = runCatching {
            context.startActivity(Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.isSuccess
        if (!opened) Toast.makeText(context, "Couldn't open Android's text-to-speech settings", Toast.LENGTH_SHORT).show()
    }) { Text("Engine, voice and language…") }
    Description("The speech engine, its voice and language are chosen in Android's settings.")

    var testText by rememberSaveable { mutableStateOf(Speech.DEFAULT_TEST_TEXT) }
    OutlinedTextField(
        value = testText,
        onValueChange = { testText = it },
        label = { Text("Text to test") },
        modifier = Modifier.fillMaxWidth(),
        trailingIcon = {
            IconButton(onClick = { say(testText) }, enabled = testText.isNotBlank() && state != SpeakerState.UNAVAILABLE) {
                Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Speak")
            }
        },
    )

    HorizontalDivider()
    SectionTitle("Intervals")
    SwitchSetting("Speak at each new section", settings.intervalVoice, viewModel::setIntervalVoice)
    SwitchSetting("Play a sound at each new section", settings.intervalSound, viewModel::setIntervalSound)

    // The draft keeps typing smooth; every change is also saved.
    var draft by remember { mutableStateOf<List<SpeechPart>?>(null) }
    val pattern = draft ?: settings.intervalSpeech
    fun change(parts: List<SpeechPart>) {
        draft = parts
        viewModel.setIntervalSpeech(parts)
    }
    PatternEditor(pattern, ::change)

    val sample = remember(settings.units) { Speech.sample(settings.units) }
    val preview = Speech.render(pattern, sample)
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Preview", style = MaterialTheme.typography.titleSmall)
            Description(
                "For section ${sample.index + 1} of ${sample.count} of \u201c${sample.interval}\u201d: " +
                    "${sample.section.name} for ${Speech.goal(sample.section.goal, settings.units)} with the prompt " +
                    "\u201c${sample.section.prompt}\u201d, heart rate and pace targets, then ${sample.next?.name}.",
            )
            Text(
                if (preview.isEmpty()) "Nothing is said." else "\u201c$preview\u201d",
                style = MaterialTheme.typography.bodyLarge,
            )
            Button(
                onClick = { say(preview) },
                enabled = preview.isNotEmpty() && state != SpeakerState.UNAVAILABLE,
            ) {
                Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null)
                Text("Speak preview", Modifier.padding(start = 8.dp))
            }
        }
    }
    Description("When the last section ends, \u201cInterval done\u201d is said.")
}

/** 0.5× to 2×, saved when the slider is let go. */
@Composable
private fun RateSlider(title: String, value: Float, onChange: (Float) -> Unit) {
    var dragging by remember { mutableStateOf<Float?>(null) }
    val shown = dragging ?: value
    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(String.format(Locale.ROOT, "%.1f×", shown), style = MaterialTheme.typography.bodyMedium)
            if (value != 1f) TextButton(onClick = { onChange(1f) }) { Text("Reset") }
        }
        Slider(
            value = shown,
            onValueChange = { dragging = (it * 10).let(Math::round) / 10f },
            onValueChangeFinished = {
                dragging?.let(onChange)
                dragging = null
            },
            valueRange = Speech.MIN_RATE..Speech.MAX_RATE,
            steps = ((Speech.MAX_RATE - Speech.MIN_RATE) * 10).toInt() - 1,
        )
    }
}

/** The announcement pattern: entries in order, each a value or text, which can be moved and removed. */
@Composable
private fun PatternEditor(pattern: List<SpeechPart>, onChange: (List<SpeechPart>) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("What is said", style = MaterialTheme.typography.bodyLarge)
        Description(
            "Each entry is a value or your own text, said in this order with a space between them. Values with " +
                "nothing to say, such as a heart rate target on a section without one, are left out.",
        )
        pattern.forEachIndexed { index, part ->
            PatternEntry(
                part = part,
                canMoveUp = index > 0,
                canMoveDown = index < pattern.lastIndex,
                onChange = { onChange(pattern.toMutableList().apply { set(index, it) }) },
                onMove = { by -> onChange(pattern.toMutableList().apply { add(index + by, removeAt(index)) }) },
                onRemove = { onChange(pattern.toMutableList().apply { removeAt(index) }) },
            )
        }
        if (pattern.isEmpty()) Description("No entries: nothing is said.")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { onChange(pattern + SpeechPart.Text("")) }) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Text("Text", Modifier.padding(start = 4.dp))
            }
            ParamMenu(onSelect = { onChange(pattern + SpeechPart.Param(it)) }) { open ->
                OutlinedButton(onClick = open) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Text("Value", Modifier.padding(start = 4.dp))
                }
            }
        }
        if (pattern != Speech.DEFAULT_PATTERN) {
            TextButton(onClick = { onChange(Speech.DEFAULT_PATTERN) }) { Text("Reset to the section prompt only") }
        }
    }
}

@Composable
private fun PatternEntry(
    part: SpeechPart,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onChange: (SpeechPart) -> Unit,
    onMove: (by: Int) -> Unit,
    onRemove: () -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            when (part) {
                is SpeechPart.Text -> OutlinedTextField(
                    value = part.text,
                    onValueChange = { onChange(SpeechPart.Text(it)) },
                    label = { Text("Text") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                is SpeechPart.Param -> ParamMenu(onSelect = { onChange(SpeechPart.Param(it)) }) { open ->
                    OutlinedButton(onClick = open, modifier = Modifier.fillMaxWidth()) {
                        Text(part.param.label, Modifier.weight(1f), maxLines = 1)
                        Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
                    }
                }
            }
        }
        IconButton(onClick = { onMove(-1) }, enabled = canMoveUp) { Icon(Icons.Filled.KeyboardArrowUp, "Move up") }
        IconButton(onClick = { onMove(1) }, enabled = canMoveDown) { Icon(Icons.Filled.KeyboardArrowDown, "Move down") }
        IconButton(onClick = onRemove) { Icon(Icons.Filled.Close, "Remove") }
    }
}

@Composable
private fun ParamMenu(onSelect: (SpeechParam) -> Unit, anchor: @Composable (open: () -> Unit) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        anchor { expanded = true }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            for (param in SpeechParam.entries) {
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(param.label)
                            Text(param.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    },
                    onClick = {
                        expanded = false
                        onSelect(param)
                    },
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun PatternEditorPreview() {
    GuruTheme {
        Column(Modifier.padding(16.dp)) {
            PatternEditor(
                listOf(SpeechPart.Param(SpeechParam.PROMPT), SpeechPart.Text("for"), SpeechPart.Param(SpeechParam.GOAL)),
            ) {}
            Text(Speech.render(listOf(SpeechPart.Param(SpeechParam.GOAL)), Speech.sample(UnitSystem.METRIC)))
        }
    }
}
