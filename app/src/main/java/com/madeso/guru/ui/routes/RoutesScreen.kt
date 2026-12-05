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
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Map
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
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.madeso.guru.data.ErrorLogRepository
import com.madeso.guru.data.db.RouteEntity
import com.madeso.guru.data.settings.AppSettings
import com.madeso.guru.data.settings.CollectionView
import com.madeso.guru.domain.Geo
import com.madeso.guru.domain.RouteFollowStats
import com.madeso.guru.domain.RowMap
import com.madeso.guru.ui.activities.ActivityRowCard
import androidx.compose.material.icons.filled.Tune
import androidx.compose.runtime.produceState
import com.madeso.guru.domain.LatLon
import com.madeso.guru.domain.UnitSystem
import com.madeso.guru.ui.common.ImportEvent
import com.madeso.guru.ui.common.ImportEventEffect
import com.madeso.guru.ui.common.MenuAction
import com.madeso.guru.ui.common.rememberImportGpxAction
import com.madeso.guru.ui.common.TitleTopBar
import com.madeso.guru.ui.common.plural
import com.madeso.guru.export.GpxImporter
import android.net.Uri
import com.madeso.guru.ui.map.CollectionMap
import com.madeso.guru.ui.map.MapLine
import com.madeso.guru.ui.map.rememberRouteColor
import com.madeso.guru.ui.map.rememberTrackColor
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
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
    followStats: Flow<Map<Long, RouteFollowStats>>,
    private val importer: GpxImporter,
    private val errorLog: ErrorLogRepository,
    private val loadRoute: suspend (Long) -> List<LatLon>,
    private val handle: SavedStateHandle,
) : ViewModel() {
    /** Null until the first database load completes. */
    val routes: StateFlow<List<RouteEntity>?> = routes
        .map<List<RouteEntity>, List<RouteEntity>?> { it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val settings: StateFlow<AppSettings> =
        settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    /** How often each route was followed, by route id, for the rows. */
    val followStats: StateFlow<Map<Long, RouteFollowStats>> =
        followStats.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /** Simplified lines for the rows' maps, keyed like [lineCache]. */
    private val rowLines = java.util.concurrent.ConcurrentHashMap<Long, List<LatLon>>()

    /** [route]'s simplified line for a row's map. */
    suspend fun line(route: RouteEntity): List<LatLon> =
        rowLines.getOrPut(route.id * 31 + route.updatedAt) { Geo.simplify(loadRoute(route.id), ROW_LINE_TOLERANCE_METERS) }

    private val viewOverride = handle.getStateFlow<String?>(KEY_VIEW, null)

    /** List or map: the setting's default until switched from the menu. */
    val view: StateFlow<CollectionView> = combine(viewOverride, this.settings) { override, appSettings ->
        CollectionView.entries.firstOrNull { it.name == override } ?: appSettings.routesView
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CollectionView.LIST)

    fun toggleView() {
        handle[KEY_VIEW] = (if (view.value == CollectionView.MAP) CollectionView.LIST else CollectionView.MAP).name
    }

    /** Simplified lines, loaded once per route. */
    private val lineCache = mutableMapOf<Long, MapLine>()

    /** Every planned route's line for the map view; null in the list view or while loading. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val mapLines: StateFlow<List<MapLine>?> = combine(this.routes, view) { list, view ->
        list.takeIf { view == CollectionView.MAP }
    }.mapLatest { list ->
        list?.map { route ->
            // An edited route is saved with a new time, so the cache key includes it.
            lineCache.getOrPut(route.id * 31 + route.updatedAt) { MapLine(route.id, loadRoute(route.id)) }.copy(id = route.id)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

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
        private const val KEY_VIEW = "view"
        private const val ROW_LINE_TOLERANCE_METERS = 10.0

        val Factory = guruViewModelFactory { app, handle ->
            RoutesViewModel(
                app.container.routeRepository.observeAll(),
                app.container.settingsRepository.settings,
                app.container.activityRepository.observeRouteFollowStats(),
                app.container.gpxImporter,
                app.container.errorLog,
                { id -> app.container.routeRepository.get(id)?.points.orEmpty() },
                handle,
            )
        }
    }
}

@Composable
fun RoutesScreen(
    onOpenRoute: (Long) -> Unit,
    onNewRoute: () -> Unit,
    onOpenDisplay: () -> Unit = {},
    viewModel: RoutesViewModel = viewModel(factory = RoutesViewModel.Factory),
) {
    val routes by viewModel.routes.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val importEvent by viewModel.importEvent.collectAsStateWithLifecycle()
    ImportEventEffect(importEvent, onOpen = onOpenRoute, onHandled = viewModel::importEventHandled)
    val importGpx = rememberImportGpxAction(viewModel::importGpx)
    val view by viewModel.view.collectAsStateWithLifecycle()
    val mapLines by viewModel.mapLines.collectAsStateWithLifecycle()
    val followStats by viewModel.followStats.collectAsStateWithLifecycle()
    val viewToggle = if (view == CollectionView.MAP) {
        MenuAction("Show as list", Icons.AutoMirrored.Filled.List, onClick = viewModel::toggleView)
    } else {
        MenuAction("Show as map", Icons.Filled.Map, onClick = viewModel::toggleView)
    }
    Scaffold(
        topBar = {
            TitleTopBar("Routes", menu = listOf(viewToggle, importGpx, MenuAction("Route display", Icons.Filled.Tune, onClick = onOpenDisplay)))
        },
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
            view == CollectionView.MAP -> {
                val lines = mapLines
                if (lines == null) {
                    Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                } else {
                    CollectionMap(
                        lines = lines,
                        style = settings.mapStyle,
                        color = if (settings.routeRow.trackColor) rememberTrackColor(settings.mapStyle) else rememberRouteColor(),
                        onOpen = onOpenRoute,
                        modifier = Modifier.padding(padding).fillMaxSize().padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 88.dp),
                    )
                }
            }
            else -> LazyColumn(
                modifier = Modifier.padding(padding).fillMaxSize(),
                // Leave room for the floating action button below the last item.
                contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val row = settings.routeRow
                items(list, key = { it.id }) { route ->
                    val line by produceState<List<LatLon>?>(null, route.id, route.updatedAt, row.map) {
                        value = if (row.map == RowMap.NONE) null else viewModel.line(route)
                    }
                    ActivityRowCard(
                        icon = Icons.Filled.Route,
                        display = routeRowDisplay(route, row, settings.units, followStats[route.id]),
                        weather = null,
                        units = settings.units,
                        onClick = { onOpenRoute(route.id) },
                        mapLine = line,
                        mapKind = row.map,
                        mapAsRoute = !row.trackColor,
                    )
                }
            }
        }
    }
}
