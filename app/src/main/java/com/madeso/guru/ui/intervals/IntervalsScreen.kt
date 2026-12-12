package com.madeso.guru.ui.intervals

import com.madeso.guru.ui.icons.PickerDialogHost
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Category
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.madeso.guru.data.db.IntervalTypeEntity
import com.madeso.guru.domain.DisplayIcon
import com.madeso.guru.domain.Intervals
import com.madeso.guru.ui.common.BackTopBar
import com.madeso.guru.ui.common.MenuAction
import com.madeso.guru.ui.common.plural
import com.madeso.guru.ui.icons.DisplayIconField
import com.madeso.guru.ui.icons.DisplayIconPick
import com.madeso.guru.ui.icons.PickedDisplayIconEffect
import com.madeso.guru.ui.icons.vector

/** The interval programs, each with its colored section bar under the name. */
@Composable
fun IntervalsScreen(
    onBack: () -> Unit,
    onOpen: (Long) -> Unit,
    onNew: () -> Unit,
    onOpenTypes: () -> Unit,
    onOpenSound: () -> Unit = {},
    viewModel: IntervalsViewModel = viewModel(factory = IntervalsViewModel.Factory),
) {
    val programs by viewModel.programs.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    Scaffold(
        topBar = { BackTopBar("Intervals", onBack, menu = listOf(MenuAction("Section types", Icons.Filled.Category, onClick = onOpenTypes))) },
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = onNew, icon = { Icon(Icons.Filled.Add, contentDescription = null) }, text = { Text("New interval") })
        },
    ) { padding ->
        val list = programs
        when {
            list == null -> Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            else -> LazyColumn(
                Modifier.padding(padding).fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    Column {
                        val speaker = com.madeso.guru.ui.settings.rememberSpeaker()
                        SwitchRow("Speak at each new section", settings.intervalVoice, viewModel::setVoice) {
                            speaker.speak(
                                com.madeso.guru.domain.Speech.render(
                                    settings.intervalSpeech,
                                    settings.speechSample.announcement(settings.units),
                                    settings.speechPhrases,
                                ),
                                settings.speechRate,
                                settings.speechPitch,
                            )
                        }
                        val context = androidx.compose.ui.platform.LocalContext.current
                        SwitchRow("Play a sound at each new section", settings.intervalSound, viewModel::setSound) {
                            com.madeso.guru.sound.Sounds.play(context, settings, com.madeso.guru.domain.SoundUse.INTERVAL)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                com.madeso.guru.ui.sound.soundChoice(context, settings, com.madeso.guru.domain.SoundUse.INTERVAL),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = onOpenSound) { Text("Sound…") }
                        }
                        Text(
                            "Pick an interval on the Track screen before starting. Section types set the colors and prompts.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (list.isEmpty()) {
                    item {
                        Text(
                            "No intervals yet. Create one with sections such as 4 minutes running and 90 seconds walking.",
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.fillMaxWidth().padding(32.dp),
                        )
                    }
                }
                items(list, key = { it.first.id }) { (plan, description) ->
                    Card(Modifier.fillMaxWidth().clickable { onOpen(plan.id) }) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(plan.name, style = MaterialTheme.typography.titleMedium)
                            IntervalBar(plan.sections.map { it.color to it.goal }, height = 10.dp)
                            Text(
                                description.ifBlank { plural(plan.sections.size, "section", "sections") + " • " + summary(plan.sections.map { it.goal }, settings.units) },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Total time and distance of the sections that have them, e.g. "20:00 + 2.00 km". */
internal fun summary(goals: List<com.madeso.guru.domain.SectionGoal>, units: com.madeso.guru.domain.UnitSystem): String {
    val time = goals.filterIsInstance<com.madeso.guru.domain.SectionGoal.Time>().sumOf { it.ms }
    val distance = goals.filterIsInstance<com.madeso.guru.domain.SectionGoal.Distance>().sumOf { it.meters }
    return listOfNotNull(
        time.takeIf { it > 0 }?.let { com.madeso.guru.domain.Formatters.duration(it) },
        distance.takeIf { it > 0 }?.let { Intervals.formatDistance(it, units) },
    ).joinToString(" + ")
}

@Composable
private fun SwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit, onTest: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        IconButton(onClick = onTest) { Icon(Icons.Filled.PlayCircle, contentDescription = "Test: $title") }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

/** Section types: name, color, optional icon and spoken prompt. */
@Composable
fun IntervalTypesScreen(
    onBack: () -> Unit,
    iconPick: DisplayIconPick = DisplayIconPick.None,
    viewModel: IntervalsViewModel = viewModel(factory = IntervalsViewModel.Factory),
) {
    val types by viewModel.types.collectAsStateWithLifecycle()
    // Null: no dialog; id 0: new type. Saved, so the dialog is still open after choosing an icon.
    var editing by rememberSaveable { mutableStateOf<Long?>(null) }
    Scaffold(
        topBar = { BackTopBar("Section types", onBack) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { editing = 0L },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("New type") },
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(types, key = { it.id }) { type ->
                Card(Modifier.fillMaxWidth().clickable { editing = type.id }) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(28.dp).background(Color(type.color), CircleShape), contentAlignment = Alignment.Center) {
                            DisplayIcon.fromStored(type.icon)?.let { Icon(it.vector, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp)) }
                        }
                        Spacer(Modifier.size(16.dp))
                        Column(Modifier.weight(1f)) {
                            Text(type.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                type.prompt?.let { "Says \"$it\"" } ?: "No prompt",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
    val typeToEdit = when (val id = editing) {
        null -> null
        0L -> IntervalTypeEntity(name = "", color = SectionColors.first())
        else -> types.firstOrNull { it.id == id }
    }
    // Hidden from a back gesture's preview, keeping its drafts (see PickerDialogHost).
    PickerDialogHost(editing) {
        typeToEdit?.let { type ->
            TypeDialog(
                type = type,
                iconPick = iconPick,
                onDismiss = { editing = null },
                onSave = {
                    viewModel.saveType(it)
                    editing = null
                },
                onDelete = {
                    viewModel.deleteType(type.id)
                    editing = null
                },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TypeDialog(type: IntervalTypeEntity, iconPick: DisplayIconPick, onDismiss: () -> Unit, onSave: (IntervalTypeEntity) -> Unit, onDelete: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(type.name) }
    var color by rememberSaveable { mutableStateOf(type.color) }
    var icon by rememberSaveable { mutableStateOf(type.icon) }
    PickedDisplayIconEffect(iconPick) { icon = it?.id }
    var prompt by rememberSaveable { mutableStateOf(type.prompt.orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (type.id == 0L) "New section type" else "Edit ${type.name}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("Color", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (option in SectionColors) {
                        val selected = option == color
                        Box(
                            Modifier
                                .size(32.dp)
                                .background(Color(option), CircleShape)
                                .border(if (selected) 3.dp else 0.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                .clickable { color = option },
                        )
                    }
                }
                Text("Icon (optional)", style = MaterialTheme.typography.labelLarge)
                DisplayIconField(
                    icon = DisplayIcon.fromStored(icon),
                    onChoose = { iconPick.open(DisplayIcon.fromStored(icon), "No icon") },
                )
                OutlinedTextField(
                    prompt,
                    { prompt = it },
                    label = { Text("Spoken prompt (optional)") },
                    supportingText = { Text("Read out when a section of this type starts, if voice prompts are on") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (type.id != 0L) {
                    TextButton(onClick = onDelete) { Text("Delete type", color = MaterialTheme.colorScheme.error) }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(type.copy(name = name.trim(), color = color, icon = icon, prompt = prompt.trim().ifBlank { null })) },
                enabled = name.isNotBlank(),
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
