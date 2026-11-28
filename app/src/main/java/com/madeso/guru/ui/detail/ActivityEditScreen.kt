package com.madeso.guru.ui.detail

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.madeso.guru.domain.ActivityType
import com.madeso.guru.domain.WeatherCondition
import com.madeso.guru.domain.WeatherFormat
import com.madeso.guru.ui.common.BackTopBar
import com.madeso.guru.ui.common.formatDateTime
import com.madeso.guru.ui.common.icon
import com.madeso.guru.ui.gear.GearPicker
import com.madeso.guru.ui.track.ActivityTypeField
import com.madeso.guru.ui.track.ActivityTypePick
import com.madeso.guru.ui.track.PickedActivityTypeEffect
import kotlinx.coroutines.launch

/** Edits a finished activity's type and gear; opened from the activity detail menu. */
@Composable
fun ActivityEditScreen(
    onDone: () -> Unit,
    onEditTrack: () -> Unit = {},
    typePick: ActivityTypePick = ActivityTypePick.None,
    viewModel: ActivityEditViewModel = viewModel(factory = ActivityEditViewModel.Factory),
) {
    PickedActivityTypeEffect(typePick, viewModel::selectType)
    val activity by viewModel.activity.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val gear by viewModel.selectableGear.collectAsStateWithLifecycle()
    val typeName by viewModel.type.collectAsStateWithLifecycle()
    val gearIds by viewModel.gearIds.collectAsStateWithLifecycle()
    val conditionName by viewModel.weatherCondition.collectAsStateWithLifecycle()
    val temperature by viewModel.temperature.collectAsStateWithLifecycle()
    val feelsLike by viewModel.feelsLike.collectAsStateWithLifecycle()
    val windSpeed by viewModel.windSpeed.collectAsStateWithLifecycle()
    val trim by viewModel.trim.collectAsStateWithLifecycle()
    val units = settings.units
    val type = ActivityType.entries.firstOrNull { it.name == typeName }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            BackTopBar("Edit activity", onDone) {
                TextButton(
                    onClick = {
                        saving = true
                        scope.launch {
                            viewModel.save()
                            Toast.makeText(context, "Saved", Toast.LENGTH_SHORT).show()
                            onDone()
                        }
                    },
                    enabled = type != null && !saving && viewModel.weatherValid(units),
                ) { Text("Save") }
            }
        },
    ) { padding ->
        val current = activity
        if (current == null || type == null) {
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(formatDateTime(current.startTime), style = MaterialTheme.typography.titleMedium)
            ActivityTypeField(selected = type, onClick = { typePick.open(type) })
            if (type != current.type) {
                Text(
                    "Calories are estimated again for the new type.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text("Gear", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            GearPicker(
                gear = gear,
                selected = gearIds?.toSet().orEmpty(),
                units = settings.units,
                onSelect = viewModel::selectGear,
            )
            if (gear.isEmpty()) {
                Text(
                    "No gear yet. Add shoes, bikes and other equipment in Settings.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            OutlinedButton(onClick = onEditTrack, modifier = Modifier.fillMaxWidth()) { Text("Edit GPS points") }
            Text(
                "Move, delete and add points of the recorded track. Saved separately from this screen.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            trim?.let {
                TrimSection(
                    preview = it,
                    units = units,
                    mapStyle = settings.mapStyle,
                    onChange = viewModel::setTrim,
                    onReset = viewModel::resetTrim,
                )
            }
            Text("Weather", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            WeatherConditionField(
                selected = WeatherCondition.entries.firstOrNull { it.name == conditionName },
                onSelect = viewModel::setWeatherCondition,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                NumberField("Temperature", temperature, WeatherFormat.temperatureUnit(units), Modifier.weight(1f), viewModel::setTemperature) {
                    it.isBlank() || WeatherFormat.parseTemperature(it, units) != null
                }
                NumberField("Felt like", feelsLike, WeatherFormat.temperatureUnit(units), Modifier.weight(1f), viewModel::setFeelsLike) {
                    it.isBlank() || WeatherFormat.parseTemperature(it, units) != null
                }
            }
            NumberField("Wind", windSpeed, WeatherFormat.windUnit(units), Modifier.fillMaxWidth(), viewModel::setWindSpeed) {
                it.isBlank() || WeatherFormat.parseWindSpeed(it, units) != null
            }
            Text(
                "Changing looked-up weather marks it as entered by you. Clear every field to remove it.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "If this activity is shared with Health Connect and automatic sync is on, the copy there is " +
                    "updated too.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun NumberField(
    label: String,
    value: String,
    unit: String,
    modifier: Modifier,
    onChange: (String) -> Unit,
    isValid: (String) -> Boolean,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        suffix = { Text(unit) },
        isError = !isValid(value),
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier,
    )
}

/** The weather condition, or none, picked from a menu. */
@Composable
private fun WeatherConditionField(selected: WeatherCondition?, onSelect: (WeatherCondition?) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedCard(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(selected?.icon ?: Icons.Filled.Cloud, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.size(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Conditions", style = MaterialTheme.typography.labelMedium)
                    Text(selected?.label ?: "Not set", style = MaterialTheme.typography.bodyLarge)
                }
                Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(text = { Text("Not set") }, onClick = {
                onSelect(null)
                expanded = false
            })
            for (condition in WeatherCondition.entries) {
                DropdownMenuItem(
                    text = { Text(condition.label) },
                    leadingIcon = { Icon(condition.icon, contentDescription = null) },
                    onClick = {
                        onSelect(condition)
                        expanded = false
                    },
                )
            }
        }
    }
}

