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
import com.madeso.guru.domain.GpsInfo
import com.madeso.guru.domain.RouteAlert
import com.madeso.guru.domain.RouteAlertSettings
import com.madeso.guru.domain.RouteFollowing
import com.madeso.guru.domain.SoundUse
import com.madeso.guru.sound.Sounds
import com.madeso.guru.tracking.SpeakerState
import com.madeso.guru.ui.common.TestKind
import com.madeso.guru.ui.sound.SoundChoiceItem

/** Guidance while following a route: leaving and rejoining it, and turns ahead, each with a sound and/or speech. */
@Composable
internal fun RouteGuidanceSettings(settings: AppSettings, viewModel: SettingsViewModel, onOpenSound: (SoundUse) -> Unit) {
    val alerts = settings.routeAlerts
    fun change(block: (RouteAlertSettings) -> RouteAlertSettings) = viewModel.setRouteAlerts(block(alerts))
    val context = LocalContext.current
    val speaker = rememberSpeaker()
    val speakerState by speaker.state.collectAsStateWithLifecycle()
    fun length(meters: Int) = GpsInfo.length(meters.toDouble(), settings.units)

    /** [text] as tracking would say it, with an example distance. */
    fun say(alert: RouteAlert, text: String) {
        val distance = when (alert) {
            RouteAlert.TURN_LEFT, RouteAlert.TURN_RIGHT -> alerts.turnWarningMeters.toDouble()
            RouteAlert.OFF_ROUTE -> alerts.offRouteMeters.toDouble()
            RouteAlert.BACK_ON_ROUTE -> null
        }
        speaker.speak(RouteFollowing.render(text, distance, settings.units, settings.speechPhrases), settings.speechRate, settings.speechPitch)
    }

    SwitchSetting("Guide along routes", alerts.enabled) { on -> change { it.copy(enabled = on) } }
    Description(
        "While following a route, Guru tells you when you leave it, when you are back on it, and before it turns " +
            "left or right. Nothing is said before you first reach the route or while paused. The tracking screen " +
            "always shows where you are on the route, what is left and a line to the route.",
    )
    DropdownSetting(
        title = "Off route after",
        options = RouteFollowing.OFF_ROUTE_OPTIONS,
        selected = alerts.offRouteMeters,
        onSelect = { meters -> change { it.copy(offRouteMeters = meters) } },
        label = ::length,
    )
    Description(
        "How far from the route counts as having left it. Back on the route is within " +
            "${length((alerts.offRouteMeters * RouteFollowing.BACK_SHARE).toInt())}. Larger values allow for poor GPS and wide roads.",
    )
    DropdownSetting(
        title = "Announce turns",
        options = RouteFollowing.TURN_WARNING_OPTIONS,
        selected = alerts.turnWarningMeters,
        onSelect = { meters -> change { it.copy(turnWarningMeters = meters) } },
        label = { "${length(it)} before" },
    )
    Description("A turn is a bend of at least ${RouteFollowing.MIN_TURN_DEGREES.toInt()}°. Turns aren't announced while going against the route.")

    for (alert in RouteAlert.entries) {
        // Keyed, so each section keeps its own text draft.
        key(alert) {
            val cue = alerts.cue(alert)
            HorizontalDivider()
            SectionTitle(alert.title)
            SwitchSetting(
                "Play a sound",
                cue.sound,
                onCheckedChange = { on -> change { it.withCue(alert, cue.copy(sound = on)) } },
                test = TestKind.SOUND to { Sounds.play(context, settings, alert.sound) },
            )
            SoundChoiceItem(settings, alert.sound) { onOpenSound(alert.sound) }
            SwitchSetting(
                "Speak",
                cue.voice,
                onCheckedChange = { on -> change { it.withCue(alert, cue.copy(voice = on)) } },
                test = TestKind.SOUND to { say(alert, cue.text) },
            )
            if (cue.voice) {
                // The draft keeps typing smooth; every change is also saved.
                var draft by remember { mutableStateOf<String?>(null) }
                val text = draft ?: cue.text
                OutlinedTextField(
                    value = text,
                    onValueChange = { new ->
                        draft = new
                        change { it.withCue(alert, cue.copy(text = new)) }
                    },
                    label = { Text("What is said") },
                    placeholder = { Text(alert.defaultText) },
                    supportingText = if (alert == RouteAlert.BACK_ON_ROUTE) null else ({ Text("{distance} is replaced by the distance") }),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = {
                        IconButton(onClick = { say(alert, text) }, enabled = speakerState != SpeakerState.UNAVAILABLE && text.isNotBlank()) {
                            Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Speak it")
                        }
                    },
                )
            }
        }
    }
    Description("Speech rate, pitch and unit wording are set under Voice. Speech waits for anything already being said.")
}
