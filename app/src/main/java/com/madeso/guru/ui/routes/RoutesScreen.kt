package com.madeso.guru.ui.routes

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Route
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.madeso.guru.data.ErrorLogRepository
import com.madeso.guru.data.db.RouteEntity
import com.madeso.guru.data.settings.AppSettings
import com.madeso.guru.domain.Formatters
import com.madeso.guru.domain.UnitSystem
import com.madeso.guru.ui.common.ImportEvent
import com.madeso.guru.ui.common.ImportEventEffect
import com.madeso.guru.ui.common.rememberImportGpxAction
import com.madeso.guru.ui.common.TitleTopBar
import com.madeso.guru.ui.common.plural
import com.madeso.guru.export.GpxImporter
import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import com.madeso.guru.ui.common.formatDateTime
import com.madeso.guru.ui.common.guruViewModelFactory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class RoutesViewModel(
    routes: Flow<List<RouteEntity>>,
    settings: Flow<AppSettings>,
    private val importer: GpxImporter,
    private val errorLog: ErrorLogRepository,
) : ViewModel() {
    /** Null until the first database load completes. */
    val routes: StateFlow<List<RouteEntity>?> = routes
        .map<List<RouteEntity>, List<RouteEntity>?> { it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val settings: StateFlow<AppSettings> =
        settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    private val _importEvent = MutableStateFlow<ImportEvent?>(null)
    val importEvent: StateFlow<ImportEvent?> = _importEvent.asStateFlow()

    /** Every track and route in the file becomes a planned route; a single one is opened. */
    fun importGpx(uri: Uri) = viewModelScope.launch {
        _importEvent.value = runCatching {
            val document = importer.read(uri)
            if (document.tracks.isEmpty()) {
                ImportEvent("No tracks or routes found in ${document.fileName}")
            } else {
                val ids = importer.importRoutes(document)
                ImportEvent("Imported " + plural(ids.size, "route", "routes"), ids.singleOrNull())
            }
        }.getOrElse {
            errorLog.report("GPX import", it, details = uri.toString())
            ImportEvent(it.message ?: "Import failed")
        }
    }

    fun importEventHandled() {
        _importEvent.value = null
    }

    companion object {
        val Factory = guruViewModelFactory { app, _ ->
            RoutesViewModel(
                app.container.routeRepository.observeAll(),
                app.container.settingsRepository.settings,
                app.container.gpxImporter,
                app.container.errorLog,
            )
        }
    }
}

@Composable
fun RoutesScreen(
    onOpenRoute: (Long) -> Unit,
    onNewRoute: () -> Unit,
    viewModel: RoutesViewModel = viewModel(factory = RoutesViewModel.Factory),
) {
    val routes by viewModel.routes.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val importEvent by viewModel.importEvent.collectAsStateWithLifecycle()
    ImportEventEffect(importEvent, onOpen = onOpenRoute, onHandled = viewModel::importEventHandled)
    val importGpx = rememberImportGpxAction(viewModel::importGpx)
    Scaffold(
        topBar = { TitleTopBar("Routes", menu = listOf(importGpx)) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onNewRoute,
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("Plan route") },
            )
        },
    ) { padding ->
        val list = routes
        when {
            list == null -> Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            list.isEmpty() -> Box(Modifier.padding(padding).fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Text(
                    "No routes yet.\nPlan one on the map, save a recorded activity as a route, or import a GPX file.",
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            else -> LazyColumn(
                modifier = Modifier.padding(padding).fillMaxSize(),
                // Leave room for the floating action button below the last item.
                contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(list, key = { it.id }) { route ->
                    RouteRow(route, settings.units, onClick = { onOpenRoute(route.id) })
                }
            }
        }
    }
}

@Composable
private fun RouteRow(route: RouteEntity, units: UnitSystem, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Route, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.size(16.dp))
            Column(Modifier.weight(1f)) {
                Text(route.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    formatDateTime(route.updatedAt),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(Formatters.distance(route.distanceMeters, units), style = MaterialTheme.typography.titleMedium)
        }
    }
}
