package com.madeso.guru.ui.sync

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.madeso.guru.domain.SyncAction
import com.madeso.guru.domain.SyncHistory
import com.madeso.guru.domain.SyncOperation
import com.madeso.guru.domain.SyncStatus
import com.madeso.guru.domain.SyncTrigger
import com.madeso.guru.ui.common.BackTopBar
import com.madeso.guru.ui.common.formatDateTime
import com.madeso.guru.ui.theme.GuruTheme
import kotlinx.coroutines.launch

/** Health Connect sync runs, newest first. */
@Composable
fun SyncHistoryScreen(
    onBack: () -> Unit,
    onOpenRun: (Long) -> Unit,
    viewModel: SyncHistoryViewModel = viewModel(factory = SyncHistoryViewModel.Factory),
) {
    val runs by viewModel.runs.collectAsStateWithLifecycle()
    Scaffold(topBar = { BackTopBar("Sync history", onBack) }) { padding ->
        val list = runs
        when {
            list == null -> Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            list.isEmpty() -> Box(
                Modifier.padding(padding).fillMaxSize().padding(32.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "No syncs yet. Exports, imports and removals in Health Connect are listed here.",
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
                        "The newest ${SyncHistory.MAX_RUNS} syncs are kept. Tap one for details or to revert it.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                items(list, key = { it.id }) { run -> SyncRunCard(run, onClick = { onOpenRun(run.id) }) }
            }
        }
    }
}

@Composable
private fun SyncRunCard(run: SyncRunUi, onClick: () -> Unit) {
    ElevatedCard(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatusIcon(run.status)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(run.operation.label, style = MaterialTheme.typography.titleSmall)
                Text(
                    "${formatDateTime(run.startedAt)} • ${run.trigger.label}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(run.summary, style = MaterialTheme.typography.bodyMedium)
                run.error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                if (run.revertedBy != null) {
                    Text(
                        "Reverted",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusIcon(status: SyncStatus) {
    val (icon, color) = when (status) {
        SyncStatus.SUCCESS -> Icons.Filled.CheckCircle to MaterialTheme.colorScheme.primary
        SyncStatus.WARNINGS -> Icons.Filled.Warning to MaterialTheme.colorScheme.tertiary
        SyncStatus.PARTIAL -> Icons.Filled.Warning to MaterialTheme.colorScheme.tertiary
        SyncStatus.FAILED -> Icons.Filled.Error to MaterialTheme.colorScheme.error
        SyncStatus.NOTHING -> Icons.Filled.RemoveCircleOutline to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Icon(icon, contentDescription = status.label, tint = color, modifier = Modifier.size(24.dp))
}

/** Details of one sync run: when, what it did per activity, errors, and revert. */
@Composable
fun SyncRunScreen(
    onBack: () -> Unit,
    onOpenRun: (Long) -> Unit,
    onOpenErrorLog: () -> Unit,
    viewModel: SyncRunViewModel = viewModel(factory = SyncRunViewModel.Factory),
) {
    val state by viewModel.run.collectAsStateWithLifecycle()
    val reverting by viewModel.reverting.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var confirmRevert by remember { mutableStateOf(false) }

    Scaffold(topBar = { BackTopBar("Sync", onBack) }) { padding ->
        when (val s = state) {
            SyncRunViewModel.RunState.Loading -> Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            SyncRunViewModel.RunState.Missing -> Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("This sync is no longer in the history.")
            }
            is SyncRunViewModel.RunState.Loaded -> RunDetails(
                run = s.run,
                reverting = reverting,
                onRevert = { confirmRevert = true },
                onOpenRun = onOpenRun,
                onOpenErrorLog = onOpenErrorLog,
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = padding.calculateTopPadding() + 16.dp,
                    bottom = padding.calculateBottomPadding() + 16.dp,
                ),
            )
        }
    }

    val loaded = (state as? SyncRunViewModel.RunState.Loaded)?.run
    if (confirmRevert && loaded != null) {
        AlertDialog(
            onDismissRequest = { confirmRevert = false },
            title = { Text("Revert this sync?") },
            text = { Text(SyncHistory.revertDescription(loaded.operation)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmRevert = false
                    scope.launch { Toast.makeText(context, viewModel.revert(), Toast.LENGTH_SHORT).show() }
                }) { Text("Revert") }
            },
            dismissButton = { TextButton(onClick = { confirmRevert = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun RunDetails(
    run: SyncRunUi,
    reverting: Boolean,
    onRevert: () -> Unit,
    onOpenRun: (Long) -> Unit,
    onOpenErrorLog: () -> Unit,
    contentPadding: PaddingValues,
) {
    LazyColumn(contentPadding = contentPadding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusIcon(run.status)
                    Text(run.operation.label, style = MaterialTheme.typography.titleMedium)
                }
                Detail("Status", run.status.label)
                Detail("Started", formatDateTime(run.startedAt))
                Detail("Took", formatDuration(run.finishedAt - run.startedAt))
                Detail("Trigger", run.trigger.label)
                Detail("Result", run.summary)
                run.error?.let { Detail("Error", it, MaterialTheme.colorScheme.error) }
            }
        }
        run.revertOf?.let { original ->
            item {
                TextButton(onClick = { onOpenRun(original) }) { Text("Open the sync this reverted") }
            }
        }
        item {
            when {
                run.revertedBy != null -> TextButton(onClick = { onOpenRun(run.revertedBy) }) { Text("Reverted, open the revert") }
                run.canRevert -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Button(onClick = onRevert, enabled = !reverting, modifier = Modifier.fillMaxWidth()) {
                        Text(if (reverting) "Reverting…" else "Revert")
                    }
                    Text(
                        SyncHistory.revertDescription(run.operation),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                else -> Text(
                    if (run.operation == SyncOperation.UNDO_IMPORT || run.operation == SyncOperation.UNLINK) {
                        SyncHistory.revertDescription(run.operation)
                    } else {
                        "Nothing in this sync can be reverted."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (run.status == SyncStatus.FAILED || run.status == SyncStatus.PARTIAL) {
            item {
                OutlinedButton(onClick = onOpenErrorLog, modifier = Modifier.fillMaxWidth()) { Text("Open error log") }
            }
        }
        if (run.items.isNotEmpty()) {
            item {
                HorizontalDivider()
                Text(
                    "Activities",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            items(run.items) { item -> ItemRow(item) }
        }
    }
}

@Composable
private fun Detail(label: String, value: String, color: Color = Color.Unspecified) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.3f),
        )
        Text(value, style = MaterialTheme.typography.bodyMedium, color = color, modifier = Modifier.weight(0.7f))
    }
}

@Composable
private fun ItemRow(item: SyncItemUi) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        val title = listOfNotNull(
            item.activityType?.label ?: "Activity",
            item.activityStart?.let { formatDateTime(it) },
        ).joinToString(" • ")
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Text(
            item.action.label,
            style = MaterialTheme.typography.labelMedium,
            color = if (item.action.failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
        )
        if (item.types.isNotEmpty()) {
            Text(
                item.types.joinToString(", ") { it.label },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        item.warning?.let {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Warning, contentDescription = "Warning", tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(14.dp))
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.padding(start = 4.dp),
                )
            }
        }
        item.message?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = if (item.action.failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun formatDuration(ms: Long): String = when {
    ms < 1_000 -> "$ms ms"
    ms < 60_000 -> "%.1f s".format(ms / 1000.0)
    else -> "${ms / 60_000} min ${(ms / 1000) % 60} s"
}

@Preview
@Composable
private fun SyncRunCardPreview() {
    GuruTheme {
        SyncRunCard(
            SyncRunUi(
                id = 1,
                operation = SyncOperation.EXPORT,
                trigger = SyncTrigger.MANUAL,
                startedAt = 1_700_000_000_000,
                finishedAt = 1_700_000_002_000,
                status = SyncStatus.PARTIAL,
                summary = SyncHistory.summary(listOf(SyncAction.EXPORTED, SyncAction.EXPORTED, SyncAction.FAILED)),
                error = null,
                revertOf = null,
                revertedBy = null,
                canRevert = true,
                items = emptyList(),
            ),
            onClick = {},
        )
    }
}
