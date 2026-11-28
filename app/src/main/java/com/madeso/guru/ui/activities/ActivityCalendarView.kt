package com.madeso.guru.ui.activities

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.madeso.guru.data.db.ActivityEntity
import com.madeso.guru.domain.CalendarDay
import com.madeso.guru.domain.CalendarMode
import com.madeso.guru.domain.CalendarWeek
import com.madeso.guru.domain.Formatters
import com.madeso.guru.domain.OccurrenceState
import com.madeso.guru.domain.PlanWeekLabel
import com.madeso.guru.domain.PlannedDay
import com.madeso.guru.domain.UnitSystem
import com.madeso.guru.ui.common.icon
import com.madeso.guru.ui.plans.color
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

private val dateFormatter: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)

/** Icons shown per day before the rest collapse into "+n". */
private const val ICONS_PER_DAY = 3

/**
 * The activities on a calendar: a week, the recent weeks around this one, or a month. Each week ends with a
 * summary cell (totals and the change from the week before); last week's activities show faded as ghosts on
 * today and later days.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ActivityCalendarView(
    state: CalendarState,
    units: UnitSystem,
    onModeChange: (CalendarMode) -> Unit,
    onMove: (Int) -> Unit,
    onToday: () -> Unit,
    onOpenActivity: (Long) -> Unit,
    onGhost: (ActivityEntity) -> Unit,
    modifier: Modifier = Modifier,
    onOpenPlan: (Long) -> Unit = {},
) {
    // Read from the configuration, so names follow a change of the phone's language.
    val locale = LocalConfiguration.current.locales[0]
    Column(modifier.verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            CalendarMode.entries.forEachIndexed { index, mode ->
                SegmentedButton(
                    selected = state.mode == mode,
                    onClick = { onModeChange(mode) },
                    shape = SegmentedButtonDefaults.itemShape(index, CalendarMode.entries.size),
                ) { Text(mode.label, maxLines = 1) }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onMove(-1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Earlier") }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(title(state, locale), style = MaterialTheme.typography.titleMedium)
                Text(
                    dateFormatter.format(state.range.start) + " – " + dateFormatter.format(state.range.endInclusive),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (state.offset != 0) TextButton(onClick = onToday) { Text("Today") }
            }
            IconButton(onClick = { onMove(1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Later") }
        }
        // Weekday names in the order of the week start, then the summary column.
        Row {
            for (i in 0L..6L) {
                Text(
                    state.weekStart.firstDay.plus(i).getDisplayName(TextStyle.SHORT, locale),
                    style = MaterialTheme.typography.labelSmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
            Text("Week", style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, modifier = Modifier.weight(SUMMARY_WEIGHT))
        }
        HorizontalDivider()
        for (week in state.weeks) {
            WeekRow(week, state.planned, state.planWeeks[week.start].orEmpty(), units, onOpenActivity, onGhost, onOpenPlan)
            HorizontalDivider()
        }
        if (state.planned.isNotEmpty() || state.planWeeks.isNotEmpty()) {
            Text(
                "Ringed icons are workouts from the plans you follow; the week column shows the plan week and how " +
                    "many of its workouts are done. Tap one to open the plan.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (state.weeks.any { week -> week.days.any { it.ghosts.isNotEmpty() } }) {
            Text(
                "Faded icons are last week's activities on the same weekday, as a reminder of your routine. Tap one " +
                    "to open it or hide ghosts.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun title(state: CalendarState, locale: Locale): String = when (state.mode) {
    CalendarMode.WEEK -> when (state.offset) {
        0 -> "This week"
        -1 -> "Last week"
        1 -> "Next week"
        else -> "Week of " + dateFormatter.format(state.range.start)
    }
    CalendarMode.RECENT -> if (state.offset == 0) "Recent weeks" else "Weeks around " + dateFormatter.format(state.weeks[state.weeks.size / 2].start)
    CalendarMode.MONTH -> DateTimeFormatter.ofPattern("LLLL yyyy", locale).format(state.range.start)
        .replaceFirstChar { it.titlecase() }
}

private const val SUMMARY_WEIGHT = 1.5f

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WeekRow(
    week: CalendarWeek<ActivityEntity>,
    planned: Map<LocalDate, List<PlannedDay>>,
    planWeeks: List<PlanWeekLabel>,
    units: UnitSystem,
    onOpenActivity: (Long) -> Unit,
    onGhost: (ActivityEntity) -> Unit,
    onOpenPlan: (Long) -> Unit,
) {
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).heightIn(min = 64.dp)) {
        for (day in week.days) {
            DayCell(day, planned[day.date].orEmpty(), Modifier.weight(1f).fillMaxHeight(), onOpenActivity, onGhost, onOpenPlan)
        }
        SummaryCell(week, planWeeks, units, Modifier.weight(SUMMARY_WEIGHT).fillMaxHeight(), onOpenPlan)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DayCell(
    day: CalendarDay<ActivityEntity>,
    planned: List<PlannedDay>,
    modifier: Modifier,
    onOpenActivity: (Long) -> Unit,
    onGhost: (ActivityEntity) -> Unit,
    onOpenPlan: (Long) -> Unit,
) {
    Column(modifier.alpha(if (day.inPeriod) 1f else 0.4f).padding(2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(24.dp)
                .clip(CircleShape)
                .then(if (day.isToday) Modifier.background(MaterialTheme.colorScheme.primaryContainer) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                day.date.dayOfMonth.toString(),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (day.isToday) FontWeight.Bold else FontWeight.Normal,
            )
        }
        val shown = day.activities.take(ICONS_PER_DAY)
        val plans = planned.take((ICONS_PER_DAY - shown.size).coerceAtLeast(0))
        val ghosts = day.ghosts.take((ICONS_PER_DAY - shown.size - plans.size).coerceAtLeast(0))
        FlowRow(horizontalArrangement = Arrangement.Center) {
            for (activity in shown) {
                Icon(
                    activity.type.icon,
                    contentDescription = activity.type.label,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp).clip(CircleShape).clickable { onOpenActivity(activity.id) },
                )
            }
            for (plan in plans) {
                val occurrence = plan.occurrence
                val tint = occurrence.state.color()
                Icon(
                    occurrence.event.type.icon,
                    contentDescription = "${occurrence.event.type.label} planned, ${occurrence.state?.label.orEmpty()}",
                    tint = tint,
                    modifier = Modifier
                        .size(20.dp)
                        .alpha(if (occurrence.state == OccurrenceState.SKIPPED) 0.4f else 1f)
                        .clip(CircleShape)
                        .border(1.dp, tint, CircleShape)
                        .clickable { onOpenPlan(plan.planId) }
                        .padding(2.dp),
                )
            }
            for (ghost in ghosts) {
                Icon(
                    ghost.type.icon,
                    contentDescription = "${ghost.type.label} last week",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp).alpha(0.35f).clip(CircleShape).clickable { onGhost(ghost) },
                )
            }
        }
        val hidden = day.activities.size + planned.size + day.ghosts.size - shown.size - plans.size - ghosts.size
        if (hidden > 0) Text("+$hidden", style = MaterialTheme.typography.labelSmall)
    }
}

/** The week's totals and the change from the previous week; empty for weeks without activity. */
@Composable
private fun SummaryCell(
    week: CalendarWeek<ActivityEntity>,
    planWeeks: List<PlanWeekLabel>,
    units: UnitSystem,
    modifier: Modifier,
    onOpenPlan: (Long) -> Unit,
) {
    Column(
        modifier.background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)).padding(4.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        for (label in planWeeks) {
            Text(
                "${label.planName} W${label.week}" + if (label.total > 0) " ${label.done}/${label.total}" else "",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.tertiary,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                modifier = Modifier.clickable { onOpenPlan(label.planId) },
            )
        }
        val totals = week.totals
        if (totals.count == 0) return@Column
        Text(Formatters.distance(totals.distanceMeters, units), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        Text(
            "${totals.count}× • ${Formatters.totalDuration(totals.durationMs)}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        week.previous?.let { previous ->
            val delta = totals.distanceMeters - previous.distanceMeters
            val sign = if (delta >= 0) "+" else "−"
            Text(
                "$sign${Formatters.distance(kotlin.math.abs(delta), units)}",
                style = MaterialTheme.typography.labelSmall,
                color = if (delta >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            )
        }
    }
}
