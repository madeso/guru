package com.madeso.guru.ui.health

import com.madeso.guru.domain.ExistingMatch
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.madeso.guru.domain.ActivityType
import com.madeso.guru.domain.DuplicateRules
import com.madeso.guru.domain.ExistingActivity
import com.madeso.guru.domain.Formatters
import com.madeso.guru.domain.HealthImport
import com.madeso.guru.domain.HealthSync
import com.madeso.guru.domain.ImportDecision
import com.madeso.guru.domain.ImportPlanItem
import com.madeso.guru.domain.ImportSession
import com.madeso.guru.domain.RouteAvailability
import com.madeso.guru.ui.common.BackTopBar
import com.madeso.guru.ui.common.MenuAction
import com.madeso.guru.ui.common.formatDateTime
import com.madeso.guru.ui.theme.GuruTheme
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private enum class PreviewFilter(val label: String) { IMPORTED("Imported"), SKIPPED("Skipped"), ALL("All") }

/**
 * Shows what importing from Health Connect will do with every workout found, and the settings that decide it
 * (same-workout detection, preferred app, skipped apps), before anything is stored.
 */
@Composable
fun HealthImportScreen(onBack: () -> Unit, viewModel: HealthImportViewModel = viewModel(factory = HealthImportViewModel.Factory)) {
    val preview by viewModel.preview.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var filter by rememberSaveable { mutableStateOf(PreviewFilter.IMPORTED) }
    val toImport = preview.toImport.size

    Scaffold(
        topBar = {
            BackTopBar(
                "Import preview",
                onBack,
                menu = listOf(MenuAction("Read Health Connect again", Icons.Filled.Refresh) { viewModel.reload() }),
            )
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Button(
                    onClick = {
                        scope.launch {
                            val message = viewModel.import()
                            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                            onBack()
                        }
                    },
                    enabled = !busy && !preview.loading && toImport > 0,
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp),
                ) { Text(if (busy) "Importing…" else if (toImport == 0) "Nothing to import" else "Import $toImport workouts") }
            }
        },
    ) { padding ->
        LazyColumn(
            Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(
                    if (viewModel.allHistory) "All history in Health Connect" else "The last ${HealthSync.DEFAULT_IMPORT_DAYS} days in Health Connect",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            when {
                preview.loading -> item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text("Reading Health Connect…", Modifier.padding(start = 12.dp))
                    }
                }
                preview.error != null -> item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(preview.error.orEmpty(), color = MaterialTheme.colorScheme.error)
                        OutlinedButton(onClick = viewModel::reload) { Text("Try again") }
                    }
                }
                else -> {
                    item { Summary(preview.plan) }
                    item {
                        RulesCard(
                            preview = preview,
                            onRules = viewModel::setDuplicateRules,
                            onExistingMatch = viewModel::setExistingMatch,
                            onPreferred = viewModel::setPreferredSourceApp,
                            onSkip = viewModel::setAppSkipped,
                        )
                    }
                    item {
                        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                            PreviewFilter.entries.forEachIndexed { index, option ->
                                SegmentedButton(
                                    selected = filter == option,
                                    onClick = { filter = option },
                                    shape = SegmentedButtonDefaults.itemShape(index, PreviewFilter.entries.size),
                                ) { Text(option.label, maxLines = 1) }
                            }
                        }
                    }
                    val shown = preview.plan.filter {
                        when (filter) {
                            PreviewFilter.IMPORTED -> it.decision.imports
                            PreviewFilter.SKIPPED -> !it.decision.imports
                            PreviewFilter.ALL -> true
                        }
                    }.asReversed()
                    if (shown.isEmpty()) {
                        item { Text("No workouts here.", style = MaterialTheme.typography.bodyMedium) }
                    }
                    items(shown, key = { it.session.id }) { SessionRow(it) }
                }
            }
        }
    }
}


