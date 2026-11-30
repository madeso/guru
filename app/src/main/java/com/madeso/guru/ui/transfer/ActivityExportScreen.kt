package com.madeso.guru.ui.transfer

import android.content.ClipData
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.madeso.guru.domain.ActivityPackage
import com.madeso.guru.domain.ActivityTransfer
import com.madeso.guru.domain.TransferPart
import com.madeso.guru.domain.UnitSystem
import com.madeso.guru.ui.common.BackTopBar
import com.madeso.guru.ui.theme.GuruTheme
import kotlinx.coroutines.launch

/** Chooses what of an activity to export, then copies it to the clipboard or saves it as a file. */
@Composable
fun ActivityExportScreen(onBack: () -> Unit, viewModel: ActivityExportViewModel = viewModel(factory = ActivityExportViewModel.Factory)) {
    val source by viewModel.source.collectAsStateWithLifecycle()
    val excluded by viewModel.excluded.collectAsStateWithLifecycle()
    val output by viewModel.output.collectAsStateWithLifecycle()
    val units by viewModel.units.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ActivityTransfer.MIME_TYPE)) { uri ->
        val text = output?.text
        if (uri != null && text != null) {
            scope.launch {
                val error = viewModel.save(uri, text)
                Toast.makeText(context, error?.let { "Export failed: $it" } ?: "Saved the activity", Toast.LENGTH_SHORT).show()
            }
        }
    }
    Scaffold(topBar = { BackTopBar("Export activity", onBack) }) { padding ->
        val pkg = source.pkg
        when {
            source.loading -> Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            pkg == null -> Box(Modifier.padding(padding).fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Text("This activity can't be exported. It may have been deleted, or it is still being tracked.")
            }
            else -> ExportContent(
                pkg = pkg,
                units = units,
                excluded = excluded,
                sizeBytes = output?.sizeBytes,
                onIncluded = viewModel::setIncluded,
                onCopy = {
                    val text = output?.text ?: return@ExportContent
                    try {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("Guru activity", text))
                        Toast.makeText(context, "Copied the activity", Toast.LENGTH_SHORT).show()
                    } catch (e: Exception) {
                        viewModel.reportClipboardFailure(e)
                        Toast.makeText(context, "Too large for the clipboard; save it as a file instead", Toast.LENGTH_LONG).show()
                    }
                },
                onSave = { saveLauncher.launch(viewModel.fileName()) },
                modifier = Modifier.padding(padding),
            )
        }
    }
}

@Composable
private fun ExportContent(
    pkg: ActivityPackage,
    units: UnitSystem,
    excluded: Set<TransferPart>,
    sizeBytes: Int?,
    onIncluded: (TransferPart, Boolean) -> Unit,
    onCopy: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TransferSummaryCard(pkg, units)
        Text("Include", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        Text(
            "The summary (type, times, distance, heart rate, steps, calories) is always included. " +
                "Health Connect links and training plan marks stay on this device.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column {
            TransferPart.entries.forEach { part ->
                TransferPartRow(part, pkg, checked = part !in excluded, onCheckedChange = { onIncluded(part, it) })
            }
        }
        val tooLarge = sizeBytes != null && sizeBytes > ActivityExportViewModel.CLIPBOARD_LIMIT_BYTES
        Text(
            buildString {
                append("Size: ").append(sizeBytes?.let(::formatSize) ?: "…")
                if (tooLarge) append(". That may be too large for the clipboard; leave out GPS points or save a file.")
            },
            style = MaterialTheme.typography.bodyMedium,
            color = if (tooLarge) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = onCopy, enabled = sizeBytes != null, modifier = Modifier.weight(1f)) {
                Icon(Icons.Filled.ContentCopy, contentDescription = null, Modifier.padding(end = 8.dp))
                Text("Copy")
            }
            Button(onClick = onSave, enabled = sizeBytes != null, modifier = Modifier.weight(1f)) {
                Icon(Icons.Filled.Save, contentDescription = null, Modifier.padding(end = 8.dp))
                Text("Save to file")
            }
        }
        Text(
            "Open the file or the copied text with Import activity on the Activities screen, on this or another phone.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun ExportContentPreview() {
    GuruTheme {
        ExportContent(SamplePackage, UnitSystem.METRIC, emptySet(), 12_345, { _, _ -> }, {}, {})
    }
}
