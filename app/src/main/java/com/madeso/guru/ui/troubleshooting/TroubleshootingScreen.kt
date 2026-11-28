package com.madeso.guru.ui.troubleshooting

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.madeso.guru.domain.ErrorReport
import com.madeso.guru.domain.ErrorReports
import com.madeso.guru.ui.common.BackTopBar
import com.madeso.guru.ui.common.plural
import com.madeso.guru.ui.theme.GuruTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.launch
import com.madeso.guru.ui.common.MenuAction

/** Lists recorded errors and exceptions; each one, or all of them, can be exported as JSON. */
@Composable
fun TroubleshootingScreen(
    onBack: () -> Unit,
    viewModel: TroubleshootingViewModel = viewModel(factory = TroubleshootingViewModel.Factory),
) {
    val errors by viewModel.errors.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedId by rememberSaveable { mutableStateOf<Long?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    // The error being exported, or null for all. Saved so it survives the document picker.
    var exportId by rememberSaveable { mutableStateOf<Long?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            val id = exportId
            scope.launch {
                val count = viewModel.export(uri, id)
                val message = if (count == null) "Export failed" else "Exported " + plural(count, "error", "errors")
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            }
        }
    }
    fun export(reports: List<ErrorReport>, id: Long?) {
        exportId = id
        exportLauncher.launch(ErrorReports.fileName(reports, System.currentTimeMillis()))
    }

    Scaffold(
        topBar = {
            val list = errors.orEmpty()
            BackTopBar(
                "Troubleshooting",
                onBack,
                menu = listOf(
                    MenuAction("Export all errors", Icons.Filled.FileDownload, enabled = list.isNotEmpty()) {
                        export(list, null)
                    },
                    MenuAction("Clear all errors", Icons.Filled.DeleteSweep, enabled = list.isNotEmpty(), destructive = true) {
                        confirmClear = true
                    },
                ),
            )
        },
    ) { padding ->
        val list = errors
        when {
            list == null -> Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            list.isEmpty() -> Box(
                Modifier.padding(padding).fillMaxSize().padding(32.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "No errors recorded. Failures such as Health Connect sync problems, GPX import or export " +
                        "errors and crashes are listed here.",
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            else -> LazyColumn(
                modifier = Modifier.padding(padding).fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    Text(
                        plural(list.size, "error", "errors") + " recorded on this device; the newest " +
                            "${ErrorReports.MAX_ENTRIES} are kept. Tap an error for details. Exports are JSON " +
                            "files you can attach to a bug report.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                items(list, key = { it.id }) { report ->
                    ErrorCard(report, onClick = { selectedId = report.id })
                }
            }
        }
    }

    val selected = errors?.firstOrNull { it.id == selectedId }
    if (selected != null) {
        ErrorDetailDialog(
            report = selected,
            onExport = { export(listOf(selected), selected.id) },
            onDelete = {
                viewModel.delete(selected.id)
                selectedId = null
            },
            onDismiss = { selectedId = null },
        )
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear all errors?") },
            text = { Text("Every recorded error is deleted. Export them first if you need them for debugging.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteAll()
                    confirmClear = false
                }) { Text("Clear") }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } },
        )
    }
}

private val timeFormatter: DateTimeFormatter = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM)

private fun formatTime(time: Long): String =
    timeFormatter.format(Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()))

@Composable
private fun ErrorCard(report: ErrorReport, onClick: () -> Unit) {
    ElevatedCard(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    report.source,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    formatTime(report.time),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(report.message, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
            val subtitle = listOfNotNull(report.details, report.exception?.substringAfterLast('.')).joinToString(" · ")
            if (subtitle.isNotEmpty()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun ErrorDetailDialog(report: ErrorReport, onExport: () -> Unit, onDelete: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(report.source) },
        text = {
            SelectionContainer {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(formatTime(report.time), style = MaterialTheme.typography.labelMedium)
                    Text(report.message, style = MaterialTheme.typography.bodyMedium)
                    report.details?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                    report.exception?.let { Text(it, style = MaterialTheme.typography.labelMedium) }
                    report.stackTrace?.let {
                        Box(Modifier.horizontalScroll(rememberScrollState())) {
                            Text(
                                it,
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                softWrap = false,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onExport) { Text("Export") } },
        dismissButton = {
            Row {
                TextButton(onClick = onDelete) { Text("Delete") }
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        },
    )
}

@Preview
@Composable
private fun ErrorCardPreview() {
    GuruTheme {
        ErrorCard(
            ErrorReport(
                id = 1,
                time = 1_700_000_000_000,
                source = "Health Connect export",
                message = "Sharing of exercise sessions is off or not permitted",
                details = "Activity 12",
            ),
            onClick = {},
        )
    }
}
