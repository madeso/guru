package com.madeso.guru.ui.settings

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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.madeso.guru.data.settings.AppSettings
import com.madeso.guru.data.settings.SettingsRepository
import com.madeso.guru.domain.ServerUrls
import com.madeso.guru.domain.TileProvider
import com.madeso.guru.domain.TileProviders
import com.madeso.guru.ui.common.BackTopBar
import com.madeso.guru.ui.common.guruViewModelFactory
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MapProvidersViewModel(private val repo: SettingsRepository) : ViewModel() {
    val settings: StateFlow<AppSettings?> = repo.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun select(id: String) {
        viewModelScope.launch { repo.selectTileProvider(id) }
    }

    fun save(provider: TileProvider, select: Boolean) {
        viewModelScope.launch {
            repo.saveTileProvider(provider)
            if (select) repo.selectTileProvider(provider.id)
        }
    }

    /** Deletes a custom provider or resets an edited built-in one. */
    fun remove(id: String) {
        viewModelScope.launch { repo.removeTileProvider(id) }
    }

    companion object {
        val Factory = guruViewModelFactory { app, _ -> MapProvidersViewModel(app.container.settingsRepository) }
    }
}

@Composable
fun MapProvidersScreen(
    onBack: () -> Unit,
    viewModel: MapProvidersViewModel = viewModel(factory = MapProvidersViewModel.Factory),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<TileProvider?>(null) }
    var removing by remember { mutableStateOf<TileProvider?>(null) }
    Scaffold(
        topBar = { BackTopBar("Map providers", onBack) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    val all = settings?.tileProviders ?: return@ExtendedFloatingActionButton
                    editing = TileProvider(TileProviders.newCustomId(all), "", "", "© OpenStreetMap contributors")
                },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("Add provider") },
            )
        },
    ) { padding ->
        val current = settings ?: return@Scaffold
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Text(
                    "The selected provider's map tiles are used for OpenStreetMap maps and the route planner, " +
                        "and its attribution is shown on the map. Check a server's usage policy before adding it.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            items(current.tileProviders, key = { it.id }) { provider ->
                ProviderRow(
                    provider = provider,
                    selected = provider.id == current.tileProvider.id,
                    onSelect = { viewModel.select(provider.id) },
                    onEdit = { editing = provider },
                )
            }
        }
    }
    editing?.let { provider ->
        val isNew = settings?.tileProviders?.none { it.id == provider.id } ?: true
        ProviderEditDialog(
            provider = provider,
            isNew = isNew,
            onDismiss = { editing = null },
            onSave = {
                viewModel.save(it, select = isNew)
                editing = null
            },
            onRemove = { removing = provider },
        )
    }
    removing?.let { provider ->
        val reset = provider.isBuiltIn
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text(if (reset) "Reset ${provider.name}?" else "Delete ${provider.name}?") },
            text = {
                Text(
                    if (reset) {
                        "Your changes to the name, URL, attribution and notes will be lost."
                    } else {
                        "The provider will be removed. If it is selected, OpenStreetMap is used instead."
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.remove(provider.id)
                    removing = null
                    editing = null
                }) {
                    Text(
                        if (reset) "Reset" else "Delete",
                        color = if (reset) Color.Unspecified else MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("Cancel") } },
        )
    }
}

private fun TileProvider.isEdited(): Boolean = isBuiltIn && this != TileProviders.default(id)

@Composable
private fun ProviderRow(provider: TileProvider, selected: Boolean, onSelect: () -> Unit, onEdit: () -> Unit) {
    Card(
        Modifier.fillMaxWidth().clickable(onClick = onSelect),
        colors = if (selected) {
            CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
        } else {
            CardDefaults.cardColors()
        },
    ) {
        Row(Modifier.padding(start = 4.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = selected, onClick = onSelect)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                val tag = when {
                    !provider.isBuiltIn -> " • Custom"
                    provider.isEdited() -> " • Edited"
                    else -> ""
                }
                Text(provider.name + tag, style = MaterialTheme.typography.titleMedium)
                if (provider.description.isNotBlank()) {
                    Text(provider.description, style = MaterialTheme.typography.bodySmall)
                }
                Text(
                    provider.attribution.ifBlank { "No attribution" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    provider.url,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            IconButton(onClick = onEdit) { Icon(Icons.Filled.Edit, contentDescription = "Edit ${provider.name}") }
        }
    }
}

@Composable
private fun ProviderEditDialog(
    provider: TileProvider,
    isNew: Boolean,
    onDismiss: () -> Unit,
    onSave: (TileProvider) -> Unit,
    onRemove: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(provider.name) }
    var url by rememberSaveable { mutableStateOf(provider.url) }
    var attribution by rememberSaveable { mutableStateOf(provider.attribution) }
    var description by rememberSaveable { mutableStateOf(provider.description) }
    var allowsDownload by rememberSaveable { mutableStateOf(provider.allowsDownload) }
    val normalizedUrl = ServerUrls.normalizeTileUrl(url)
    val valid = name.isNotBlank() && normalizedUrl != null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "Add map provider" else "Edit ${provider.name}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = TileProviders.clean(it) },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = TileProviders.clean(it) },
                    label = { Text("Tile URL") },
                    supportingText = { Text("With {z}, {x} and {y}, or a base URL serving /{z}/{x}/{y}.png") },
                    isError = url.isNotBlank() && normalizedUrl == null,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = attribution,
                    onValueChange = { attribution = TileProviders.clean(it) },
                    label = { Text("Attribution") },
                    supportingText = { Text("Shown on the map, as required by most tile servers") },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = TileProviders.clean(it) },
                    label = { Text("Notes (optional)") },
                    modifier = Modifier.fillMaxWidth(),
                )
                // Built-in providers are community servers that forbid bulk downloads, so only own ones offer this.
                if (!provider.isBuiltIn) {
                    Row(
                        Modifier.fillMaxWidth().toggleable(allowsDownload, role = Role.Checkbox) { allowsDownload = it },
                        verticalAlignment = Alignment.Top,
                    ) {
                        Checkbox(checked = allowsDownload, onCheckedChange = null)
                        Column(Modifier.padding(start = 12.dp)) {
                            Text("Allows downloading areas", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "Only turn this on if the server's terms permit downloading map areas for offline use, " +
                                    "for example your own or a paid tile server.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                when {
                    !isNew && !provider.isBuiltIn -> TextButton(onClick = onRemove) {
                        Text("Delete provider", color = MaterialTheme.colorScheme.error)
                    }
                    provider.isEdited() -> TextButton(onClick = onRemove) { Text("Reset to default") }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = valid,
                onClick = {
                    onSave(
                        provider.copy(
                            name = name.trim(),
                            url = normalizedUrl ?: return@TextButton,
                            attribution = attribution.trim(),
                            description = description.trim(),
                            allowsDownload = allowsDownload && !provider.isBuiltIn,
                        ),
                    )
                },
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
