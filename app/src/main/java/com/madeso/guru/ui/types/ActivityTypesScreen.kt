package com.madeso.guru.ui.types

import com.madeso.guru.ui.icons.PickerDialogHost
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.SyncAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.madeso.guru.data.TypeUsage
import com.madeso.guru.domain.ActivityCategory
import com.madeso.guru.domain.ActivityType
import com.madeso.guru.domain.ActivityTypeCatalog
import com.madeso.guru.domain.DisplayIcon
import com.madeso.guru.domain.EnergyFormula
import com.madeso.guru.domain.HealthSync
import com.madeso.guru.ui.common.BackTopBar
import com.madeso.guru.ui.common.MenuAction
import com.madeso.guru.ui.common.icon
import com.madeso.guru.ui.common.vector
import com.madeso.guru.ui.common.plural
import com.madeso.guru.ui.icons.DisplayIconField
import com.madeso.guru.ui.icons.DisplayIconPick
import com.madeso.guru.ui.icons.PickedDisplayIconEffect
import kotlinx.coroutines.launch

/** Every category with its types, in the order pickers show them; categories and types can be reordered. */
@Composable
fun ActivityTypesScreen(
    onBack: () -> Unit,
    onEdit: (key: String?) -> Unit,
    onOpenMapping: () -> Unit,
    iconPick: DisplayIconPick = DisplayIconPick.None,
    viewModel: ActivityTypesViewModel = viewModel(factory = ActivityTypesViewModel.Factory),
) {
    val catalog by viewModel.catalog.collectAsStateWithLifecycle()
    // Null: no dialog; "": new category. Saved, so the dialog is still open after choosing an icon.
    var editingCategory by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmRestore by remember { mutableStateOf(false) }
    Scaffold(
        topBar = {
            BackTopBar(
                "Activity types",
                onBack,
                menu = listOf(
                    MenuAction("Add category", Icons.Filled.Add) { editingCategory = "" },
                    MenuAction("Health Connect mapping", Icons.Filled.SyncAlt, onClick = onOpenMapping),
                    MenuAction("Restore default types", Icons.Filled.Restore) { confirmRestore = true },
                ),
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { onEdit(null) },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("New type") },
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(bottom = 88.dp),
        ) {
            item {
                Text(
                    "Types are stored with activities, start presets and plans. Deleting a type moves what uses it to another type.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            catalog.categories.forEachIndexed { categoryIndex, category ->
                item(key = "category-${category.key}") {
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, top = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(category.vector, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            category.label,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f).padding(start = 12.dp),
                        )
                        MoveButtons(
                            canMoveUp = categoryIndex > 0,
                            canMoveDown = categoryIndex < catalog.categories.lastIndex,
                            what = category.label,
                            onMove = { viewModel.moveCategory(category.key, it) },
                        )
                        IconButton(onClick = { editingCategory = category.key }) {
                            Icon(Icons.Filled.Edit, contentDescription = "Edit ${category.label}")
                        }
                    }
                }
                val types = catalog.infos.filter { it.categoryKey == category.key }
                if (types.isEmpty()) {
                    item(key = "empty-${category.key}") {
                        Text(
                            "No types",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                }
                types.forEachIndexed { index, info ->
                    item(key = "type-${info.key}") {
                        ListItem(
                            leadingContent = { Icon(info.type.icon, contentDescription = null) },
                            headlineContent = { Text(info.label) },
                            supportingContent = { Text(typeSummary(info.met, info.showsSpeed, info.countsSteps)) },
                            trailingContent = {
                                MoveButtons(
                                    canMoveUp = index > 0,
                                    canMoveDown = index < types.lastIndex,
                                    what = info.label,
                                    onMove = { viewModel.moveType(info.key, it) },
                                )
                            },
                            modifier = Modifier.clickable { onEdit(info.key) },
                        )
                    }
                }
            }
        }
    }
    // Hidden from a back gesture's preview, keeping its drafts (see PickerDialogHost).
    PickerDialogHost(editingCategory) {
        editingCategory?.let { key ->
            val category = catalog.categories.firstOrNull { it.key == key }
            if (key.isNotEmpty() && category == null) {
                editingCategory = null
            } else {
                CategoryDialog(
                    category = category,
                    catalog = catalog,
                    iconPick = iconPick,
                    onDismiss = { editingCategory = null },
                    onSave = {
                        viewModel.saveCategory(it)
                        editingCategory = null
                    },
                    onDelete = { replacement ->
                        viewModel.deleteCategory(key, replacement)
                        editingCategory = null
                    },
                )
            }
        }
    }
    if (confirmRestore) {
        AlertDialog(
            onDismissRequest = { confirmRestore = false },
            title = { Text("Restore default types?") },
            text = { Text("Adds the built-in categories and types that were deleted. Your own types and edits are kept.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.restoreDefaults()
                    confirmRestore = false
                }) { Text("Restore") }
            },
            dismissButton = { TextButton(onClick = { confirmRestore = false }) { Text("Cancel") } },
        )
    }
}

