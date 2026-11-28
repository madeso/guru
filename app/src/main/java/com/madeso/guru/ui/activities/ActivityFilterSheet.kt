package com.madeso.guru.ui.activities

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.Button
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.madeso.guru.data.db.GearUsage
import com.madeso.guru.domain.ActivityCategory
import com.madeso.guru.domain.ActivityFilter
import com.madeso.guru.domain.ActivityFilters
import com.madeso.guru.domain.ActivityType
import com.madeso.guru.domain.FilterPeriod
import com.madeso.guru.domain.HealthStatus
import com.madeso.guru.ui.common.icon
import com.madeso.guru.ui.gear.icon
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private const val MILLIS_PER_DAY = 86_400_000L
private val dateFormatter: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)

/** "Custom dates" shown as the chosen range, e.g. "1 Nov 2026 – 28 Nov 2026" or "From 1 Nov 2026". */
fun periodLabel(filter: ActivityFilter): String {
    if (filter.period != FilterPeriod.CUSTOM) return filter.period.label
    val from = filter.from?.format(dateFormatter)
    val to = filter.to?.format(dateFormatter)
    return when {
        from != null && to != null -> "$from – $to"
        from != null -> "From $from"
        to != null -> "Until $to"
        else -> FilterPeriod.CUSTOM.label
    }
}

