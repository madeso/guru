package com.madeso.guru.ui.plans

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Share
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Upcoming
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.madeso.guru.data.settings.effectiveWeekStart
import com.madeso.guru.domain.EventSchedule
import com.madeso.guru.domain.Formatters
import com.madeso.guru.domain.PlanDays
import com.madeso.guru.domain.Occurrence
import com.madeso.guru.domain.OccurrenceState
import com.madeso.guru.domain.PlanEventStatus
import com.madeso.guru.domain.PlanTemplates
import com.madeso.guru.domain.Plans
import com.madeso.guru.ui.common.BackTopBar
import com.madeso.guru.ui.common.MenuAction
import com.madeso.guru.ui.common.icon
import com.madeso.guru.ui.intervals.IntervalBar
import java.time.DayOfWeek
import java.time.Instant
import java.time.format.TextStyle
import java.time.ZoneId
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

private val dayFormatter: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)

/** All training plans, with where the user is in the ones they follow. */
@Composable
fun PlansScreen(
    onBack: () -> Unit,
    onOpen: (Long) -> Unit,
    onImport: () -> Unit = {},
    viewModel: PlansViewModel = viewModel(factory = PlansViewModel.Factory),
) {
    val plans by viewModel.plans.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var creating by rememberSaveable { mutableStateOf(false) }
    Scaffold(
        topBar = {
            BackTopBar(
                "Training plans",
                onBack,
                menu = listOf(MenuAction("Import plan", Icons.Filled.FileOpen, onClick = onImport)) + PlanTemplates.ALL.map { template ->
                    MenuAction("Add example: ${template.name}", Icons.Filled.Add) {
                        scope.launch { onOpen(viewModel.createFromTemplate(template)) }
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { creating = true },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("New plan") },
            )
        },
    ) { padding ->
        val list = plans
        when {
            list == null -> Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            list.isEmpty() -> Column(
                Modifier.padding(padding).fillMaxSize().padding(32.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    "No plans yet. A plan is a few weeks of workouts, on set days or a number of times a week, each " +
                        "with its own intervals. Follow one to see it on the calendar and get today's workout as a " +
                        "start preset.",
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                for (template in PlanTemplates.ALL) {
                    OutlinedButton(onClick = { scope.launch { onOpen(viewModel.createFromTemplate(template)) } }) {
                        Text("Add example: ${template.name}")
                    }
                }
                TextButton(onClick = onImport) { Text("Import a plan") }
            }
            else -> LazyColumn(
                Modifier.padding(padding).fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(list, key = { it.plan.id }) { item ->
                    Card(Modifier.fillMaxWidth().clickable { onOpen(item.plan.id) }) {
                        Column(Modifier.padding(16.dp)) {
                            Text(item.plan.name, style = MaterialTheme.typography.titleMedium)
                            Text(item.status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
    if (creating) {
        PlanDetailsDialog(
            title = "New plan",
            initialName = "",
            initialDescription = "",
            onDismiss = { creating = false },
            onSave = { name, description ->
                creating = false
                scope.launch { onOpen(viewModel.create(name, description)) }
            },
        )
    }
}

@Composable
private fun PlanDetailsDialog(
    title: String,
    initialName: String,
    initialDescription: String,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(initialName) }
    var description by rememberSaveable { mutableStateOf(initialDescription) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(description, { description = it }, label = { Text("Description (optional)") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { TextButton(onClick = { onSave(name, description) }, enabled = name.isNotBlank()) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/**
 * One plan: follow it, see each week's events and what was done, skipped or missed, and edit weeks and events.
 * Changes are stored right away.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PlanScreen(
    onBack: () -> Unit,
    onEditEvent: (planId: Long, eventId: Long, week: Int) -> Unit,
    onOpenActivity: (Long) -> Unit,
    /** Called after an event was handed to the Track screen. */
    onStarted: () -> Unit,
    onExport: (Long) -> Unit = {},
    viewModel: PlanViewModel = viewModel(factory = PlanViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val tracking by viewModel.tracking.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val locale = LocalConfiguration.current.locales[0]
    var selected by remember { mutableStateOf<List<Occurrence>?>(null) }
    var linking by remember { mutableStateOf<Occurrence?>(null) }
    var editingDetails by rememberSaveable { mutableStateOf(false) }
    var confirm by remember { mutableStateOf<Confirm?>(null) }
    /** Choosing days: to follow from this week (false) or the next (true), or to change them while following (null). */
    var choosingDays by remember { mutableStateOf<DaysRequest?>(null) }
    var everLoaded by remember { mutableStateOf(false) }
    LaunchedEffect(state) {
        if (state != null) everLoaded = true else if (everLoaded) onBack()
    }

    val s = state
    Scaffold(
        topBar = {
            BackTopBar(
                s?.plan?.name ?: "Plan",
                onBack,
                menu = if (s == null) {
                    emptyList()
                } else {
                    listOfNotNull(
                        MenuAction("Edit name and description", Icons.Filled.Edit) { editingDetails = true },
                        MenuAction("Add week", Icons.Filled.Add, onClick = viewModel::addWeek),
                        if (s.start != null && s.suggestedDays.isNotEmpty()) {
                            MenuAction("Change days", Icons.Filled.CalendarMonth) { choosingDays = DaysRequest.Change }
                        } else {
                            null
                        },
                        MenuAction("Export plan", Icons.Filled.Share) { onExport(s.plan.id) },
                        if (s.start != null) MenuAction("Stop following", Icons.Filled.Stop) { confirm = Confirm.StopFollowing } else null,
                        MenuAction("Delete plan", Icons.Filled.Delete, destructive = true) { confirm = Confirm.DeletePlan },
                    )
                },
            )
        },
    ) { padding ->
        if (s == null) {
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        LazyColumn(
            Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "follow") {
                FollowCard(s, viewModel) { nextWeek ->
                    if (s.suggestedDays.isEmpty()) viewModel.follow(nextWeek) else choosingDays = DaysRequest.Follow(nextWeek)
                }
            }
            for (week in 1..s.plan.weeks) {
                val occurrences = s.occurrences.filter { it.event.week == week }
                item(key = "week-$week") {
                    WeekHeader(
                        state = s,
                        week = week,
                        occurrences = occurrences,
                        onAddEvent = { onEditEvent(s.plan.id, 0, week) },
                        onDuplicate = { viewModel.duplicateWeek(week) },
                        onRestart = { confirm = Confirm.RestartWeek(week) },
                        onDelete = { confirm = Confirm.DeleteWeek(week) },
                    )
                }
                if (occurrences.isEmpty()) {
                    item(key = "empty-$week") {
                        TextButton(onClick = { onEditEvent(s.plan.id, 0, week) }) {
                            Icon(Icons.Filled.Add, contentDescription = null)
                            Text("Add event")
                        }
                    }
                }
                items(Plans.byEvent(occurrences), key = { "event-${it.first().event.id}" }) { group ->
                    EventRow(group, s.intervals[group.first().event.intervalId], following = s.start != null, locale) { selected = group }
                }
            }
        }
    }

    selected?.let { group ->
        val following = state?.start != null
        var index by remember(group) { mutableStateOf(Plans.nextInGroup(group).index) }
        val occurrence = group.firstOrNull { it.index == index } ?: group.first()
        ModalBottomSheet(onDismissRequest = { selected = null }) {
            Column(Modifier.navigationBarsPadding().padding(bottom = 16.dp)) {
                Text(
                    if (group.size > 1) Plans.eventTitle(occurrence.event, locale) else Plans.occurrenceTitle(occurrence, locale),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                )
                if (group.size > 1) {
                    FlowRow(Modifier.padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (item in group) {
                            FilterChip(
                                selected = item.index == occurrence.index,
                                onClick = { index = item.index },
                                label = { Text("${item.index + 1}/${item.count}" + (item.state?.let { " · ${it.label}" } ?: "")) },
                                leadingIcon = item.state?.let { st -> { Icon(st.image, contentDescription = null, tint = st.color()) } },
                            )
                        }
                    }
                }
                fun act(block: () -> Unit) {
                    selected = null
                    block()
                }
                if (following && occurrence.state != OccurrenceState.DONE) {
                    SheetAction(
                        Icons.Filled.PlayArrow,
                        "Start now",
                        supporting = if (tracking) "Finish the current activity first" else "Fill in the Track screen and link the activity to the plan",
                        enabled = !tracking,
                    ) { act { viewModel.start(occurrence); onStarted() } }
                }
                occurrence.activityId?.let { id -> SheetAction(Icons.AutoMirrored.Filled.OpenInNew, "Open activity") { act { onOpenActivity(id) } } }
                if (following) {
                    if (occurrence.activityId == null) {
                        SheetAction(Icons.Filled.Link, "Link activity…", supporting = "Mark it done with an activity you already recorded") {
                            act { linking = occurrence }
                        }
                    }
                    if (occurrence.state != OccurrenceState.DONE) {
                        SheetAction(Icons.Filled.CheckCircle, "Mark done") { act { viewModel.setStatus(occurrence, PlanEventStatus.DONE) } }
                    }
                    if (occurrence.state != OccurrenceState.SKIPPED) {
                        SheetAction(Icons.Filled.Block, "Skip") { act { viewModel.setStatus(occurrence, PlanEventStatus.SKIPPED) } }
                    }
                    if (occurrence.state == OccurrenceState.DONE || occurrence.state == OccurrenceState.SKIPPED) {
                        SheetAction(
                            Icons.AutoMirrored.Filled.Undo,
                            "Clear mark",
                            supporting = if (occurrence.activityId != null) "The activity is kept, but no longer linked" else null,
                        ) { act { viewModel.setStatus(occurrence, null) } }
                    }
                }
                SheetAction(Icons.Filled.Edit, "Edit event") { act { onEditEvent(viewModel.planId, occurrence.event.id, occurrence.event.week) } }
                SheetAction(Icons.Filled.Delete, "Delete event", destructive = true) { act { confirm = Confirm.DeleteEvent(occurrence.event.id) } }
            }
        }
    }

    linking?.let { occurrence ->
        LinkActivityDialog(
            occurrence = occurrence,
            viewModel = viewModel,
            locale = locale,
            onDismiss = { linking = null },
            onLink = { id ->
                linking = null
                viewModel.link(occurrence, id)
            },
        )
    }

    choosingDays?.let { request ->
        state?.let { s ->
            FollowDaysDialog(
                request = request,
                suggested = s.suggestedDays,
                initial = if (request is DaysRequest.Change) s.days else emptyMap(),
                firstDay = settings.effectiveWeekStart(locale).firstDay,
                locale = locale,
                onDismiss = { choosingDays = null },
                onConfirm = { days ->
                    choosingDays = null
                    when (request) {
                        is DaysRequest.Follow -> viewModel.follow(request.nextWeek, days)
                        DaysRequest.Change -> viewModel.setDays(days)
                    }
                },
            )
        }
    }

    if (editingDetails) {
        state?.plan?.let { plan ->
            PlanDetailsDialog(
                title = "Edit plan",
                initialName = plan.name,
                initialDescription = plan.description,
                onDismiss = { editingDetails = false },
                onSave = { name, description ->
                    editingDetails = false
                    viewModel.rename(name, description)
                },
            )
        }
    }

    confirm?.let { c ->
        val (title, text, action) = when (c) {
            Confirm.StopFollowing -> Triple("Stop following?", "What was marked done or skipped is cleared. Activities are kept.", "Stop")
            Confirm.DeletePlan -> Triple("Delete plan?", "The plan, its events and their intervals are deleted. Activities are kept.", "Delete")
            is Confirm.RestartWeek -> Triple(
                "Restart week ${c.week}?",
                "Week ${c.week} starts again this week, and the weeks after it move with it. Its done and skipped marks are cleared; activities are kept.",
                "Restart",
            )
            is Confirm.DeleteWeek -> Triple("Delete week ${c.week}?", "Its events are deleted and later weeks move up.", "Delete")
            is Confirm.DeleteEvent -> Triple("Delete event?", "The event and its interval are deleted. Activities are kept.", "Delete")
        }
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(title) },
            text = { Text(text) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirm = null
                        when (c) {
                            Confirm.StopFollowing -> viewModel.stopFollowing()
                            Confirm.DeletePlan -> viewModel.deletePlan()
                            is Confirm.RestartWeek -> viewModel.restartWeek(c.week)
                            is Confirm.DeleteWeek -> viewModel.deleteWeek(c.week)
                            is Confirm.DeleteEvent -> viewModel.deleteEvent(c.id)
                        }
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = if (c is Confirm.RestartWeek) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    ),
                ) { Text(action) }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Cancel") } },
        )
    }
}

/** Picks an already recorded activity to link to [occurrence]; activities from its plan week are shown first. */
@Composable
private fun LinkActivityDialog(occurrence: Occurrence, viewModel: PlanViewModel, locale: Locale, onDismiss: () -> Unit, onLink: (Long) -> Unit) {
    val activities by viewModel.activities.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val linked = viewModel.state.collectAsStateWithLifecycle().value?.details?.logs.orEmpty()
        .mapNotNull { it.activityId }.toSet()
    var onlyItsWeek by rememberSaveable { mutableStateOf(occurrence.weekStart != null) }
    val zone = ZoneId.systemDefault()
    val candidates = remember(activities, onlyItsWeek) {
        Plans.linkCandidates(activities, occurrence, zone, onlyItsWeek, type = { it.type }, startTime = { it.startTime })
    }
    val timeFormat = remember { DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Link activity to ${Plans.occurrenceTitle(occurrence, locale)}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (occurrence.weekStart != null) {
                    FilterChip(selected = onlyItsWeek, onClick = { onlyItsWeek = !onlyItsWeek }, label = { Text("Only week ${occurrence.event.week}") })
                }
                if (candidates.isEmpty()) {
                    Text(
                        if (onlyItsWeek) "No activities in that week." else "No activities yet.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(candidates, key = { it.id }) { activity ->
                        ListItem(
                            leadingContent = { Icon(activity.type.icon, contentDescription = null) },
                            headlineContent = { Text(activity.type.label) },
                            supportingContent = {
                                Text(
                                    listOfNotNull(
                                        timeFormat.format(Instant.ofEpochMilli(activity.startTime).atZone(zone)),
                                        Formatters.distance(activity.distanceMeters, settings.units),
                                        Formatters.duration(activity.durationMs),
                                        if (activity.id in linked) "linked elsewhere, moves here" else null,
                                    ).joinToString(" · "),
                                )
                            },
                            colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                            modifier = Modifier.clickable { onLink(activity.id) },
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

private sealed interface Confirm {
    data object StopFollowing : Confirm
    data object DeletePlan : Confirm
    data class RestartWeek(val week: Int) : Confirm
    data class DeleteWeek(val week: Int) : Confirm
    data class DeleteEvent(val id: Long) : Confirm
}

private sealed interface DaysRequest {
    data class Follow(val nextWeek: Boolean) : DaysRequest
    data object Change : DaysRequest
}

/**
 * Confirms the plan's suggested weekdays, or moves each to another day; all events suggested for a weekday move
 * together.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FollowDaysDialog(
    request: DaysRequest,
    suggested: List<DayOfWeek>,
    initial: Map<DayOfWeek, DayOfWeek>,
    firstDay: DayOfWeek,
    locale: Locale,
    onDismiss: () -> Unit,
    onConfirm: (Map<DayOfWeek, DayOfWeek>) -> Unit,
) {
    val rows = remember(suggested, firstDay) { PlanDays.suggested(suggested, firstDay) }
    var choices by remember(initial) { mutableStateOf(initial) }
    val weekDays = (0L..6L).map { firstDay.plus(it) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (request is DaysRequest.Follow) "Choose your days" else "Change days") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "The plan suggests these days. Keep them or pick the days that suit you; every week's workouts on a suggested day move together." +
                        if (request is DaysRequest.Change) " What you marked done or skipped is kept." else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                for ((day, count) in rows) {
                    val chosen = PlanDays.dayFor(day, choices)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "Suggested ${Plans.dayName(day, locale)} · $count workout${if (count == 1) "" else "s"}",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            for (d in weekDays) {
                                FilterChip(
                                    selected = chosen == d,
                                    onClick = { choices = choices + (day to d) },
                                    label = { Text(d.getDisplayName(TextStyle.SHORT, locale)) },
                                )
                            }
                        }
                    }
                }
                val shared = PlanDays.sharedDays(rows.map { it.first }, choices)
                if (shared.isNotEmpty()) {
                    Text(
                        shared.sortedBy { (it.value - firstDay.value + 7) % 7 }.joinToString { Plans.dayName(it, locale) } +
                            " will have the workouts of several suggested days.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(choices) }) {
                Text(
                    when (request) {
                        is DaysRequest.Follow -> if (request.nextWeek) "Start next week" else "Start this week"
                        DaysRequest.Change -> "Save"
                    },
                )
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun FollowCard(state: PlanState, viewModel: PlanViewModel, onFollow: (nextWeek: Boolean) -> Unit) {
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (state.plan.description.isNotBlank()) Text(state.plan.description, style = MaterialTheme.typography.bodyMedium)
            val start = state.start
            if (start == null) {
                Text(
                    "Not following. Start to see the plan on the calendar and get each day's workout as a start preset." +
                        if (state.suggestedDays.isNotEmpty()) " You can keep the suggested days or pick your own." else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = { onFollow(false) }) { Text("Start this week") }
                    OutlinedButton(onClick = { onFollow(true) }) { Text("Start next week") }
                }
            } else {
                val week = state.currentWeek ?: 1
                Text(
                    when {
                        week < 1 -> "Starts ${dayFormatter.format(start)}"
                        Plans.isFinished(start, state.plan.weeks, state.today) -> "Finished — started ${dayFormatter.format(start)}"
                        else -> "Week $week of ${state.plan.weeks} — started ${dayFormatter.format(start)}"
                    },
                    style = MaterialTheme.typography.titleSmall,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Today's workout as a start preset")
                        Text("Shown under Start presets on the days it's due", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = state.plan.autoPresets, onCheckedChange = viewModel::setAutoPresets)
                }
            }
        }
    }
}

@Composable
private fun WeekHeader(
    state: PlanState,
    week: Int,
    occurrences: List<Occurrence>,
    onAddEvent: () -> Unit,
    onDuplicate: () -> Unit,
    onRestart: () -> Unit,
    onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val current = state.currentWeek == week && state.start?.let { !Plans.isFinished(it, state.plan.weeks, state.today) } == true
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                "Week $week" + if (current) " · this week" else "",
                style = MaterialTheme.typography.titleMedium,
                color = if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                fontWeight = if (current) FontWeight.Bold else FontWeight.Normal,
            )
            val start = state.start
            val details = buildList {
                start?.let { add(dayFormatter.format(Plans.weekStart(it, week)) + " – " + dayFormatter.format(Plans.weekStart(it, week).plusDays(6))) }
                if (start != null && occurrences.isNotEmpty()) {
                    add("${occurrences.count { it.state == OccurrenceState.DONE }}/${occurrences.size} done")
                }
            }
            if (details.isNotEmpty()) Text(details.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "Week $week actions") }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Add event") }, leadingIcon = { Icon(Icons.Filled.Add, null) }, onClick = { menu = false; onAddEvent() })
                DropdownMenuItem(text = { Text("Duplicate week") }, leadingIcon = { Icon(Icons.Filled.ContentCopy, null) }, onClick = { menu = false; onDuplicate() })
                val currentWeek = state.currentWeek
                if (currentWeek != null && week <= currentWeek) {
                    DropdownMenuItem(text = { Text("Restart this week") }, leadingIcon = { Icon(Icons.Filled.Replay, null) }, onClick = { menu = false; onRestart() })
                } else if (currentWeek != null) {
                    DropdownMenuItem(text = { Text("Start this week now") }, leadingIcon = { Icon(Icons.Filled.Upcoming, null) }, onClick = { menu = false; onRestart() })
                }
                if (state.plan.weeks > 1) {
                    DropdownMenuItem(text = { Text("Delete week", color = MaterialTheme.colorScheme.error) }, leadingIcon = { Icon(Icons.Filled.Delete, null, tint = MaterialTheme.colorScheme.error) }, onClick = { menu = false; onDelete() })
                }
            }
        }
    }
}

/** One event: a day event's occurrence, or all occurrences of an event done N times a week, with their progress. */
@Composable
private fun EventRow(group: List<Occurrence>, interval: com.madeso.guru.domain.IntervalPlan?, following: Boolean, locale: Locale, onClick: () -> Unit) {
    val first = group.first()
    val event = first.event
    val state = Plans.groupState(group)
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        ListItem(
            leadingContent = { Icon(event.type.icon, contentDescription = event.type.label) },
            headlineContent = { Text(Plans.eventTitle(event, locale)) },
            supportingContent = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val parts = buildList {
                        val schedule = event.schedule
                        add(
                            if (!following && schedule is EventSchedule.OnDay) "Suggested " + Plans.scheduleText(schedule, locale)
                            else Plans.scheduleText(schedule, locale),
                        )
                        first.date?.let { add(dayFormatter.format(it)) }
                        if (group.size > 1 && following) add("${group.count { it.state == OccurrenceState.DONE }}/${group.size} done")
                        interval?.let { add(it.name) }
                    }
                    Text(parts.joinToString(" · "))
                    if (group.size > 1 && following) {
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            for (item in group) {
                                val st = item.state ?: continue
                                Icon(st.image, contentDescription = "${item.index + 1}: ${st.label}", tint = st.color(), modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                    interval?.let { IntervalBar(it.sections.map { s -> s.color to s.goal }) }
                }
            },
            trailingContent = state?.let {
                {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(it.image, contentDescription = null, tint = it.color())
                        Text(it.label, style = MaterialTheme.typography.labelSmall, color = it.color())
                    }
                }
            },
            colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
        )
    }
}

@Composable
private fun SheetAction(icon: ImageVector, label: String, supporting: String? = null, enabled: Boolean = true, destructive: Boolean = false, onClick: () -> Unit) {
    val color = when {
        !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
        destructive -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurface
    }
    ListItem(
        headlineContent = { Text(label) },
        supportingContent = supporting?.let { { Text(it) } },
        leadingContent = { Icon(icon, contentDescription = null) },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow, headlineColor = color, leadingIconColor = color),
        modifier = Modifier.clickable(enabled = enabled, onClick = onClick).padding(horizontal = 8.dp),
    )
}