private fun typeSummary(met: Double, showsSpeed: Boolean, countsSteps: Boolean): String = listOfNotNull(
    "MET ${ActivityTypeEditorViewModel.formatMet(met)}",
    if (showsSpeed) "speed" else "pace",
    "steps".takeIf { countsSteps },
).joinToString(" • ")

@Composable
private fun MoveButtons(canMoveUp: Boolean, canMoveDown: Boolean, what: String, onMove: (Int) -> Unit) {
    Row {
        IconButton(onClick = { onMove(-1) }, enabled = canMoveUp) { Icon(Icons.Filled.ArrowUpward, contentDescription = "Move $what up") }
        IconButton(onClick = { onMove(1) }, enabled = canMoveDown) { Icon(Icons.Filled.ArrowDownward, contentDescription = "Move $what down") }
    }
}

/** Adds ([category] null) or edits a category; deleting moves its types to another category. */
@Composable
private fun CategoryDialog(
    category: ActivityCategory?,
    catalog: ActivityTypeCatalog,
    iconPick: DisplayIconPick,
    onDismiss: () -> Unit,
    onSave: (ActivityCategory) -> Unit,
    onDelete: (replacement: String) -> Unit,
) {
    var label by rememberSaveable { mutableStateOf(category?.label.orEmpty()) }
    var icon by rememberSaveable { mutableStateOf(category?.icon ?: ActivityCategory.DEFAULT_ICON) }
    PickedDisplayIconEffect(iconPick) { picked -> picked?.let { icon = it.id } }
    var deleting by rememberSaveable { mutableStateOf(false) }
    val others = catalog.categories.filter { it.key != category?.key }
    var replacement by rememberSaveable { mutableStateOf(others.firstOrNull()?.key) }
    val typeCount = catalog.infos.count { it.categoryKey == category?.key }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (category == null) "New category" else if (deleting) "Delete ${category.label}?" else "Edit ${category.label}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (deleting) {
                    if (typeCount == 0) {
                        Text("It has no types.")
                    } else {
                        Text("Its ${plural(typeCount, "type", "types")} move to:")
                        OptionField(
                            label = "Category",
                            options = others,
                            selected = others.firstOrNull { it.key == replacement },
                            text = { it?.label.orEmpty() },
                            onSelect = { replacement = it?.key },
                        )
                    }
                } else {
                    OutlinedTextField(label, { label = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Text("Icon", style = MaterialTheme.typography.labelLarge)
                    DisplayIconField(icon = DisplayIcon(icon), onChoose = { iconPick.open(DisplayIcon(icon), null) })
                    if (category != null && others.isNotEmpty()) {
                        TextButton(onClick = { deleting = true }) { Text("Delete category", color = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        },
        confirmButton = {
            if (deleting) {
                TextButton(onClick = { replacement?.let(onDelete) }, enabled = replacement != null) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            } else {
                TextButton(
                    onClick = { onSave(ActivityCategory(category?.key.orEmpty(), label.trim(), icon)) },
                    enabled = label.isNotBlank(),
                ) { Text("Save") }
            }
        },
        dismissButton = { TextButton(onClick = { if (deleting) deleting = false else onDismiss() }) { Text("Cancel") } },
    )
}

/** Adds or edits one type: name, category, icon, calorie estimate, display and Health Connect export type. */
@Composable
fun ActivityTypeEditorScreen(
    onDone: () -> Unit,
    iconPick: DisplayIconPick = DisplayIconPick.None,
    viewModel: ActivityTypeEditorViewModel = viewModel(factory = ActivityTypeEditorViewModel.Factory),
) {
    val draft by viewModel.draft.collectAsStateWithLifecycle()
    val catalog = com.madeso.guru.domain.ActivityTypes.catalog
    val scope = rememberCoroutineScope()
    PickedDisplayIconEffect(iconPick) { picked -> picked?.let { icon -> viewModel.update { it.copy(icon = icon.id) } } }
    var deleting by remember { mutableStateOf(false) }
    val canDelete = !viewModel.isNew && catalog.types.size > 1
    Scaffold(
        topBar = {
            BackTopBar(
                if (viewModel.isNew) "New activity type" else "Edit ${ActivityType(viewModel.key).label}",
                onDone,
                menu = if (canDelete) listOf(MenuAction("Delete type", Icons.Filled.Delete, destructive = true) { deleting = true }) else emptyList(),
                actions = {
                    TextButton(onClick = { scope.launch { if (viewModel.save()) onDone() } }, enabled = draft.valid) { Text("Save") }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                draft.label,
                { value -> viewModel.update { it.copy(label = value) } },
                label = { Text("Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OptionField(
                label = "Category",
                options = catalog.categories,
                selected = catalog.categories.firstOrNull { it.key == draft.categoryKey },
                text = { it?.label.orEmpty() },
                onSelect = { category -> category?.let { c -> viewModel.update { it.copy(categoryKey = c.key) } } },
            )
            Text("Icon", style = MaterialTheme.typography.labelLarge)
            DisplayIconField(icon = DisplayIcon(draft.icon), onChoose = { iconPick.open(DisplayIcon(draft.icon), null) })
            Text("Calories", style = MaterialTheme.typography.labelLarge)
            OutlinedTextField(
                draft.met,
                { value -> viewModel.update { it.copy(met = value) } },
                label = { Text("MET") },
                supportingText = {
                    Text(
                        if (draft.parsedMet == null) "Enter a number from 1 to 30" else
                            "Metabolic equivalent, e.g. 3.5 walking, 6 hiking, 10 running. Used without a heart rate sensor.",
                    )
                },
                isError = draft.parsedMet == null,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OptionField(
                label = "Estimate from",
                options = EnergyFormula.entries,
                selected = draft.formula,
                text = { it?.label.orEmpty() },
                onSelect = { formula -> formula?.let { f -> viewModel.update { it.copy(formula = f) } } },
            )
            SwitchRow("Show speed instead of pace", draft.showsSpeed) { value -> viewModel.update { it.copy(showsSpeed = value) } }
            SwitchRow("Count steps", draft.countsSteps) { value -> viewModel.update { it.copy(countsSteps = value) } }
            Text("Health Connect", style = MaterialTheme.typography.labelLarge)
            OptionField(
                label = "Exported as",
                options = HealthSync.exerciseTypes.map { it.first },
                selected = draft.exerciseType,
                text = { it?.let(HealthSync::exerciseTypeName).orEmpty() },
                onSelect = { type -> type?.let { t -> viewModel.update { it.copy(exerciseType = t) } } },
            )
            Text(
                "Which Guru type imported workouts become is set under Health Connect mapping on the Activity types screen.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    if (deleting) {
        DeleteTypeDialog(
            key = viewModel.key,
            catalog = catalog,
            loadUsage = viewModel::usage,
            onDismiss = { deleting = false },
            onDelete = { replacement ->
                scope.launch {
                    viewModel.delete(replacement)
                    deleting = false
                    onDone()
                }
            },
        )
    }
}

@Composable
private fun DeleteTypeDialog(
    key: String,
    catalog: ActivityTypeCatalog,
    loadUsage: suspend () -> TypeUsage,
    onDismiss: () -> Unit,
    onDelete: (replacement: String) -> Unit,
) {
    var usage by remember { mutableStateOf<TypeUsage?>(null) }
    LaunchedEffect(key) { usage = loadUsage() }
    val others = catalog.types.filter { it.name != key }
    var replacement by remember { mutableStateOf(catalog.fallback.takeIf { it.name != key } ?: others.firstOrNull()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete ${ActivityType(key).label}?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val u = usage
                Text(
                    when {
                        u == null -> "Checking what uses it…"
                        u.total == 0 -> "Nothing uses it. Health Connect workouts mapped to it will get their default type."
                        else -> "Used by " + listOfNotNull(
                            u.activities.takeIf { it > 0 }?.let { plural(it, "activity", "activities") },
                            u.presets.takeIf { it > 0 }?.let { plural(it, "start preset", "start presets") },
                            u.planEvents.takeIf { it > 0 }?.let { plural(it, "plan workout", "plan workouts") },
                        ).joinToString(", ") + ". They will become:"
                    },
                )
                if (u != null && u.total > 0) {
                    OptionField(
                        label = "Activity type",
                        options = others,
                        selected = replacement,
                        text = { it?.label.orEmpty() },
                        onSelect = { replacement = it },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { replacement?.let { onDelete(it.name) } }, enabled = usage != null && replacement != null) {
                Text("Delete", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Which Health Connect exercise type each Guru type is exported as, and which Guru type each is imported as. */
@Composable
fun HealthTypeMappingScreen(
    onBack: () -> Unit,
    viewModel: ActivityTypesViewModel = viewModel(factory = ActivityTypesViewModel.Factory),
) {
    val catalog by viewModel.catalog.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Scaffold(topBar = { BackTopBar("Health Connect mapping", onBack) }) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            PrimaryTabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Export") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Import") })
            }
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (tab == 0) {
                    item {
                        Hint("The Health Connect exercise type each Guru type is exported as. Re-export activities to update ones already shared.")
                    }
                    item { MappingHeader("Guru type", "Health Connect type") }
                    items(catalog.infos, key = { it.key }) { info ->
                        MappingRow(info.label, ActivityType(info.key).icon) {
                        OptionField(
                            label = null,
                            modifier = it,
                            options = HealthSync.exerciseTypes.map { it.first },
                            selected = info.exerciseType,
                            text = { it?.let(HealthSync::exerciseTypeName).orEmpty() },
                            onSelect = { type -> type?.let { viewModel.setExportType(info.key, it) } },
                        )
                        }
                    }
                } else {
                    item {
                        Hint("The Guru type workouts from other apps become, per Health Connect exercise type. Applies to the next import and to Import again.")
                    }
                    item { MappingHeader("Health Connect type", "Guru type") }
                    items(HealthSync.exerciseTypes, key = { it.first }) { (exerciseType, name) ->
                        val default = HealthSync.defaultActivityType(exerciseType, catalog)
                        MappingRow(name, null) { modifier ->
                            OptionField(
                                label = null,
                                modifier = modifier,
                                options = listOf<ActivityType?>(null) + catalog.types,
                                selected = catalog.importOverrides[exerciseType]?.let(::ActivityType)?.takeIf { catalog.has(it) },
                                text = { it?.label ?: "Default (${default.label})" },
                                onSelect = { viewModel.setImportMapping(exerciseType, it?.name) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MappingHeader(from: String, to: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(from, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(MAPPING_ARROW))
        Text(to, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1.3f))
    }
}

/** "[from] → [to]": the source on the left, an arrow, and the target chooser on the right. */
@Composable
private fun MappingRow(from: String, icon: ImageVector?, to: @Composable (Modifier) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
            }
            Text(from, style = MaterialTheme.typography.bodyLarge)
        }
        Icon(
            Icons.AutoMirrored.Filled.ArrowForward,
            contentDescription = "maps to",
            modifier = Modifier.width(MAPPING_ARROW),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        to(Modifier.weight(1.3f))
    }
}

private val MAPPING_ARROW = 32.dp

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun SwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

/** A read-only text field that opens a menu of [options]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> OptionField(
    label: String?,
    options: List<T>,
    selected: T?,
    text: (T?) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }, modifier = modifier) {
        OutlinedTextField(
            value = text(selected),
            onValueChange = {},
            readOnly = true,
            label = label?.let { { Text(it) } },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            for (option in options) {
                DropdownMenuItem(text = { Text(text(option)) }, onClick = {
                    onSelect(option)
                    expanded = false
                })
            }
        }
    }
}