package com.madeso.guru.ui.health

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.madeso.guru.domain.DuplicateRules
import com.madeso.guru.domain.ExistingMatch
import com.madeso.guru.domain.OverlapBasis
import com.madeso.guru.ui.theme.GuruTheme
import kotlin.math.roundToInt

/** How workouts of different apps are found to be the same workout, used by import and Choose source. */
@Composable
fun DuplicateRulesSetting(rules: DuplicateRules, onChange: (DuplicateRules) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text("Detect the same workout", style = MaterialTheme.typography.bodyLarge)
                Text(
                    if (rules.enabled) {
                        "A workout overlapping one from another app, or an activity already in Guru, is imported only once. " +
                            "Workouts from the same app are never treated as the same workout."
                    } else {
                        "Every workout is imported, even when another app or Guru recorded the same one."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = rules.enabled, onCheckedChange = { onChange(rules.copy(enabled = it)) })
        }
        if (!rules.enabled) return@Column
        Text("Overlap measured against the", style = MaterialTheme.typography.labelMedium)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            OverlapBasis.entries.forEachIndexed { index, basis ->
                SegmentedButton(
                    selected = rules.basis == basis,
                    onClick = { onChange(rules.copy(basis = basis)) },
                    shape = SegmentedButtonDefaults.itemShape(index, OverlapBasis.entries.size),
                ) { Text(basis.label, maxLines = 1) }
            }
        }
        Text(rules.basis.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        // Committed when the finger lifts, so dragging doesn't write the setting on every step.
        var percent by remember(rules.minOverlapPercent) { mutableFloatStateOf(rules.minOverlapPercent.toFloat()) }
        Text("At least ${percent.roundToInt()}% overlap", style = MaterialTheme.typography.labelMedium)
        Slider(
            value = percent,
            onValueChange = { percent = (it / 5).roundToInt() * 5f },
            onValueChangeFinished = { onChange(rules.copy(minOverlapPercent = percent.roundToInt())) },
            valueRange = DuplicateRules.MIN_OVERLAP_PERCENT.toFloat()..100f,
            steps = (100 - DuplicateRules.MIN_OVERLAP_PERCENT) / 5 - 1,
        )
    }
}

/** What an import does with a workout that is the same as an activity already in Guru. */
@Composable
fun ExistingMatchSetting(selected: ExistingMatch, onSelect: (ExistingMatch) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("When it matches an activity already in Guru", style = MaterialTheme.typography.bodyLarge)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            ExistingMatch.entries.forEachIndexed { index, option ->
                SegmentedButton(
                    selected = selected == option,
                    onClick = { onSelect(option) },
                    shape = SegmentedButtonDefaults.itemShape(index, ExistingMatch.entries.size),
                ) { Text(option.label, maxLines = 1) }
            }
        }
        Text(
            selected.description + ". Guru's own copies in Health Connect are always skipped.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * Which app's version of a workout is imported when several apps recorded it. Without a choice the version
 * with a route wins. [apps] are the apps to offer.
 */
@Composable
fun PreferredSourceSetting(selected: String?, apps: List<String>, onSelect: (String?) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("When several apps recorded the same workout", style = MaterialTheme.typography.bodyLarge)
        Box {
            OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
                Text(selected?.let { "Prefer $it" } ?: "Prefer the version with a route")
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                DropdownMenuItem(text = { Text("Prefer the version with a route") }, onClick = {
                    onSelect(null)
                    expanded = false
                })
                for (app in (apps + listOfNotNull(selected)).distinct()) {
                    DropdownMenuItem(text = { Text("Prefer $app") }, onClick = {
                        onSelect(app)
                        expanded = false
                    })
                }
            }
        }
        Text(
            "Without the preferred app, the version with a route wins, then the longest. You can also switch a " +
                "single activity with Choose source." +
                if (apps.isEmpty()) " Apps appear here once workouts have been found from them." else "",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** An app workouts can be imported from; switching it off skips all its workouts. */
@Composable
fun AppImportRow(app: String, detail: String?, imported: Boolean, onChange: (imported: Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(app, style = MaterialTheme.typography.bodyLarge)
            Text(
                listOfNotNull(detail, if (imported) null else "Skipped").joinToString(" • ").ifEmpty { "Imported" },
                style = MaterialTheme.typography.bodySmall,
                color = if (imported) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
            )
        }
        Switch(checked = imported, onCheckedChange = onChange)
    }
}

@Preview(showBackground = true)
@Composable
private fun DuplicateRulesSettingPreview() {
    GuruTheme {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            DuplicateRulesSetting(DuplicateRules()) {}
            AppImportRow("Fitbit", "12 workouts", imported = false) {}
        }
    }
}
