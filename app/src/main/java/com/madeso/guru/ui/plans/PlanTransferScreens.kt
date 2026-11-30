package com.madeso.guru.ui.plans

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.madeso.guru.domain.ActivityType
import com.madeso.guru.domain.EventSchedule
import com.madeso.guru.domain.IntervalData
import com.madeso.guru.domain.PlanEvent
import com.madeso.guru.domain.PlanEventData
import com.madeso.guru.domain.PlanPackage
import com.madeso.guru.domain.PlanTransfer
import com.madeso.guru.domain.Plans
import com.madeso.guru.domain.SectionData
import com.madeso.guru.domain.SectionGoal
import com.madeso.guru.domain.SectionTypeData
import com.madeso.guru.domain.SectionTypeMatch
import com.madeso.guru.ui.common.BackTopBar
import com.madeso.guru.ui.common.formatDateTime
import com.madeso.guru.ui.common.icon
import com.madeso.guru.ui.intervals.IntervalBar
import com.madeso.guru.ui.theme.GuruTheme
import com.madeso.guru.ui.transfer.formatSize
import kotlinx.coroutines.launch
import java.time.DayOfWeek

/** Shows a plan's contents and copies it to the clipboard or saves it as a file. */
@Composable
fun PlanExportScreen(onBack: () -> Unit, viewModel: PlanExportViewModel = viewModel(factory = PlanExportViewModel.Factory)) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(PlanTransfer.MIME_TYPE)) { uri ->
        val text = state.text
        if (uri != null && text != null) {
            scope.launch {
                val error = viewModel.save(uri, text)
                Toast.makeText(context, error?.let { "Export failed: $it" } ?: "Saved the plan", Toast.LENGTH_SHORT).show()
            }
        }
    }
    Scaffold(topBar = { BackTopBar("Export plan", onBack) }) { padding ->
        val pkg = state.pkg
        val text = state.text
        when {
            state.loading -> Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            pkg == null || text == null -> Box(Modifier.padding(padding).fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Text("This plan can't be exported. It may have been deleted.")
            }
            else -> Column(
                Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                PlanPackageSummary(pkg)
                Text(
                    "The weeks, events (with their suggested days) and intervals with their section types are included. " +
                        "Whether you follow the plan, your chosen days and what you marked done stay on this device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text("Size: ${formatSize(text.toByteArray(Charsets.UTF_8).size)}", style = MaterialTheme.typography.bodyMedium)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(
                        onClick = {
                            try {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("Guru plan", text))
                                Toast.makeText(context, "Copied the plan", Toast.LENGTH_SHORT).show()
                            } catch (e: Exception) {
                                viewModel.reportClipboardFailure(e)
                                Toast.makeText(context, "Couldn't copy; save it as a file instead", Toast.LENGTH_LONG).show()
                            }
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = null, Modifier.padding(end = 8.dp))
                        Text("Copy")
                    }
                    Button(onClick = { saveLauncher.launch(viewModel.fileName()) }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.Save, contentDescription = null, Modifier.padding(end = 8.dp))
                        Text("Save to file")
                    }
                }
                Text(
                    "Open the file or the copied text with Import plan on the Training plans screen, on this or another phone.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Opens a Guru plan file or pasted text, previews what will be added, and imports it as a new plan. */
@Composable
fun PlanImportScreen(
    onBack: () -> Unit,
    onImported: (Long) -> Unit,
    viewModel: PlanImportViewModel = viewModel(factory = PlanImportViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val openLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.openFile(uri)
    }
    val openFile = { openLauncher.launch(arrayOf(PlanTransfer.MIME_TYPE, "text/plain", "application/octet-stream")) }
    val paste = {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        viewModel.paste(clipboard.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString())
    }
    Scaffold(topBar = { BackTopBar("Import plan", onBack) }) { padding ->
        when (val current = state) {
            PlanImportState.Empty -> ChoosePlanSource(null, openFile, paste, Modifier.padding(padding))
            is PlanImportState.Failed -> ChoosePlanSource(current.message, openFile, paste, Modifier.padding(padding))
            PlanImportState.Reading -> Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            is PlanImportState.Preview -> PlanImportPreview(
                preview = current,
                busy = busy,
                onName = viewModel::setName,
                onCancel = viewModel::clear,
                onImport = {
                    scope.launch {
                        viewModel.import().fold(
                            onSuccess = { id ->
                                Toast.makeText(context, "Imported the plan", Toast.LENGTH_SHORT).show()
                                onImported(id)
                            },
                            onFailure = { Toast.makeText(context, "Import failed: ${it.message}", Toast.LENGTH_LONG).show() },
                        )
                    }
                },
                modifier = Modifier.padding(padding),
            )
        }
    }
}

@Composable
private fun ChoosePlanSource(error: String?, onOpenFile: () -> Unit, onPaste: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            "Import a training plan exported from Guru, from a file or from copied text. You'll see what it holds before anything is stored.",
            style = MaterialTheme.typography.bodyMedium,
        )
        if (error != null) WarningCard(error)
        Button(onClick = onOpenFile, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.FileOpen, contentDescription = null, Modifier.padding(end = 8.dp))
            Text("Open file")
        }
        OutlinedButton(onClick = onPaste, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.ContentPaste, contentDescription = null, Modifier.padding(end = 8.dp))
            Text("Paste from clipboard")
        }
    }
}

