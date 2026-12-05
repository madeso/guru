package com.madeso.guru.ui.settings

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.madeso.guru.data.settings.AppSettings
import com.madeso.guru.domain.Formatters
import com.madeso.guru.domain.Intervals
import com.madeso.guru.domain.Speech
import com.madeso.guru.domain.SpeechPhrase
import com.madeso.guru.domain.SpeechPhraseGroup
import com.madeso.guru.domain.SpeechPhrases
import com.madeso.guru.domain.SpeechSample
import com.madeso.guru.domain.SpeechParam
import com.madeso.guru.domain.SpeechPart
import com.madeso.guru.domain.UnitSystem
import com.madeso.guru.tracking.Speaker
import com.madeso.guru.tracking.SpeakerState
import com.madeso.guru.sound.Sounds
import com.madeso.guru.ui.common.TestKind
import com.madeso.guru.ui.sound.IntervalSoundIcon
import com.madeso.guru.ui.sound.intervalSoundSummary
import androidx.compose.material3.ListItem
import androidx.compose.foundation.clickable
import com.madeso.guru.ui.common.MinutesSecondsField
import com.madeso.guru.ui.intervals.IntervalEditorViewModel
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
internal fun VoiceSettings(settings: AppSettings, viewModel: SettingsViewModel, onOpenIntervalSound: () -> Unit = {}) {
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
    SwitchSetting(
        "Speak at each new section",
        settings.intervalVoice,
        onCheckedChange = viewModel::setIntervalVoice,
        test = TestKind.SOUND to {
            say(Speech.render(settings.intervalSpeech, settings.speechSample.announcement(settings.units), settings.speechPhrases))
        },
    )
    SwitchSetting("Play a sound at each new section", settings.intervalSound, onCheckedChange = viewModel::setIntervalSound, test = TestKind.SOUND to { Sounds.playIntervalSound(context, settings) },
    )
    ListItem(
        headlineContent = { Text("Interval sound") },
        supportingContent = { Text(intervalSoundSummary(context, settings)) },
        leadingContent = { Icon(IntervalSoundIcon, contentDescription = null) },
        modifier = Modifier.clickable(onClick = onOpenIntervalSound),
    )

    // The draft keeps typing smooth; every change is also saved.
    var draft by remember { mutableStateOf<List<SpeechPart>?>(null) }
    val pattern = draft ?: settings.intervalSpeech
    fun change(parts: List<SpeechPart>) {
        draft = parts
        viewModel.setIntervalSpeech(parts)
    }
    PatternEditor(pattern, ::change)

    var phraseDraft by remember { mutableStateOf<SpeechPhrases?>(null) }
    val phrases = phraseDraft ?: settings.speechPhrases
    fun changePhrases(value: SpeechPhrases) {
        phraseDraft = value
        viewModel.setSpeechPhrases(value)
    }
    var sampleDraft by remember { mutableStateOf<SpeechSample?>(null) }
    val speechSample = sampleDraft ?: settings.speechSample
    fun changeSample(value: SpeechSample?) {
        sampleDraft = value ?: SpeechSample()
        viewModel.setSpeechSample(value)
    }

    val sample = speechSample.announcement(settings.units)
    val preview = Speech.render(pattern, sample, phrases)
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Preview", style = MaterialTheme.typography.titleSmall)
            Description(
                "For section ${sample.index + 1} of ${sample.count} of \u201c${sample.interval}\u201d: " +
                    "${sample.section.name} for ${Speech.goal(sample.section.goal, settings.units, phrases)} with the prompt " +
                    "\u201c${sample.section.prompt}\u201d" +
                    (sample.next?.let { ", then ${it.name}." } ?: ", the last section."),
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
    Description("When the last section ends, \u201c${phrases[SpeechPhrase.DONE]}\u201d is said.")

    SampleEditor(speechSample, settings.units, ::changeSample)

    HorizontalDivider()
    SectionTitle("Wording")
    Description(
        "How values are said. Words in braces, such as {min}, are replaced by the value; leave them out and " +
            "that value isn't said.",
    )
    for (group in SpeechPhraseGroup.entries) {
        PhraseGroup(group, phrases, ::changePhrases)
    }
    if (phrases.overrides.isNotEmpty()) {
        TextButton(onClick = { changePhrases(SpeechPhrases.DEFAULT) }) { Text("Reset all wording") }
    }
}

/** A header that shows or hides [content]. */
@Composable
private fun Expandable(title: String, summary: String?, content: @Composable () -> Unit) {
    var expanded by rememberSaveable(title) { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                if (summary != null) Description(summary)
            }
            Icon(if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, contentDescription = if (expanded) "Hide" else "Show")
        }
        if (expanded) content()
    }
}

