package com.madeso.guru.ui.transfer

import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.madeso.guru.data.toRoutePoint
import com.madeso.guru.domain.ActivityImportPlan
import com.madeso.guru.domain.ActivityTransfer
import com.madeso.guru.domain.GearKind
import com.madeso.guru.data.settings.MapStyle
import com.madeso.guru.domain.RoutePoint
import com.madeso.guru.domain.TransferPart
import com.madeso.guru.domain.UnitSystem
import com.madeso.guru.ui.common.BackTopBar
import com.madeso.guru.ui.common.formatDateTime
import com.madeso.guru.ui.map.RouteMap
import com.madeso.guru.ui.theme.GuruTheme
import kotlinx.coroutines.launch

/** Opens a Guru activity file or pasted text, previews what will be imported, and imports it. */
@Composable
fun ActivityImportScreen(
    onBack: () -> Unit,
    onImported: (Long) -> Unit,
    viewModel: ActivityImportViewModel = viewModel(factory = ActivityImportViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val openLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.openFile(uri)
    }
    val openFile = { openLauncher.launch(arrayOf(ActivityTransfer.MIME_TYPE, "text/plain", "application/octet-stream")) }
    val paste = {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        viewModel.paste(clipboard.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString())
    }
    Scaffold(topBar = { BackTopBar("Import activity", onBack) }) { padding ->
        when (val current = state) {
            ImportState.Empty -> ChooseSource(null, openFile, paste, Modifier.padding(padding))
            is ImportState.Failed -> ChooseSource(current.message, openFile, paste, Modifier.padding(padding))
            ImportState.Reading -> Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            is ImportState.Preview -> ImportPreviewContent(
                preview = current,
                units = settings.units,
                mapStyle = settings.mapStyle,
                busy = busy,
                onIncluded = viewModel::setIncluded,
                onCancel = viewModel::clear,
                onImport = {
                    scope.launch {
                        viewModel.import().fold(
                            onSuccess = { id ->
                                Toast.makeText(context, "Imported the activity", Toast.LENGTH_SHORT).show()
                                onImported(id)
                            },
                            onFailure = { Toast.makeText(context, "Import failed: ${it.message}", Toast.LENGTH_LONG).show() },
                        )
                    }
                },
                modifier = Modifier.padding(padding),
            )
        }
    }
}

@Composable
private fun ChooseSource(error: String?, onOpenFile: () -> Unit, onPaste: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            "Import an activity exported from Guru, from a file or from copied text. You'll see what it holds before anything is stored.",
            style = MaterialTheme.typography.bodyMedium,
        )
        if (error != null) ErrorCard(error)
        Button(onClick = onOpenFile, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.FileOpen, contentDescription = null, Modifier.padding(end = 8.dp))
            Text("Open file")
        }
        OutlinedButton(onClick = onPaste, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.ContentPaste, contentDescription = null, Modifier.padding(end = 8.dp))
            Text("Paste from clipboard")
        }
    }
}

@Composable
private fun ErrorCard(message: String) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer)
            Text(message, color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun ImportPreviewContent(
    preview: ImportState.Preview,
    units: UnitSystem,
    mapStyle: MapStyle,
    busy: Boolean,
    onIncluded: (TransferPart, Boolean) -> Unit,
    onCancel: () -> Unit,
    onImport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pkg = preview.pkg
    var acceptDuplicate by remember(preview.pkg) { mutableStateOf(false) }
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TransferSummaryCard(pkg, units)
        if (pkg.exportedAt > 0) {
            Text("Exported ${formatDateTime(pkg.exportedAt)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        preview.warnings.forEach { ErrorCard(it) }
        val points: List<RoutePoint> = if (TransferPart.GPS_POINTS in preview.included) {
            pkg.points.map { RoutePoint(it.latitude, it.longitude, it.segment) }
        } else {
            emptyList()
        }
        val routeLine = if (TransferPart.ROUTE in preview.included) pkg.route?.line.orEmpty() else emptyList()
        if (points.isNotEmpty() || routeLine.isNotEmpty()) {
            RouteMap(
                points = points,
                style = mapStyle,
                followLatest = false,
                modifier = Modifier.fillMaxWidth().height(240.dp),
                plannedRoute = routeLine,
                interactive = false,
            )
        }
        Text("Import", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        Column {
            TransferPart.entries.forEach { part ->
                TransferPartRow(
                    part,
                    pkg,
                    checked = part !in preview.excluded,
                    onCheckedChange = { onIncluded(part, it) },
                    detail = importDetail(part, preview),
                )
            }
        }
        Text(
            "Imported as a new activity. The stored summary is kept as it is, even when parts are left out.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (preview.plan.duplicate) {
            ErrorCard("You already have an activity starting at ${formatDateTime(pkg.activity.startTime)}. It may have been imported before.")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = acceptDuplicate, onCheckedChange = { acceptDuplicate = it })
                Text("Import it anyway")
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End)) {
            TextButton(onClick = onCancel, enabled = !busy) { Text("Choose another") }
            Button(onClick = onImport, enabled = !busy && (!preview.plan.duplicate || acceptDuplicate)) {
                if (busy) CircularProgressIndicator(Modifier.height(18.dp).padding(end = 8.dp), strokeWidth = 2.dp)
                Text("Import")
            }
        }
    }
}

/** What importing [part] does: counts, and for gear and route whether existing items are reused. */
private fun importDetail(part: TransferPart, preview: ImportState.Preview): String? {
    val pkg = preview.pkg
    if (!pkg.has(part)) return null
    return when (part) {
        TransferPart.GEAR -> preview.plan.gear.joinToString("\n") { match ->
            val kind = GearKind.entries.firstOrNull { it.name == match.gear.kind }?.label ?: match.gear.kind
            "${match.gear.name} ($kind): " + if (match.existingId != null) "uses your existing gear" else "will be added"
        }
        TransferPart.ROUTE -> {
            val name = pkg.route?.name.orEmpty().ifEmpty { "Unnamed route" }
            if (preview.plan.existingRouteId != null) "$name: links to your saved route" else "$name: will be saved as a new route"
        }
        else -> null
    }
}

@Preview(showBackground = true)
@Composable
private fun ImportPreviewContentPreview() {
    GuruTheme {
        ImportPreviewContent(
            preview = ImportState.Preview(SamplePackage, emptyList(), ActivityImportPlan(emptyList(), null, duplicate = true)),
            units = UnitSystem.METRIC,
            mapStyle = MapStyle.SIMPLE,
            busy = false,
            onIncluded = { _, _ -> },
            onCancel = {},
            onImport = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun ChooseSourcePreview() {
    GuruTheme { ChooseSource("This isn't a Guru activity file", {}, {}) }
}
