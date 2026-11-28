package com.madeso.guru.ui.stats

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Numbers
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.madeso.guru.domain.Formatters
import com.madeso.guru.domain.StatsPeriod
import com.madeso.guru.domain.StatsTotals
import com.madeso.guru.domain.TypeStats
import com.madeso.guru.domain.UnitSystem
import com.madeso.guru.ui.common.MenuAction
import com.madeso.guru.ui.common.Stat
import com.madeso.guru.ui.common.StatRow
import com.madeso.guru.ui.common.BackTopBar
import com.madeso.guru.ui.common.icon
import com.madeso.guru.ui.common.plural
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun StatsScreen(onBack: () -> Unit, viewModel: StatsViewModel = viewModel(factory = StatsViewModel.Factory)) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    val current = state
    val unit = when (current?.period) {
        StatsPeriod.WEEK -> "week"
        StatsPeriod.MONTH -> "month"
        StatsPeriod.YEAR -> "year"
        else -> null
    }
    val menu = listOfNotNull(
        unit?.let {
            MenuAction("Go to this $it", Icons.Filled.Today, enabled = (current?.offset ?: 0) != 0, onClick = viewModel::goToCurrent)
        },
        current?.let {
            MenuAction(
                if (it.weekNumbers) "Show weeks as dates" else "Show week numbers",
                Icons.Filled.Numbers,
            ) { viewModel.setWeekNumbers(!it.weekNumbers) }
        },
    )
    Scaffold(topBar = { BackTopBar("Stats", onBack, menu = menu) }) { padding ->
        val s = state
        if (s == null) {
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    StatsPeriod.entries.forEachIndexed { index, period ->
                        SegmentedButton(
                            selected = period == s.period,
                            onClick = { viewModel.selectPeriod(period) },
                            shape = SegmentedButtonDefaults.itemShape(index, StatsPeriod.entries.size),
                        ) { Text(period.label, maxLines = 1) }
                    }
                }
            }
            item {
                PeriodHeader(s, onPrevious = viewModel::previous, onNext = viewModel::next, onToday = viewModel::goToCurrent)
            }
            item { TotalsCard(s.stats.totals, s.units) }
            if (s.stats.totals.activities == 0) {
                item {
                    Text(
                        "No activities in this period.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                    )
                }
            } else {
                if (s.stats.totals.activitiesWithSteps < s.stats.totals.activities) {
                    item {
                        Text(
                            "Steps only include activities tracked with the step counter. Calories are estimates.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                item {
                    Text(
                        "By activity",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                items(s.stats.byType, key = { it.type.name }) { TypeRow(it, s.units) }
            }
        }
    }
}

private val dateFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)

@Composable
private fun PeriodHeader(state: StatsUiState, onPrevious: () -> Unit, onNext: () -> Unit, onToday: () -> Unit) {
    val range = state.range
    val locale = LocalConfiguration.current.locales[0]
    // E.g. "Week 48, 2026", numbered to match the week start.
    val weekNumber = range?.takeIf { state.period == StatsPeriod.WEEK && state.weekNumbers }?.let {
        val (week, year) = state.weekStart.weekNumber(it.start)
        "Week $week, $year"
    }
    val relative = relativeName(state.period, state.offset)
    val title = when (state.period) {
        StatsPeriod.ALL -> "All time"
        else -> relative ?: weekNumber ?: when (state.period) {
            StatsPeriod.MONTH -> DateTimeFormatter.ofPattern("LLLL yyyy", locale).format(range!!.start)
            StatsPeriod.YEAR -> range!!.start.year.toString()
            else -> "Week of " + dateFormatter.format(range!!.start)
        }
    }
    val subtitle = when {
        weekNumber != null -> weekNumber.takeIf { relative != null }
        range != null -> dateFormatter.format(range.start) + " – " + dateFormatter.format(range.endInclusive)
        state.stats.firstDate != null -> "Since " + dateFormatter.format(state.stats.firstDate)
        else -> null
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        val browsable = state.period != StatsPeriod.ALL
        IconButton(onClick = onPrevious, enabled = browsable) {
            if (browsable) Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous period")
        }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            // A quick way back after browsing to earlier periods.
            if (state.period != StatsPeriod.ALL && state.offset != 0) {
                TextButton(onClick = onToday) { Text("Today") }
            }
        }
        IconButton(onClick = onNext, enabled = browsable && state.offset < 0) {
            if (browsable) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next period")
        }
    }
}

private fun relativeName(period: StatsPeriod, offset: Int): String? {
    val unit = when (period) {
        StatsPeriod.WEEK -> "week"
        StatsPeriod.MONTH -> "month"
        StatsPeriod.YEAR -> "year"
        StatsPeriod.ALL -> return null
    }
    return when (offset) {
        0 -> "This $unit"
        -1 -> "Last $unit"
        else -> null
    }
}

@Composable
private fun TotalsCard(totals: StatsTotals, units: UnitSystem) {
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = 12.dp)) {
            StatRow(
                listOf(
                    Stat("Activities", totals.activities.toString()),
                    Stat("Distance", Formatters.distance(totals.distanceMeters, units)),
                    Stat("Time", Formatters.totalDuration(totals.durationMs)),
                ),
            )
            StatRow(
                listOf(
                    Stat("Steps", if (totals.activitiesWithSteps > 0) Formatters.steps(totals.steps.toInt()) else "–"),
                    Stat("Calories", Formatters.calories(totals.calories)),
                ),
            )
        }
    }
}

@Composable
private fun TypeRow(item: TypeStats, units: UnitSystem) {
    val totals = item.totals
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(item.type.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.size(16.dp))
            Column(Modifier.weight(1f)) {
                Text(item.type.label, style = MaterialTheme.typography.titleMedium)
                Text(
                    plural(totals.activities, "activity", "activities"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    if (totals.distanceMeters > 0) Formatters.distance(totals.distanceMeters, units)
                    else Formatters.totalDuration(totals.durationMs),
                    style = MaterialTheme.typography.titleMedium,
                )
                val details = buildList {
                    if (totals.distanceMeters > 0) add(Formatters.totalDuration(totals.durationMs))
                    if (totals.activitiesWithSteps > 0) add(Formatters.steps(totals.steps.toInt()) + " steps")
                }
                if (details.isNotEmpty()) {
                    Text(
                        details.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
