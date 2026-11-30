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
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.Button
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.madeso.guru.data.db.GearUsage
import com.madeso.guru.domain.ActivityTypes
import com.madeso.guru.domain.ActivityFilter
import com.madeso.guru.domain.ActivityFilters
import com.madeso.guru.domain.ActivityType
import com.madeso.guru.domain.FilterPeriod
import com.madeso.guru.domain.HealthStatus
import com.madeso.guru.domain.TriState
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

            Text(
                "Tap an option once to include it, twice to exclude it, and again to stop filtering on it.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            SectionTitle("Activity type")
            if (types.isEmpty()) {
                Text("No activities yet.", style = MaterialTheme.typography.bodySmall)
            }
            for (category in ActivityTypes.catalog.categories) {
                val inCategory = ActivityType.inCategory(category).filter { it in types }
                if (inCategory.isEmpty()) continue
                Text(category.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (type in inCategory) {
                        TriChip(type.label, filter.types.state(type), type.icon) { onChange(filter.copy(types = filter.types.cycle(type))) }
                    }
                }
            }

            val usedGear = gear.filter { it.activityCount > 0 || filter.gearIds.state(it.gear.id) != TriState.ANY }
            if (usedGear.isNotEmpty()) {
                SectionTitle("Gear")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (item in usedGear) {
                        val id = item.gear.id
                        TriChip(item.gear.name, filter.gearIds.state(id), item.icon) { onChange(filter.copy(gearIds = filter.gearIds.cycle(id))) }
                    }
                }
                Text(
                    "Included: activities that used any of that gear. Excluded: activities that used none of it.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Guru first, then the apps workouts came from; a chosen source stays visible so it can be removed.
            val sourceOptions = (sources + filter.sources.include + filter.sources.exclude).sortedWith(
                compareBy<String> { it != ActivityFilters.GURU_SOURCE }.thenBy { it.lowercase() },
            )
            if (sourceOptions.size > 1 || filter.sources.isActive) {
                SectionTitle("Source")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (source in sourceOptions) {
                        TriChip(ActivityFilters.sourceLabel(source), filter.sources.state(source)) {
                            onChange(filter.copy(sources = filter.sources.cycle(source)))
                        }
                    }
                }
                Text(
                    "Imported workouts are listed by the app that recorded them, as Health Connect reports it.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Only states that occur are offered; a chosen one stays visible so it can be removed.
            val statuses = HealthStatus.entries.filter { it in healthStatuses || filter.healthStatuses.state(it) != TriState.ANY }
            if (statuses.size > 1 || filter.healthStatuses.isActive) {
                SectionTitle("Health Connect")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (status in statuses) {
                        TriChip(status.label, filter.healthStatuses.state(status)) {
                            onChange(filter.copy(healthStatuses = filter.healthStatuses.cycle(status)))
                        }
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
        for (type in ActivityType.entries) {
            val state = filter.types.state(type)
            if (state != TriState.ANY) {
                RemovableChip(type.label, onOpen, state) { onChange(filter.copy(types = filter.types.with(type, TriState.ANY))) }
            }
        }
        for (item in gear) {
            val state = filter.gearIds.state(item.gear.id)
            if (state != TriState.ANY) {
                RemovableChip(item.gear.name, onOpen, state) {
                    onChange(filter.copy(gearIds = filter.gearIds.with(item.gear.id, TriState.ANY)))
                }
            }
        }
        for (source in (filter.sources.include + filter.sources.exclude).sorted()) {
            RemovableChip(ActivityFilters.sourceLabel(source), onOpen, filter.sources.state(source)) {
                onChange(filter.copy(sources = filter.sources.with(source, TriState.ANY)))
            }
        }
        for (status in HealthStatus.entries) {
            val state = filter.healthStatuses.state(status)
            if (state != TriState.ANY) {
                RemovableChip(status.label, onOpen, state) {
                    onChange(filter.copy(healthStatuses = filter.healthStatuses.with(status, TriState.ANY)))
                }
            }
        }
        TextButton(onClick = { onChange(ActivityFilter()) }) { Text("Clear") }
    }
}

/**
 * A filter option that cycles through don't care, include (check mark) and exclude (crossed out, in the error
 * colors) when tapped.
 */
@Composable
private fun TriChip(label: String, state: TriState, icon: ImageVector? = null, onClick: () -> Unit) {
    val exclude = state == TriState.EXCLUDE
    FilterChip(
        selected = state != TriState.ANY,
        onClick = onClick,
        label = { Text(label, textDecoration = if (exclude) TextDecoration.LineThrough else null) },
        leadingIcon = {
            val shown = when (state) {
                TriState.INCLUDE -> Icons.Filled.Check
                TriState.EXCLUDE -> Icons.Filled.Block
                TriState.ANY -> icon
            }
            shown?.let { Icon(it, contentDescription = null, Modifier.size(18.dp)) }
        },
        colors = if (exclude) {
            FilterChipDefaults.filterChipColors(
                selectedContainerColor = MaterialTheme.colorScheme.errorContainer,
                selectedLabelColor = MaterialTheme.colorScheme.onErrorContainer,
                selectedLeadingIconColor = MaterialTheme.colorScheme.onErrorContainer,
            )
        } else {
            FilterChipDefaults.filterChipColors()
        },
        modifier = Modifier.semantics {
            stateDescription = when (state) {
                TriState.ANY -> "Not filtered"
                TriState.INCLUDE -> "Included"
                TriState.EXCLUDE -> "Excluded"
            }
        },
    )
}

/** A selected chip whose close icon removes the filter; the rest of the chip opens the sheet. Excluded ones read "Not …". */
@Composable
private fun RemovableChip(label: String, onOpen: () -> Unit, state: TriState = TriState.INCLUDE, onRemove: () -> Unit) {
    val exclude = state == TriState.EXCLUDE
    InputChip(
        selected = true,
        onClick = onOpen,
        label = { Text(if (exclude) "Not $label" else label) },
        colors = if (exclude) {
            InputChipDefaults.inputChipColors(
                selectedContainerColor = MaterialTheme.colorScheme.errorContainer,
                selectedLabelColor = MaterialTheme.colorScheme.onErrorContainer,
                selectedTrailingIconColor = MaterialTheme.colorScheme.onErrorContainer,
            )
        } else {
            InputChipDefaults.inputChipColors()
        },
        trailingIcon = {
            IconButton(onClick = onRemove, modifier = Modifier.size(24.dp)) {
                Icon(Icons.Filled.Close, contentDescription = "Remove filter: $label", modifier = Modifier.size(18.dp))
            }
        },
    )
}
