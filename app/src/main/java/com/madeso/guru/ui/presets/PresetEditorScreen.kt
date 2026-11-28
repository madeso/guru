package com.madeso.guru.ui.presets

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.madeso.guru.domain.PresetIcon
import com.madeso.guru.ui.common.BackTopBar
import com.madeso.guru.ui.gear.GearPicker
import com.madeso.guru.ui.track.ActivityTypeField
import com.madeso.guru.ui.track.ActivityTypePick
import com.madeso.guru.ui.track.PickedActivityTypeEffect
import com.madeso.guru.ui.track.RoutePicker
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PresetEditorScreen(
    onDone: () -> Unit,
    typePick: ActivityTypePick = ActivityTypePick.None,
    viewModel: PresetEditorViewModel = viewModel(factory = PresetEditorViewModel.Factory),
) {
    val draft by viewModel.draft.collectAsStateWithLifecycle()
    PickedActivityTypeEffect(typePick) { type -> viewModel.update { it.copy(type = type) } }
    val loaded by viewModel.loaded.collectAsStateWithLifecycle()
    val routes by viewModel.routes.collectAsStateWithLifecycle()
    val gear by viewModel.gear.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var saving by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            BackTopBar(if (viewModel.isNew) "New preset" else "Edit preset", onDone) {
                TextButton(
                    onClick = {
                        saving = true
                        scope.launch {
                            viewModel.save()
                            Toast.makeText(context, "Saved ${draft.name.trim()}", Toast.LENGTH_SHORT).show()
                            onDone()
                        }
                    },
                    enabled = loaded && !saving && draft.name.isNotBlank(),
                ) { Text("Save") }
            }
        },
    ) { padding ->
        if (!loaded) {
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            OutlinedTextField(
                value = draft.name,
                onValueChange = { name -> viewModel.update { it.copy(name = name) } },
                label = { Text("Name") },
                placeholder = { Text("e.g. Morning run") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
            Text("Icon", style = MaterialTheme.typography.titleMedium)
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                for (icon in PresetIcon.entries) {
                    FilledIconToggleButton(
                        checked = icon == draft.icon,
                        onCheckedChange = { viewModel.update { it.copy(icon = icon) } },
                    ) {
                        Icon(icon.imageFor(draft.type), contentDescription = icon.label)
                    }
                }
            }
            ActivityTypeField(selected = draft.type, onClick = { typePick.open(draft.type) })
            RoutePicker(
                routes,
                routes.firstOrNull { it.id == draft.routeId },
                settings.units,
                onSelect = { route -> viewModel.update { it.copy(routeId = route?.id) } },
            )
            GearPicker(gear, draft.gearIds, settings.units, onSelect = { ids -> viewModel.update { it.copy(gearIds = ids) } })
        }
    }
}
