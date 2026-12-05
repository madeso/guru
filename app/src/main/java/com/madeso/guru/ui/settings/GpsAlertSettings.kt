package com.madeso.guru.ui.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.madeso.guru.data.settings.AppSettings
import com.madeso.guru.domain.GpsAlertSettings
import com.madeso.guru.domain.GpsAlerts
import com.madeso.guru.domain.SoundUse
import com.madeso.guru.sound.Sounds
import com.madeso.guru.tracking.SpeakerState
import com.madeso.guru.ui.common.TestKind
import com.madeso.guru.ui.sound.SoundChoiceItem

/** Alerts while tracking when the GPS signal is lost and when it comes back: a sound and/or spoken text for each. */
@Composable
internal fun GpsAlertSettings(settings: AppSettings, viewModel: SettingsViewModel, onOpenSound: (SoundUse) -> Unit) {
    val alerts = settings.gpsAlerts
    fun change(block: (GpsAlertSettings) -> GpsAlertSettings) = viewModel.setGpsAlerts(block(alerts))
    val context = LocalContext.current
    val speaker = rememberSpeaker()
    val speakerState by speaker.state.collectAsStateWithLifecycle()
    fun say(text: String) = speaker.speak(text, settings.speechRate, settings.speechPitch)

    SwitchSetting("Alert when the GPS signal is lost or back", alerts.enabled) { on -> change { it.copy(enabled = on) } }
    Description(
        "While tracking, Guru tells you when no usable position has come for a while, for example in a tunnel or " +
            "under thick trees, and again when the signal is back. Positions too inaccurate to record count as no " +
            "signal. Nothing is said while waiting for GPS at the start or while paused.",
    )
    CustomNumberSetting(
        title = "Lost after",
        options = GpsAlerts.SECONDS_OPTIONS,
        selected = alerts.lostSeconds,
        onSelect = { seconds -> change { it.copy(lostSeconds = seconds) } },
        label = GpsAlerts::secondsLabel,
        customTitle = "Signal lost after",
        customSuffix = "s",
        parse = GpsAlerts::parseSeconds,
        invalidMessage = "Enter ${GpsAlerts.MIN_SECONDS} to ${GpsAlerts.MAX_SECONDS} seconds",
    )
    val effective = GpsAlerts.lostAfterMs(alerts.lostSeconds, settings.gpsIntervalSeconds) / 1_000
    if (effective > alerts.lostSeconds) {
        Description(
            "With a position every ${settings.gpsIntervalSeconds} s (set under GPS and tracking), the signal counts " +
                "as lost after ${GpsAlerts.secondsLabel(effective.toInt())}.",
        )
    }

    for (lost in listOf(true, false)) {
        // Keyed, so each section keeps its own text draft.
        key(lost) {
            HorizontalDivider()
            SectionTitle(if (lost) "When the signal is lost" else "When the signal is back")
            val use = if (lost) SoundUse.GPS_LOST else SoundUse.GPS_REGAINED
            SwitchSetting(
                "Play a sound",
                if (lost) alerts.lostSound else alerts.regainedSound,
                onCheckedChange = { on -> change { if (lost) it.copy(lostSound = on) else it.copy(regainedSound = on) } },
                test = TestKind.SOUND to { Sounds.play(context, settings, use) },
            )
            SoundChoiceItem(settings, use) { onOpenSound(use) }
            val voice = if (lost) alerts.lostVoice else alerts.regainedVoice
            val saved = if (lost) alerts.lostText else alerts.regainedText
            SwitchSetting(
                "Speak",
                voice,
                onCheckedChange = { on -> change { if (lost) it.copy(lostVoice = on) else it.copy(regainedVoice = on) } },
                test = TestKind.SOUND to { say(saved) },
            )
            if (voice) {
                // The draft keeps typing smooth; every change is also saved.
                var draft by remember { mutableStateOf<String?>(null) }
                val text = draft ?: saved
                OutlinedTextField(
                    value = text,
                    onValueChange = { new ->
                        draft = new
                        change { if (lost) it.copy(lostText = new) else it.copy(regainedText = new) }
                    },
                    label = { Text("What is said") },
                    placeholder = { Text(if (lost) GpsAlerts.DEFAULT_LOST_TEXT else GpsAlerts.DEFAULT_REGAINED_TEXT) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = {
                        IconButton(onClick = { say(text) }, enabled = speakerState != SpeakerState.UNAVAILABLE && text.isNotBlank()) {
                            Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Speak it")
                        }
                    },
                )
            }
        }
    }
    Description("Speech rate and pitch are set under Voice. Speech waits for anything already being said.")
}