@Composable
private fun PhraseGroup(group: SpeechPhraseGroup, phrases: SpeechPhrases, onChange: (SpeechPhrases) -> Unit) {
    val items = SpeechPhrase.entries.filter { it.group == group }
    val changed = items.count { it in phrases.overrides }
    Expandable(group.label, if (changed == 0) "Default wording" else "$changed changed") {
        for (phrase in items) {
            val text = phrases[phrase]
            val missing = phrase.missingPlaceholders(text)
            OutlinedTextField(
                value = text,
                onValueChange = { onChange(phrases.with(phrase, it)) },
                label = { Text(phrase.label) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                supportingText = {
                    when {
                        missing.isNotEmpty() -> Text("Leaves out " + missing.joinToString { "{$it}" })
                        phrase.placeholders.isNotEmpty() -> Text("Uses " + phrase.placeholders.joinToString { "{$it}" })
                        else -> Text("Default: ${phrase.default}")
                    }
                },
                trailingIcon = if (text != phrase.default) {
                    { IconButton(onClick = { onChange(phrases.with(phrase, phrase.default)) }) { Icon(Icons.Filled.Refresh, "Reset to \u201c${phrase.default}\u201d") } }
                } else {
                    null
                },
            )
        }
    }
}

/** Edits the example section the preview uses; every valid change is saved. */
@Composable
private fun SampleEditor(sample: SpeechSample, units: UnitSystem, onChange: (SpeechSample?) -> Unit) {
    // Bumped on reset so the text drafts start over from the default sample.
    var generation by rememberSaveable { mutableIntStateOf(0) }
    Expandable("Preview data", "The example section the preview says") {
        key(generation, units) {
            SampleFields(sample, units, onChange)
        }
        if (sample != SpeechSample()) {
            TextButton(onClick = {
                generation++
                onChange(null)
            }) { Text("Reset preview data") }
        }
    }
}

@Composable
private fun SampleFields(sample: SpeechSample, units: UnitSystem, onChange: (SpeechSample) -> Unit) {
    val distanceUnit = Formatters.distanceUnitLabel(units)
    val speedUnit = Formatters.speedUnitLabel(units)
    var goalTime by rememberSaveable { mutableStateOf(MinutesSecondsText.of(sample.goalMs ?: 240_000)) }
    var goalDistance by rememberSaveable { mutableStateOf(IntervalEditorViewModel.formatDistanceInput(sample.goalMeters, units)) }
    var minHr by rememberSaveable { mutableStateOf(sample.minHeartRate?.toString().orEmpty()) }
    var maxHr by rememberSaveable { mutableStateOf(sample.maxHeartRate?.toString().orEmpty()) }
    fun paceText(v: Double?, asSpeed: Boolean) = when {
        v == null -> ""
        asSpeed -> Intervals.speedInput(v, units)
        else -> IntervalEditorViewModel.paceInput(v, units)
    }
    var slowest by rememberSaveable { mutableStateOf(paceText(sample.slowestPace, sample.paceAsSpeed)) }
    var fastest by rememberSaveable { mutableStateOf(paceText(sample.fastestPace, sample.paceAsSpeed)) }
    var number by rememberSaveable { mutableStateOf(sample.number.toString()) }
    var count by rememberSaveable { mutableStateOf(sample.count.toString()) }
    fun parsePace(text: String) = if (sample.paceAsSpeed) Intervals.parseSpeed(text, units) else Intervals.parsePace(text, units)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SampleText("Interval name", sample.interval) { onChange(sample.copy(interval = it)) }
        SampleText("Section name", sample.section) { onChange(sample.copy(section = it)) }
        SampleText("Section prompt", sample.prompt) { onChange(sample.copy(prompt = it)) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = sample.goalMs != null,
                onClick = { onChange(sample.copy(goalMs = Intervals.parseTime(goalTime) ?: 240_000)) },
                label = { Text("Time goal") },
            )
            FilterChip(
                selected = sample.goalMs == null,
                onClick = { onChange(sample.copy(goalMs = null)) },
                label = { Text("Distance goal") },
            )
        }
        if (sample.goalMs != null) {
            MinutesSecondsField("Time", goalTime, {
                goalTime = it
                Intervals.parseTime(it)?.let { ms -> onChange(sample.copy(goalMs = ms)) }
            })
        } else {
            SampleNumber("Distance ($distanceUnit)", goalDistance, decimal = true) {
                goalDistance = it
                IntervalEditorViewModel.parseDistance(it, units)?.let { m -> onChange(sample.copy(goalMeters = m)) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SampleNumber("Min heart rate", minHr, Modifier.weight(1f)) {
                minHr = it
                onChange(sample.copy(minHeartRate = it.toIntOrNull()))
            }
            SampleNumber("Max heart rate", maxHr, Modifier.weight(1f)) {
                maxHr = it
                onChange(sample.copy(maxHeartRate = it.toIntOrNull()))
            }
        }
        SwitchSetting("Target as speed", sample.paceAsSpeed) { asSpeed ->
            slowest = paceText(sample.slowestPace, asSpeed)
            fastest = paceText(sample.fastestPace, asSpeed)
            onChange(sample.copy(paceAsSpeed = asSpeed))
        }
        if (sample.paceAsSpeed) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SampleNumber("Lowest ($speedUnit)", slowest, Modifier.weight(1f), decimal = true) {
                    slowest = it
                    onChange(sample.copy(slowestPace = parsePace(it)))
                }
                SampleNumber("Highest ($speedUnit)", fastest, Modifier.weight(1f), decimal = true) {
                    fastest = it
                    onChange(sample.copy(fastestPace = parsePace(it)))
                }
            }
        } else {
            MinutesSecondsField("Slowest pace (/$distanceUnit)", slowest, {
                slowest = it
                onChange(sample.copy(slowestPace = parsePace(it)))
            })
            MinutesSecondsField("Fastest pace (/$distanceUnit)", fastest, {
                fastest = it
                onChange(sample.copy(fastestPace = parsePace(it)))
            })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SampleNumber("Section", number, Modifier.weight(1f)) {
                number = it
                it.toIntOrNull()?.takeIf { n -> n > 0 }?.let { n -> onChange(sample.copy(number = n)) }
            }
            SampleNumber("Of sections", count, Modifier.weight(1f)) {
                count = it
                it.toIntOrNull()?.takeIf { n -> n > 0 }?.let { n -> onChange(sample.copy(count = n)) }
            }
        }
        SampleText("Next section (blank for the last)", sample.next) { onChange(sample.copy(next = it)) }
    }
}

@Composable
private fun SampleText(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(value, onChange, label = { Text(label) }, singleLine = true, modifier = Modifier.fillMaxWidth())
}

@Composable
private fun SampleNumber(label: String, value: String, modifier: Modifier = Modifier, decimal: Boolean = false, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number),
        modifier = modifier.fillMaxWidth(),
    )
}

/** "m:ss" text for a time in milliseconds. */
private object MinutesSecondsText {
    fun of(ms: Long): String {
        val s = ms / 1000
        return "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
    }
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
