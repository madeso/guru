package com.madeso.guru.ui.settings

import androidx.compose.ui.platform.LocalContext
import com.madeso.guru.domain.SoundUse
import com.madeso.guru.ui.sound.SoundChoiceItem
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.AssistChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.madeso.guru.data.settings.AppSettings
import com.madeso.guru.domain.Encouragement
import com.madeso.guru.domain.EncouragementValue
import com.madeso.guru.domain.UnitSystem
import com.madeso.guru.tracking.SpeakerState
import com.madeso.guru.sound.Sounds
import com.madeso.guru.ui.common.TestKind

/** Encouragement while tracking: how often, a sound and/or what is said. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EncouragementSettings(settings: AppSettings, viewModel: SettingsViewModel, onOpenSound: () -> Unit = {}) {
    val units = settings.units
    SwitchSetting("Encourage me while tracking", settings.encouragementEnabled, viewModel::setEncouragementEnabled)
    Description(
        "While tracking, Guru speaks how it's going and/or plays a sound every so far and every so long. Paused " +
            "time doesn't count. It's said after an interval announcement, not over it. It can also be turned on " +
            "and off on the Track screen and by start presets, so the settings below are kept while it's off.",
    )

    SectionTitle("How often")
    EncouragementFrequency(
        distanceMeters = settings.encouragementDistanceMeters,
        minutes = settings.encouragementMinutes,
        units = units,
        onDistance = viewModel::setEncouragementDistanceMeters,
        onMinutes = viewModel::setEncouragementMinutes,
    )

    HorizontalDivider()
    SectionTitle("What happens")
    val context = LocalContext.current
    SwitchSetting("Play a sound", settings.encouragementSound, onCheckedChange = viewModel::setEncouragementSound, test = TestKind.SOUND to {
        Sounds.play(context, settings, SoundUse.ENCOURAGEMENT)
    })
    SoundChoiceItem(settings, SoundUse.ENCOURAGEMENT, onOpenSound)
    SwitchSetting("Speak", settings.encouragementVoice, viewModel::setEncouragementVoice)
    if (!settings.encouragementVoice) return

    val speaker = rememberSpeaker()
    val speakerState by speaker.state.collectAsStateWithLifecycle()
    // The draft keeps typing and the cursor smooth; every change is also saved.
    var draft by remember { mutableStateOf<TextFieldValue?>(null) }
    val value = draft ?: TextFieldValue(settings.encouragementText, TextRange(settings.encouragementText.length))
    fun change(new: TextFieldValue) {
        draft = new
        viewModel.setEncouragementText(new.text)
    }
    val sample = Encouragement.sample(units)
    val example = Encouragement.render(value.text, sample, settings.speechPhrases)
    OutlinedTextField(
        value = value,
        onValueChange = ::change,
        label = { Text("What is said") },
        minLines = 2,
        modifier = Modifier.fillMaxWidth(),
        trailingIcon = {
            IconButton(
                onClick = { speaker.speak(example, settings.speechRate, settings.speechPitch) },
                enabled = speakerState != SpeakerState.UNAVAILABLE && example.isNotBlank(),
            ) { Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Speak the example") }
        },
    )
    Description("Example: " + example.ifBlank { "(nothing is said)" })
    Description(
        "Tap a value to insert it where the cursor is. Put a part in [square brackets] to leave it out when its " +
            "value isn't known, such as [heart rate {heart_rate}] without a heart rate sensor.",
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (entry in EncouragementValue.entries) {
            AssistChip(
                onClick = {
                    val start = value.selection.min
                    val end = value.selection.max
                    val text = value.text.replaceRange(start, end, entry.placeholder)
                    change(TextFieldValue(text, TextRange(start + entry.placeholder.length)))
                },
                label = { Text(entry.label) },
            )
        }
    }
    for (entry in EncouragementValue.entries) {
        Description(entry.placeholder + ": " + entry.description)
    }
    if (value.text != Encouragement.DEFAULT_TEXT) {
        TextButton(onClick = {
            change(TextFieldValue(Encouragement.DEFAULT_TEXT, TextRange(Encouragement.DEFAULT_TEXT.length)))
        }) { Text("Reset to default") }
    }
    Description("Speech rate, pitch and the wording of units are set under Voice.")
}

/** How often to encourage: every distance and/or every time (0 turns either off). Also used by start options and presets. */
@Composable
internal fun EncouragementFrequency(
    distanceMeters: Int,
    minutes: Int,
    units: UnitSystem,
    onDistance: (Int) -> Unit,
    onMinutes: (Int) -> Unit,
) {
    CustomNumberSetting(
        title = "Every distance",
        options = listOf(0) + Encouragement.distanceOptions(units),
        selected = distanceMeters,
        onSelect = onDistance,
        label = { Encouragement.distanceLabel(it, units) },
        customTitle = "Encourage every",
        customSuffix = if (units == UnitSystem.METRIC) "km" else "mi",
        parse = { Encouragement.parseDistance(it, units) },
        invalidMessage = "Enter a distance above 0",
        customText = { if (it > 0) Encouragement.distanceInput(it, units) else "" },
        decimal = true,
    )
    CustomNumberSetting(
        title = "Every time",
        options = listOf(0) + Encouragement.MINUTE_OPTIONS,
        selected = minutes,
        onSelect = onMinutes,
        label = Encouragement::minutesLabel,
        customTitle = "Encourage every",
        customSuffix = "min",
        parse = Encouragement::parseMinutes,
        invalidMessage = "Enter 1 to ${Encouragement.MAX_MINUTES} minutes",
        customText = { if (it > 0) it.toString() else "" },
    )
    if (distanceMeters <= 0 && minutes <= 0) {
        Description("Set a distance or a time, otherwise there is no encouragement.")
    } else {
        Description("Encourages " + Encouragement.describe(distanceMeters, minutes, units) + ".")
    }
}
