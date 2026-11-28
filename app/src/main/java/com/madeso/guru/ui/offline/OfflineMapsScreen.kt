package com.madeso.guru.ui.offline

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.madeso.guru.data.MapFile
import com.madeso.guru.data.db.OfflineAreaEntity
import com.madeso.guru.domain.MapDataMode
import com.madeso.guru.domain.OfflineMaps
import com.madeso.guru.ui.common.BackTopBar
import com.madeso.guru.ui.common.formatDateTime
import kotlinx.coroutines.launch

/** Offline maps: when maps may download, downloaded areas, imported map files and the browsing cache. */
@Composable
fun OfflineMapsScreen(
    onBack: () -> Unit,
    onDownloadArea: () -> Unit,
    viewModel: OfflineMapsViewModel = viewModel(factory = OfflineMapsViewModel.Factory),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val areas by viewModel.areas.collectAsStateWithLifecycle()
    val mapFiles by viewModel.mapFiles.collectAsStateWithLifecycle()
    val cacheBytes by viewModel.cacheBytes.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var deleteArea by remember { mutableStateOf<OfflineAreaEntity?>(null) }
    var deleteFile by remember { mutableStateOf<MapFile?>(null) }
    LifecycleResumeEffect(Unit) {
        viewModel.refreshCacheSize()
        onPauseOrDispose {}
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val error = viewModel.import(uri)
                Toast.makeText(context, error ?: "Map file imported", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Scaffold(topBar = { BackTopBar("Offline maps", onBack) }) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Title("Load map tiles")
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                MapDataMode.entries.forEachIndexed { index, mode ->
                    SegmentedButton(
                        selected = settings.mapDataMode == mode,
                        onClick = { viewModel.setMapDataMode(mode) },
                        shape = SegmentedButtonDefaults.itemShape(index, MapDataMode.entries.size),
                    ) { Text(mode.label, maxLines = 1) }
                }
            }
            Note(settings.mapDataMode.description)

            HorizontalDivider()
            Title("Downloaded areas")
            val provider = settings.tileProvider
            Note(
                if (provider.canDownloadAreas) {
                    "Areas are downloaded from ${provider.name}, the map provider in use, and only show with it."
                } else {
                    "${provider.name} doesn't allow downloading areas: the built-in providers are free community " +
                        "servers whose usage policies forbid it. Add your own provider whose terms allow it in Map " +
                        "providers, or import a map file below."
                },
            )
            val list = areas
            if (list != null && list.isEmpty()) Note("No areas downloaded yet.")
            list?.forEach { area ->
                AreaCard(
                    area = area,
                    onRefresh = { viewModel.refresh(area.id) },
                    onCancel = { viewModel.cancel(area.id) },
                    onDelete = { deleteArea = area },
                )
            }
            Button(onClick = onDownloadArea, enabled = provider.canDownloadAreas, modifier = Modifier.fillMaxWidth()) {
                Text("Download an area")
            }

            HorizontalDivider()
            Title("Map files")
            Note(
                "Import offline map files (.mbtiles, or .sqlite archives made with osmdroid) from a source that " +
                    "permits it. .mbtiles files show with any map provider. Maps opened after importing use them.",
            )
            mapFiles.forEach { file ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(file.name, style = MaterialTheme.typography.bodyLarge)
                        Note(OfflineMaps.formatBytes(file.sizeBytes))
                    }
                    TextButton(onClick = { deleteFile = file }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                }
            }
            OutlinedButton(onClick = { importLauncher.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth()) {
                Text("Import map file")
            }

            HorizontalDivider()
            Title("Browsing cache")
            Note(
                "Tiles viewed before are kept to show maps offline too. The phone may clear them when space runs " +
                    "low; downloaded areas and map files are kept. " +
                    (cacheBytes?.let { "Using ${OfflineMaps.formatBytes(it)}." } ?: ""),
            )
            OutlinedButton(onClick = viewModel::clearCache, enabled = (cacheBytes ?: 0) > 0, modifier = Modifier.fillMaxWidth()) {
                Text("Clear browsing cache")
            }
        }
    }

    deleteArea?.let { area ->
        AlertDialog(
            onDismissRequest = { deleteArea = null },
            title = { Text("Delete ${area.name}?") },
            text = { Text("Its map data is removed from the phone. You can download the area again later.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.delete(area.id)
                    deleteArea = null
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleteArea = null }) { Text("Cancel") } },
        )
    }
    deleteFile?.let { file ->
        AlertDialog(
            onDismissRequest = { deleteFile = null },
            title = { Text("Delete ${file.name}?") },
            text = { Text("The map file is removed from the phone.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteMapFile(file)
                    deleteFile = null
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleteFile = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun AreaCard(area: OfflineAreaEntity, onRefresh: () -> Unit, onCancel: () -> Unit, onDelete: () -> Unit) {
    val downloading = area.status == OfflineAreaEntity.DOWNLOADING
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(area.name, style = MaterialTheme.typography.titleMedium)
            Note("${area.providerName} • detail up to zoom ${area.maxZoom} • ${area.tileCount} tiles")
            when (area.status) {
                OfflineAreaEntity.DOWNLOADING -> {
                    val done = area.downloadedTiles + area.failedTiles
                    LinearProgressIndicator(
                        progress = { if (area.tileCount > 0) done.toFloat() / area.tileCount else 0f },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Note("Downloading $done of ${area.tileCount}…")
                }
                OfflineAreaEntity.COMPLETE -> Note(
                    "Downloaded ${formatDateTime(area.updatedAt)} • ${OfflineMaps.formatBytes(area.sizeBytes)}" +
                        if (area.failedTiles > 0) " • ${area.failedTiles} tiles failed; refresh to retry" else "",
                )
                OfflineAreaEntity.CANCELLED -> Note("Download stopped; refresh to download it again.")
                else -> Text(
                    "Download failed; refresh to try again.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.End) {
            if (downloading) {
                TextButton(onClick = onCancel) { Text("Cancel") }
            } else {
                TextButton(onClick = onRefresh) { Text("Refresh") }
            }
            TextButton(onClick = onDelete) { Text("Delete", color = MaterialTheme.colorScheme.error) }
        }
    }
}

@Composable
private fun Title(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
}

@Composable
private fun Note(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
