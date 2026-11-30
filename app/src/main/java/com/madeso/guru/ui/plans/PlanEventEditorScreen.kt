package com.madeso.guru.ui.plans

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.madeso.guru.data.settings.effectiveWeekStart
import com.madeso.guru.domain.ActivityType
import com.madeso.guru.domain.EventSchedule
import com.madeso.guru.domain.PlanEvent
import com.madeso.guru.domain.Plans
import com.madeso.guru.ui.common.BackTopBar
import com.madeso.guru.ui.common.HoursMinutesField
import com.madeso.guru.ui.common.MenuAction
import com.madeso.guru.ui.intervals.IntervalBar
import com.madeso.guru.ui.track.ActivityTypeField
import com.madeso.guru.ui.track.ActivityTypePick
import com.madeso.guru.ui.track.PickedActivityTypeEffect
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.format.TextStyle

/**
 * One plan event: activity type, optional title, when (a weekday with optional time, or a number of times a week)
 * and its own interval, which isn't listed with the other intervals.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlanEventEditorScreen(
    onDone: () -> Unit,
    /** Opens the interval editor for the event's interval ([id] 0 creates one) named [name]. */
    onEditInterval: (id: Long, name: String) -> Unit,
    typePick: ActivityTypePick = ActivityTypePick.None,
    /** An interval saved in the interval editor, once. */
    pickedInterval: Long? = null,
    onPickedIntervalConsumed: () -> Unit = {},
    viewModel: PlanEventEditorViewModel = viewModel(factory = PlanEventEditorViewModel.Factory),
) {
    val typeName by viewModel.type.collectAsStateWithLifecycle()
    val title by viewModel.title.collectAsStateWithLifecycle()
    val onDay by viewModel.onDay.collectAsStateWithLifecycle()
    val day by viewModel.day.collectAsStateWithLifecycle()
    val time by viewModel.time.collectAsStateWithLifecycle()
    val times by viewModel.times.collectAsStateWithLifecycle()
    val notes by viewModel.notes.collectAsStateWithLifecycle()
    val interval by viewModel.interval.collectAsStateWithLifecycle()
    val intervalId by viewModel.intervalId.collectAsStateWithLifecycle()
    val saved by viewModel.savedIntervals.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val type = ActivityType.fromName(typeName) ?: ActivityType.defaultFor()
    val locale = LocalConfiguration.current.locales[0]
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var confirmDelete by remember { mutableStateOf(false) }
    var copyMenu by remember { mutableStateOf(false) }

    PickedActivityTypeEffect(typePick, viewModel::setType)
    LaunchedEffect(pickedInterval) {
        pickedInterval?.let {
            viewModel.setInterval(it)
            onPickedIntervalConsumed()
        }
    }

    val schedule = if (onDay) EventSchedule.OnDay(DayOfWeek.of(day), Plans.parseTime(time)) else EventSchedule.PerWeek(times)
    val defaultTitle = Plans.eventTitle(PlanEvent(0, 1, 0, null, type, schedule), locale)

    Scaffold(
        topBar = {
            BackTopBar(
                if (viewModel.isNew) "New event" else "Edit event",
                onDone,
                menu = if (viewModel.isNew) emptyList() else listOf(MenuAction("Delete event", Icons.Filled.Delete, destructive = true) { confirmDelete = true }),
            ) {
                TextButton(
                    onClick = {
                        scope.launch {
                            if (viewModel.save()) onDone() else Toast.makeText(context, "Enter a valid time of day", Toast.LENGTH_SHORT).show()
                        }
                    },
                    enabled = !onDay || viewModel.timeValid(),
                ) { Text("Save") }
            }
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ActivityTypeField(type, onClick = { typePick.open(type) })
            OutlinedTextField(
                title,
                viewModel::setTitle,
                label = { Text("Title (optional)") },
                placeholder = { Text(defaultTitle) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Text("When", style = MaterialTheme.typography.titleSmall)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                listOf(true to "Suggested day", false to "Times a week").forEachIndexed { i, (value, label) ->
                    SegmentedButton(selected = onDay == value, onClick = { viewModel.setOnDay(value) }, shape = SegmentedButtonDefaults.itemShape(i, 2)) { Text(label) }
                }
            }
            if (onDay) {
                val first = settings.effectiveWeekStart(locale).firstDay
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (i in 0L..6L) {
                        val d = first.plus(i)
                        FilterChip(selected = day == d.value, onClick = { viewModel.setDay(d.value) }, label = { Text(d.getDisplayName(TextStyle.SHORT, locale)) })
                    }
                }
                HoursMinutesField(
                    "Time (optional)",
                    time,
                    viewModel::setTime,
                    modifier = Modifier.fillMaxWidth(),
                    error = if (viewModel.timeValid()) null else "Enter a time of day such as 7 h 30 m",
                    lastField = true,
                )
                Text(
                    "A suggestion: when you start following the plan, you keep this day or move it, together with the plan's other workouts on this day.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (n in 1..Plans.MAX_TIMES_PER_WEEK) {
                        FilterChip(selected = times == n, onClick = { viewModel.setTimes(n) }, label = { Text("${n}×") })
                    }
                }
                Text(
                    "Done on any days of the week; each time is marked on its own.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Text("Interval", style = MaterialTheme.typography.titleSmall)
            val current = interval
            if (current != null && intervalId != null) {
                OutlinedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(current.name, style = MaterialTheme.typography.bodyLarge)
                        IntervalBar(current.sections.map { it.color to it.goal }, height = 8.dp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { onEditInterval(current.id, current.name) }) { Text("Edit interval") }
                            TextButton(onClick = { viewModel.setInterval(null) }) { Text("Remove") }
                        }
                    }
                }
            } else {
                Text(
                    "Optional. The event's own interval, not listed with your other intervals.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { onEditInterval(0, title.ifBlank { defaultTitle }) }) { Text("Create interval") }
                    if (saved.isNotEmpty()) {
                        Box {
                            OutlinedButton(onClick = { copyMenu = true }) { Text("Copy from…") }
                            DropdownMenu(expanded = copyMenu, onDismissRequest = { copyMenu = false }) {
                                for ((id, name) in saved) {
                                    DropdownMenuItem(text = { Text(name) }, onClick = {
                                        copyMenu = false
                                        viewModel.copyInterval(id)
                                    })
                                }
                            }
                        }
                    }
                }
            }
            OutlinedTextField(notes, viewModel::setNotes, label = { Text("Notes (optional)") }, modifier = Modifier.fillMaxWidth())
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete event?") },
            text = { Text("The event and its interval are deleted. Activities are kept.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch {
                        viewModel.delete()
                        onDone()
                    }
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}