@Composable
private fun Summary(plan: List<ImportPlanItem>) {
    val imported = plan.count { it.decision.imports }
    val marked = plan.count { it.decision is ImportDecision.ImportAsDuplicate }
    val reasons = plan.filterNot { it.decision.imports }.groupingBy { skipReason(it.decision) }.eachCount()
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text("${plan.size} workouts found, $imported will be imported", style = MaterialTheme.typography.titleMedium)
        if (marked > 0) {
            Text(
                "$marked of them marked as potential duplicates of activities in Guru",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        for ((reason, count) in reasons) {
            Text("$count $reason", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun skipReason(decision: ImportDecision): String = when (decision) {
    ImportDecision.Import, is ImportDecision.ImportAsDuplicate -> "imported"
    ImportDecision.AlreadyInGuru -> "already in Guru"
    ImportDecision.Invalid -> "without a duration"
    ImportDecision.SkippedApp -> "from skipped apps"
    is ImportDecision.SameAsActivity -> "the same workout as an activity in Guru"
    is ImportDecision.SameAsSession -> "the same workout as another app's copy"
}

@Composable
private fun RulesCard(
    preview: ImportPreview,
    onRules: (DuplicateRules) -> Unit,
    onExistingMatch: (ExistingMatch) -> Unit,
    onPreferred: (String?) -> Unit,
    onSkip: (packageName: String, skipped: Boolean) -> Unit,
) {
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("How workouts are chosen", style = MaterialTheme.typography.titleSmall)
            Text(
                "Changes are saved and the list below follows them.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            DuplicateRulesSetting(preview.settings.duplicateRules, onRules)
            if (preview.settings.duplicateRules.enabled) ExistingMatchSetting(preview.settings.existingMatch, onExistingMatch)
            if (preview.settings.duplicateRules.enabled) {
                PreferredSourceSetting(preview.settings.preferredSourceApp, preview.apps.map { it.app }.distinct(), onPreferred)
            }
            if (preview.apps.isNotEmpty()) {
                HorizontalDivider()
                Text("Apps", style = MaterialTheme.typography.bodyLarge)
                Text(
                    "Turn off apps whose workouts you don't want, e.g. ones that log every walk.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                for (app in preview.apps) {
                    AppImportRow(app.app, "${app.sessions} workouts", imported = !app.skipped) { onSkip(app.packageName, !it) }
                }
            }
        }
    }
}

private val clock: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

private fun clockTime(epochMs: Long): String = clock.format(Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()))

@Composable
private fun SessionRow(item: ImportPlanItem) {
    val session = item.session
    val decision = item.decision
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("${session.app} • ${HealthSync.exerciseTypeName(session.exerciseType)}", style = MaterialTheme.typography.bodyLarge)
            session.title?.let { Text("\u201c$it\u201d", style = MaterialTheme.typography.bodySmall) }
            Text(
                "${formatDateTime(session.start)}–${clockTime(session.end)} (${Formatters.duration((session.end - session.start).coerceAtLeast(0))})",
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                listOfNotNull(session.device, session.route.label).joinToString(" • "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                decisionText(decision),
                style = MaterialTheme.typography.bodyMedium,
                color = if (decision.imports) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun decisionText(decision: ImportDecision): String = when (decision) {
    ImportDecision.Import -> "Will be imported"
    is ImportDecision.ImportAsDuplicate -> {
        val activity = decision.activity
        val from = if (activity.app == HealthImport.GURU_APP) "recorded in Guru" else "imported from ${activity.app}"
        "Will be imported, marked as a potential duplicate of the ${activity.type.label.lowercase()} ${formatDateTime(activity.start)}, " +
            "$from (${decision.overlapPercent}% overlap)"
    }
    ImportDecision.AlreadyInGuru -> "Skipped: already in Guru"
    ImportDecision.Invalid -> "Skipped: it ends when it starts"
    ImportDecision.SkippedApp -> "Skipped: you skip this app"
    is ImportDecision.SameAsActivity -> {
        val activity = decision.activity
        val from = if (activity.app == HealthImport.GURU_APP) "recorded in Guru" else "imported from ${activity.app}"
        "Skipped: same workout as the ${activity.type.label.lowercase()} ${formatDateTime(activity.start)}, $from " +
            "(${decision.overlapPercent}% overlap)"
    }
    is ImportDecision.SameAsSession -> "Skipped: same workout as ${decision.app}'s copy, imported instead (${decision.overlapPercent}% overlap)"
}

@Preview(showBackground = true)
@Composable
private fun SessionRowPreview() {
    val session = ImportSession(
        id = "a",
        packageName = "com.fitbit",
        app = "Fitbit",
        device = "Watch • Google Pixel Watch 3 • detected automatically",
        exerciseType = 79,
        title = null,
        start = 1_700_000_000_000,
        end = 1_700_001_800_000,
        route = RouteAvailability.NONE,
    )
    GuruTheme {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SessionRow(ImportPlanItem(session, ImportDecision.Import))
            SessionRow(
                ImportPlanItem(
                    session.copy(id = "b"),
                    ImportDecision.SameAsActivity(ExistingActivity(1, ActivityType.WALK, session.start, session.end, "Guru"), 92),
                ),
            )
        }
    }
}
