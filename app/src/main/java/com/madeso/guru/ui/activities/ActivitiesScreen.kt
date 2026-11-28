package com.madeso.guru.ui.activities

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Map
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.madeso.guru.data.db.ActivityEntity
import com.madeso.guru.data.settings.CollectionView
import com.madeso.guru.domain.ActivityFilter
import com.madeso.guru.domain.ActivityGroups
import com.madeso.guru.domain.ActivityListRow
import com.madeso.guru.domain.ActivityWeather
import com.madeso.guru.domain.Formatters
import com.madeso.guru.domain.GroupTotals
import com.madeso.guru.domain.UnitSystem
import com.madeso.guru.ui.common.ImportActivitiesDialog
import com.madeso.guru.ui.common.ImportEventEffect
import com.madeso.guru.ui.common.MenuAction
import com.madeso.guru.ui.common.WeatherBadge
import com.madeso.guru.ui.common.formatDateTime
import com.madeso.guru.ui.common.rememberImportGpxAction
import com.madeso.guru.ui.common.TitleTopBar
import com.madeso.guru.ui.common.Stat
import com.madeso.guru.ui.common.StatRow
import com.madeso.guru.ui.common.plural
import com.madeso.guru.ui.common.icon
import com.madeso.guru.ui.map.CollectionMap
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun ActivitiesScreen(
    onOpenActivity: (Long) -> Unit,
    onOpenStats: () -> Unit,
    viewModel: ActivitiesViewModel = viewModel(factory = ActivitiesViewModel.Factory),
) {
    val activities by viewModel.activities.collectAsStateWithLifecycle()
    val filtered by viewModel.filtered.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val gear by viewModel.gear.collectAsStateWithLifecycle()
    val weather by viewModel.weather.collectAsStateWithLifecycle()
    val healthStatuses by viewModel.healthStatuses.collectAsStateWithLifecycle()
    val sources by viewModel.sources.collectAsStateWithLifecycle()
    val view by viewModel.view.collectAsStateWithLifecycle()
    val mapLines by viewModel.mapLines.collectAsStateWithLifecycle()
    val calendar by viewModel.calendar.collectAsStateWithLifecycle()
    var ghost by remember { mutableStateOf<ActivityEntity?>(null) }
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    var showFilter by rememberSaveable { mutableStateOf(false) }
    val pendingImport by viewModel.pendingImport.collectAsStateWithLifecycle()
    val importEvent by viewModel.importEvent.collectAsStateWithLifecycle()
    ImportEventEffect(importEvent, onOpen = onOpenActivity, onHandled = viewModel::importEventHandled)
    pendingImport?.let { document ->
        ImportActivitiesDialog(
            document = document,
            onDismiss = viewModel::cancelImport,
            onImport = viewModel::importActivities,
            onImportAsRoutes = viewModel::importAsRoutes,
        )
    }
    val importGpx = rememberImportGpxAction(viewModel::readGpx)
    val filterAction = MenuAction(
        if (filter.isActive) "Filter (${filter.activeCount})" else "Filter",
        Icons.Filled.FilterList,
    ) { showFilter = true }
    Scaffold(topBar = {
        TitleTopBar(
            "Activities",
            menu = listOf(
                filterAction,
            ) + CollectionView.entries.filter { it != view }.map { other ->
                MenuAction(
                    "Show as ${other.label.lowercase()}",
                    when (other) {
                        CollectionView.LIST -> Icons.AutoMirrored.Filled.List
                        CollectionView.MAP -> Icons.Filled.Map
                        CollectionView.CALENDAR -> Icons.Filled.CalendarMonth
                    },
                ) { viewModel.setView(other) }
            } + listOf(
                MenuAction("Stats", Icons.Filled.BarChart, onClick = onOpenStats),
                importGpx,
            ),
        )
    }) { padding ->
        val all = activities
        val list = filtered
        when {
            all == null || list == null -> Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            all.isEmpty() -> Box(Modifier.padding(padding).fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Text(
                    "No activities yet.\nStart one from the Track screen, or import a GPX file.",
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            else -> Column(Modifier.padding(padding).fillMaxSize()) {
                if (filter.isActive) {
                    ActiveFilterChips(
                        filter = filter,
                        gear = gear,
                        onChange = viewModel::setFilter,
                        onOpen = { showFilter = true },
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                if (list.isEmpty()) {
                    Column(
                        Modifier.fillMaxSize().padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            "No activities match the filters.",
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        TextButton(onClick = { viewModel.setFilter(ActivityFilter()) }) { Text("Clear filters") }
                    }
                } else if (view == CollectionView.CALENDAR) {
                    val state = calendar
                    if (state == null) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                    } else {
                        ActivityCalendarView(
                            state = state,
                            units = settings.units,
                            onModeChange = viewModel::setCalendarMode,
                            onMove = viewModel::moveCalendar,
                            onToday = viewModel::calendarToday,
                            onOpenActivity = onOpenActivity,
                            onGhost = { ghost = it },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                } else if (view == CollectionView.MAP) {
                    val lines = mapLines
                    if (lines == null) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                    } else {
                        val withoutGps = lines.count { it.points.size < 2 }
                        if (withoutGps > 0) {
                            Text(
                                plural(withoutGps, "activity has", "activities have") + " no GPS track and isn't shown.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                            )
                        }
                        CollectionMap(
                            lines = lines,
                            style = settings.mapStyle,
                            color = MaterialTheme.colorScheme.primary,
                            onOpen = onOpenActivity,
                            modifier = Modifier.fillMaxSize().padding(16.dp),
                            emptyText = "None of these activities has a GPS track.",
                        )
                    }
                } else {
                    GroupedActivityList(
                        activities = list,
                        weather = weather,
                        units = settings.units,
                        onOpenActivity = onOpenActivity,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }

    ghost?.let { original ->
        AlertDialog(
            onDismissRequest = { ghost = null },
            title = { Text("${original.type.label} last week") },
            text = {
                Text(
                    "A reminder of your routine: you did this ${formatDateTime(original.startTime)} " +
                        "(${Formatters.distance(original.distanceMeters, settings.units)}).",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    ghost = null
                    onOpenActivity(original.id)
                }) { Text("Open activity") }
            },
            dismissButton = {
                Column(horizontalAlignment = Alignment.End) {
                    TextButton(onClick = {
                        viewModel.hideGhostsFor(original.type)
                        ghost = null
                    }) { Text("Hide ${original.type.label} ghosts") }
                    TextButton(onClick = {
                        viewModel.hideAllGhosts()
                        ghost = null
                    }) { Text("Hide all ghosts") }
                }
            },
        )
    }

    if (showFilter) {
        ActivityFilterSheet(
            filter = filter,
            types = activities.orEmpty().map { it.type }.toSet(),
            gear = gear,
            healthStatuses = healthStatuses.values.toSet(),
            sources = sources.values.toSet(),
            onChange = viewModel::setFilter,
            onDismiss = { showFilter = false },
        )
    }
}

/**
 * Activities under month and day headers. The month and day of the topmost visible row stay pinned at the
 * top while scrolling; a lazy list only pins one sticky header at a time, so they are drawn as an overlay.
 */
@Composable
private fun GroupedActivityList(
    activities: List<ActivityEntity>,
    weather: Map<Long, ActivityWeather>,
    units: UnitSystem,
    onOpenActivity: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val rows = remember(activities) {
        ActivityGroups.group(activities, ZoneId.systemDefault(), { it.startTime }, { it.distanceMeters })
    }
    val monthHeaders = remember(rows) { rows.filterIsInstance<ActivityListRow.MonthHeader>().associateBy { it.month } }
    val dayHeaders = remember(rows) { rows.filterIsInstance<ActivityListRow.DayHeader>().associateBy { it.day } }
    val listState = rememberLazyListState()
    // The totals card is item 0, so row i is list item i + 1.
    val pinned by remember(rows) {
        derivedStateOf { rows.getOrNull(listState.firstVisibleItemIndex - 1) }
    }
    Box(modifier) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "totals") { TotalsCard(activities, units) }
            items(
                rows,
                key = { row ->
                    when (row) {
                        is ActivityListRow.MonthHeader -> "month-${row.month}"
                        is ActivityListRow.DayHeader -> "day-${row.day}"
                        is ActivityListRow.Item -> row.item.id
                    }
                },
                contentType = { it::class },
            ) { row ->
                when (row) {
                    is ActivityListRow.MonthHeader -> MonthHeader(row.month, row.totals, units)
                    is ActivityListRow.DayHeader -> DayHeader(row.day, row.totals, units)
                    is ActivityListRow.Item -> ActivityRow(row.item, weather[row.item.id], units, onClick = { onOpenActivity(row.item.id) })
                }
            }
        }
        pinned?.let { row ->
            // Purely visual: the same headers are in the list for screen readers.
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 4.dp)
                    .clearAndSetSemantics {},
            ) {
                monthHeaders[row.month]?.let { MonthHeader(it.month, it.totals, units) }
                row.day?.let { dayHeaders[it] }?.let { DayHeader(it.day, it.totals, units) }
            }
        }
    }
}

private fun monthLabel(month: YearMonth): String =
    month.format(DateTimeFormatter.ofPattern("LLLL yyyy")).replaceFirstChar { it.titlecase() }

private fun dayLabel(day: LocalDate): String =
    day.format(DateTimeFormatter.ofPattern("EEEE d MMMM")).replaceFirstChar { it.titlecase() }

private fun totalsLabel(totals: GroupTotals, units: UnitSystem): String =
    plural(totals.count, "activity", "activities") + " • " + Formatters.distance(totals.distanceMeters, units)

@Composable
private fun MonthHeader(month: YearMonth, totals: GroupTotals, units: UnitSystem) {
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            monthLabel(month),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        Text(
            totalsLabel(totals, units),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun DayHeader(day: LocalDate, totals: GroupTotals, units: UnitSystem) {
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            dayLabel(day),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        if (totals.count > 1) {
            Text(
                totalsLabel(totals, units),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun TotalsCard(activities: List<ActivityEntity>, units: UnitSystem) {
    ElevatedCard(Modifier.fillMaxWidth()) {
        StatRow(
            listOf(
                Stat("Activities", activities.size.toString()),
                Stat("Distance", Formatters.distance(activities.sumOf { it.distanceMeters }, units)),
                Stat("Time", Formatters.duration(activities.sumOf { it.durationMs })),
            ),
            Modifier.padding(vertical = 12.dp),
        )
    }
}

private val timeFormatter: DateTimeFormatter = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)

private fun formatTime(epochMs: Long): String =
    timeFormatter.format(Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()))

@Composable
private fun ActivityRow(activity: ActivityEntity, weather: ActivityWeather?, units: UnitSystem, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(activity.type.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.size(16.dp))
            Column(Modifier.weight(1f)) {
                Text(activity.type.label, style = MaterialTheme.typography.titleMedium)
                // The day header shows the date.
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        formatTime(activity.startTime),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (weather != null) {
                        Spacer(Modifier.size(8.dp))
                        WeatherBadge(weather, units)
                    }
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(Formatters.distance(activity.distanceMeters, units), style = MaterialTheme.typography.titleMedium)
                Text(
                    Formatters.duration(activity.durationMs),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