/**
 * Filters for the activity list. Changes apply right away, so the list behind the sheet updates while
 * choosing. Only types and gear that appear in the user's activities are offered.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ActivityFilterSheet(
    filter: ActivityFilter,
    types: Set<ActivityType>,
    gear: List<GearUsage>,
    healthStatuses: Set<HealthStatus>,
    sources: Set<String>,
    onChange: (ActivityFilter) -> Unit,
    onDismiss: () -> Unit,
) {
    var pickDates by rememberSaveable { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Filter activities", style = MaterialTheme.typography.titleLarge)

            SectionTitle("Period")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (period in FilterPeriod.entries) {
                    FilterChip(
                        selected = filter.period == period,
                        onClick = {
                            if (period == FilterPeriod.CUSTOM) pickDates = true else onChange(filter.copy(period = period))
                        },
                        label = { Text(if (period == FilterPeriod.CUSTOM && filter.period == period) periodLabel(filter) else period.label) },
                        leadingIcon = if (period == FilterPeriod.CUSTOM) {
                            { Icon(Icons.Filled.DateRange, contentDescription = null, Modifier.size(18.dp)) }
                        } else {
                            null
                        },
                    )
                }
            }

            SectionTitle("Activity type")
            if (types.isEmpty()) {
                Text("No activities yet.", style = MaterialTheme.typography.bodySmall)
            }
            for (category in ActivityCategory.entries) {
                val inCategory = ActivityType.inCategory(category).filter { it in types }
                if (inCategory.isEmpty()) continue
                Text(category.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (type in inCategory) {
                        val selected = type in filter.types
                        FilterChip(
                            selected = selected,
                            onClick = { onChange(filter.copy(types = if (selected) filter.types - type else filter.types + type)) },
                            label = { Text(type.label) },
                            leadingIcon = { Icon(type.icon, contentDescription = null, Modifier.size(18.dp)) },
                        )
                    }
                }
            }

            val usedGear = gear.filter { it.activityCount > 0 || it.gear.id in filter.gearIds }
            if (usedGear.isNotEmpty()) {
                SectionTitle("Gear")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (item in usedGear) {
                        val id = item.gear.id
                        val selected = id in filter.gearIds
                        FilterChip(
                            selected = selected,
                            onClick = { onChange(filter.copy(gearIds = if (selected) filter.gearIds - id else filter.gearIds + id)) },
                            label = { Text(item.gear.name) },
                            leadingIcon = { Icon(item.icon, contentDescription = null, Modifier.size(18.dp)) },
                        )
                    }
                }
                Text(
                    "Shows activities that used any of the chosen gear.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Guru first, then the apps workouts came from; a chosen source stays visible so it can be removed.
            val sourceOptions = (sources + filter.sources).sortedWith(
                compareBy<String> { it != ActivityFilters.GURU_SOURCE }.thenBy { it.lowercase() },
            )
            if (sourceOptions.size > 1 || filter.sources.isNotEmpty()) {
                SectionTitle("Source")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (source in sourceOptions) {
                        val selected = source in filter.sources
                        FilterChip(
                            selected = selected,
                            onClick = { onChange(filter.copy(sources = if (selected) filter.sources - source else filter.sources + source)) },
                            label = { Text(ActivityFilters.sourceLabel(source)) },
                        )
                    }
                }
                Text(
                    "Imported workouts are listed by the app that recorded them, as Health Connect reports it.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Only states that occur are offered; a chosen one stays visible so it can be removed.
            val statuses = HealthStatus.entries.filter { it in healthStatuses || it in filter.healthStatuses }
            if (statuses.size > 1 || filter.healthStatuses.isNotEmpty()) {
                SectionTitle("Health Connect")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (status in statuses) {
                        val selected = status in filter.healthStatuses
                        FilterChip(
                            selected = selected,
                            onClick = {
                                onChange(
                                    filter.copy(
                                        healthStatuses = if (selected) filter.healthStatuses - status else filter.healthStatuses + status,
                                    ),
                                )
                            },
                            label = { Text(status.label) },
                        )
                    }
                }
                Text(
                    "\"Route not requested\": imported workouts whose GPS route Health Connect hasn't shared yet; open " +
                        "one and tap Get route. \"Requested but not shared\": you asked, but no route came back.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Row(
                Modifier.fillMaxWidth().padding(vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    onClick = { onChange(ActivityFilter()) },
                    enabled = filter.isActive,
                    modifier = Modifier.weight(1f).height(48.dp),
                ) { Text("Clear all") }
                Button(onClick = onDismiss, modifier = Modifier.weight(1f).height(48.dp)) { Text("Done") }
            }
        }
    }

    if (pickDates) {
        val state = rememberDateRangePickerState(
            initialSelectedStartDateMillis = filter.from?.toEpochDay()?.times(MILLIS_PER_DAY),
            initialSelectedEndDateMillis = filter.to?.toEpochDay()?.times(MILLIS_PER_DAY),
        )
        DatePickerDialog(
            onDismissRequest = { pickDates = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickDates = false
                        // The picker works in UTC midnights.
                        val from = state.selectedStartDateMillis?.let { LocalDate.ofEpochDay(it / MILLIS_PER_DAY) }
                        val to = state.selectedEndDateMillis?.let { LocalDate.ofEpochDay(it / MILLIS_PER_DAY) } ?: from
                        onChange(filter.copy(period = FilterPeriod.CUSTOM, from = from, to = to))
                    },
                    enabled = state.selectedStartDateMillis != null,
                ) { Text("Use dates") }
            },
            dismissButton = { TextButton(onClick = { pickDates = false }) { Text("Cancel") } },
        ) {
            DateRangePicker(state = state, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 8.dp),
    )
}

/** The filters in use as removable chips above the list; tapping a chip opens the filter sheet. */
@Composable
fun ActiveFilterChips(
    filter: ActivityFilter,
    gear: List<GearUsage>,
    onChange: (ActivityFilter) -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (filter.period != FilterPeriod.ANY) {
            RemovableChip(periodLabel(filter), onOpen) { onChange(filter.copy(period = FilterPeriod.ANY, from = null, to = null)) }
        }
        for (type in ActivityType.entries.filter { it in filter.types }) {
            RemovableChip(type.label, onOpen) { onChange(filter.copy(types = filter.types - type)) }
        }
        for (item in gear.filter { it.gear.id in filter.gearIds }) {
            RemovableChip(item.gear.name, onOpen) { onChange(filter.copy(gearIds = filter.gearIds - item.gear.id)) }
        }
        for (source in filter.sources.sorted()) {
            RemovableChip(ActivityFilters.sourceLabel(source), onOpen) { onChange(filter.copy(sources = filter.sources - source)) }
        }
        for (status in HealthStatus.entries.filter { it in filter.healthStatuses }) {
            RemovableChip(status.label, onOpen) { onChange(filter.copy(healthStatuses = filter.healthStatuses - status)) }
        }
        TextButton(onClick = { onChange(ActivityFilter()) }) { Text("Clear") }
    }
}

/** A selected chip whose close icon removes the filter; the rest of the chip opens the sheet. */
@Composable
private fun RemovableChip(label: String, onOpen: () -> Unit, onRemove: () -> Unit) {
    InputChip(
        selected = true,
        onClick = onOpen,
        label = { Text(label) },
        trailingIcon = {
            IconButton(onClick = onRemove, modifier = Modifier.size(24.dp)) {
                Icon(Icons.Filled.Close, contentDescription = "Remove filter: $label", modifier = Modifier.size(18.dp))
            }
        },
    )
}
