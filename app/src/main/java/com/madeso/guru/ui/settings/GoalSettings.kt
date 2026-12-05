package com.madeso.guru.ui.settings

import com.madeso.guru.domain.SoundUse
import com.madeso.guru.ui.sound.SoundChoiceItem
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.madeso.guru.data.settings.AppSettings
import com.madeso.guru.domain.ActivityGoals
import com.madeso.guru.domain.GoalReachedAction
import com.madeso.guru.tracking.SpeakerState
import com.madeso.guru.tracking.AlertNotifications
import com.madeso.guru.sound.Sounds
import com.madeso.guru.domain.ActivityGoal
import com.madeso.guru.ui.common.TestKind
import com.madeso.guru.ui.common.rememberNotificationTester
import androidx.compose.ui.platform.LocalContext

/** What happens when the goal set on the start screen is reached, and whether it is filled in again next time. */
@Composable
internal fun GoalSettings(settings: AppSettings, viewModel: SettingsViewModel, onOpenSound: () -> Unit = {}) {
    Description(
        "A goal is a time and/or distance, optionally with heart rate and pace or speed ranges, set on the Track " +
            "screen for an activity without an interval. The goal is reached when every time and distance set is.",
    )
    SectionTitle("When the goal is reached")
    val context = LocalContext.current
    val testNotification = rememberNotificationTester(AlertNotifications.GOAL_CHANNEL_ID)
    SwitchSetting("Show a notification", settings.goalNotify, onCheckedChange = viewModel::setGoalNotify, test = TestKind.NOTIFICATION to {
            testNotification {
                AlertNotifications.showGoal(
                    context,
                    AlertNotifications.Summary("Run", 5_000.0, 30 * 60_000L, settings.units),
                    settings.savedGoal ?: ActivityGoal(timeMs = 30 * 60_000L, distanceMeters = 5_000.0),
                    settings.goalAction,
                )
            }
        },
    )
    SwitchSetting("Play a sound", settings.goalSound, onCheckedChange = viewModel::setGoalSound, test = TestKind.SOUND to {
        Sounds.play(context, settings, SoundUse.GOAL)
    })
    SoundChoiceItem(settings, SoundUse.GOAL, onOpenSound)
    SwitchSetting("Speak", settings.goalVoice, viewModel::setGoalVoice)
    if (settings.goalVoice) {
        val speaker = rememberSpeaker()
        val state by speaker.state.collectAsStateWithLifecycle()
        // The draft keeps typing smooth; every change is also saved.
        var draft by remember { mutableStateOf<String?>(null) }
        val text = draft ?: settings.goalSpeech
        OutlinedTextField(
            value = text,
            onValueChange = {
                draft = it
                viewModel.setGoalSpeech(it)
            },
            label = { Text("What is said") },
            placeholder = { Text(ActivityGoals.DEFAULT_SPEECH) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            trailingIcon = {
                IconButton(
                    onClick = { speaker.speak(text.ifBlank { ActivityGoals.DEFAULT_SPEECH }, settings.speechRate, settings.speechPitch) },
                    enabled = state != SpeakerState.UNAVAILABLE,
                ) { Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Speak") }
            },
        )
        Description("Speech rate and pitch are set under Voice.")
    }
    Column(Modifier.selectableGroup()) {
        Text("Then", style = MaterialTheme.typography.bodyLarge)
        for (action in GoalReachedAction.entries) {
            Row(
                Modifier.fillMaxWidth().selectable(
                    selected = settings.goalAction == action,
                    onClick = { viewModel.setGoalAction(action) },
                    role = Role.RadioButton,
                ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = settings.goalAction == action, onClick = null)
                Text(action.label, Modifier.padding(start = 12.dp))
            }
        }
    }

    HorizontalDivider()
    SectionTitle("Next time")
    SwitchSetting("Remember the last goal", settings.rememberGoal, viewModel::setRememberGoal)
    Description(
        settings.savedGoal?.let { "Filled in on the Track screen: " + ActivityGoals.describe(it, settings.units) + "." }
            ?: "When on, the goal you set is filled in again for the next activity. The goal dialog has the same choice.",
    )
}