@Composable
private fun WarningCard(message: String) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer)
            Text(message, color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun PlanImportPreview(
    preview: PlanImportState.Preview,
    busy: Boolean,
    onName: (String) -> Unit,
    onCancel: () -> Unit,
    onImport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OutlinedTextField(
            preview.name,
            onName,
            label = { Text("Name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            supportingText = if (preview.sameName && preview.name.trim().equals(preview.pkg.name.trim(), ignoreCase = true)) {
                { Text("You already have a plan with this name; the import is added next to it.") }
            } else {
                null
            },
        )
        if (preview.pkg.exportedAt > 0) {
            Text("Exported ${formatDateTime(preview.pkg.exportedAt)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        preview.warnings.forEach { WarningCard(it) }
        PlanPackageSummary(preview.pkg)
        if (preview.types.isNotEmpty()) {
            Text("Section types", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            for (match in preview.types) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(12.dp).padding(1.dp)) {
                        Card(colors = CardDefaults.cardColors(containerColor = Color(match.type.color)), modifier = Modifier.fillMaxSize()) {}
                    }
                    Text(
                        "${match.type.name}: " + if (match.existingId != null) "uses your section type of that name" else "will be added",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
        Text(
            "Added as a new plan that you don't follow yet. When you start it, you confirm or change the suggested days.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End)) {
            TextButton(onClick = onCancel, enabled = !busy) { Text("Choose another") }
            Button(onClick = onImport, enabled = !busy) {
                if (busy) CircularProgressIndicator(Modifier.height(18.dp).padding(end = 8.dp), strokeWidth = 2.dp)
                Text("Import")
            }
        }
    }
}

/** The plan's name, description and each week's events with their intervals. */
@Composable
private fun PlanPackageSummary(pkg: PlanPackage) {
    val locale = LocalConfiguration.current.locales[0]
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(pkg.name, style = MaterialTheme.typography.titleMedium)
            if (pkg.description.isNotBlank()) Text(pkg.description, style = MaterialTheme.typography.bodyMedium)
            val intervals = pkg.events.count { it.interval != null }
            Text(
                "${pkg.weeks} week${if (pkg.weeks == 1) "" else "s"} · ${pkg.events.size} event${if (pkg.events.size == 1) "" else "s"}" +
                    if (intervals > 0) " · $intervals with intervals" else "",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val byWeek = pkg.events.groupBy { it.week }
            for (week in 1..pkg.weeks) {
                Text("Week $week", style = MaterialTheme.typography.titleSmall)
                val events = byWeek[week].orEmpty()
                if (events.isEmpty()) {
                    Text("No events", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                for (data in events) {
                    val event = data.toPlanEvent()
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                        Icon(event.type.icon, contentDescription = null, Modifier.size(20.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            val schedule = event.schedule
                            Text(Plans.eventTitle(event, locale), style = MaterialTheme.typography.bodyMedium)
                            Text(
                                listOfNotNull(
                                    (if (schedule is EventSchedule.OnDay) "Suggested " else "") + Plans.scheduleText(schedule, locale),
                                    data.interval?.let { "${it.sections.size} section${if (it.sections.size == 1) "" else "s"}" },
                                ).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            data.interval?.takeIf { it.sections.isNotEmpty() }?.let { interval ->
                                IntervalBar(interval.sections.map { s -> (s.type?.color ?: 0xFF9E9E9E.toInt()) to s.goal() })
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun SectionData.goal(): SectionGoal = durationMs?.let { SectionGoal.Time(it) } ?: SectionGoal.Distance(distanceMeters ?: 0.0)

private fun PlanEventData.toPlanEvent(): PlanEvent = PlanEvent(
    id = 0,
    week = week,
    position = position,
    title = title,
    type = ActivityType.fromName(type) ?: ActivityType.fallback,
    schedule = dayOfWeek?.let { EventSchedule.OnDay(DayOfWeek.of(it), timeMinutes) } ?: EventSchedule.PerWeek(timesPerWeek),
)

private val SampleRun = SectionTypeData("Run", 0xFF1E88E5.toInt())
private val SampleWalk = SectionTypeData("Walk", 0xFF43A047.toInt())
private val SamplePlan = PlanPackage(
    name = "Beginner 5K",
    description = "Run three times a week.",
    weeks = 2,
    events = listOf(
        PlanEventData(1, 0, null, ActivityType.RUN.name, dayOfWeek = 1, timeMinutes = 7 * 60 + 30,
            interval = IntervalData("Week 1", sections = listOf(SectionData(SampleWalk, durationMs = 300_000), SectionData(SampleRun, durationMs = 60_000)))),
        PlanEventData(1, 1, "Long walk", ActivityType.WALK.name, timesPerWeek = 2),
        PlanEventData(2, 0, null, ActivityType.RUN.name, timesPerWeek = 3),
    ),
)

@Preview(showBackground = true)
@Composable
private fun PlanImportPreviewPreview() {
    GuruTheme {
        PlanImportPreview(
            PlanImportState.Preview(SamplePlan, listOf("Unknown activity type KITE, imported as Other"), listOf(SectionTypeMatch(SampleRun, 1), SectionTypeMatch(SampleWalk, null)), sameName = true),
            busy = false,
            onName = {},
            onCancel = {},
            onImport = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun ChoosePlanSourcePreview() {
    GuruTheme { ChoosePlanSource("This isn't a Guru plan file", {}, {}) }
}
