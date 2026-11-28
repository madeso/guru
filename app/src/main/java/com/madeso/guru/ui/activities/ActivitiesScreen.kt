package com.madeso.guru.ui.activities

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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.madeso.guru.data.db.ActivityEntity
import com.madeso.guru.domain.Formatters
import com.madeso.guru.domain.UnitSystem
import com.madeso.guru.ui.common.ImportActivitiesDialog
import com.madeso.guru.ui.common.ImportEventEffect
import com.madeso.guru.ui.common.MenuAction
import com.madeso.guru.ui.common.rememberImportGpxAction
import com.madeso.guru.ui.common.TitleTopBar
import com.madeso.guru.ui.common.Stat
import com.madeso.guru.ui.common.StatRow
import com.madeso.guru.ui.common.formatDateTime
import com.madeso.guru.ui.common.icon

@Composable
fun ActivitiesScreen(
    onOpenActivity: (Long) -> Unit,
    onOpenStats: () -> Unit,
    viewModel: ActivitiesViewModel = viewModel(factory = ActivitiesViewModel.Factory),
) {
    val activities by viewModel.activities.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val pendingImport by viewModel.pendingImport.collectAsStateWithLifecycle()
    val importEvent by viewModel.importEvent.collectAsStateWithLifecycle()
    ImportEventEffect(importEvent, onOpen = onOpenActivity, onHandled = viewModel::importEventHandled)
    pendingImport?.let { document ->
        ImportActivitiesDialog(
            document = document,
            onDismiss = viewModel::cancelImport,
            onImport = viewModel::importActivities,
            onImportAsRoutes = viewModel::importAsRoutes,
        )
    }
    val importGpx = rememberImportGpxAction(viewModel::readGpx)
    Scaffold(topBar = {
        TitleTopBar("Activities", menu = listOf(MenuAction("Stats", Icons.Filled.BarChart, onClick = onOpenStats), importGpx))
    }) { padding ->
        val list = activities
        when {
            list == null -> Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            list.isEmpty() -> Box(Modifier.padding(padding).fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Text(
                    "No activities yet.\nStart one from the Track screen, or import a GPX file.",
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            else -> LazyColumn(
                modifier = Modifier.padding(padding).fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item { TotalsCard(list, settings.units) }
                items(list, key = { it.id }) { activity ->
                    ActivityRow(activity, settings.units, onClick = { onOpenActivity(activity.id) })
                }
            }
        }
    }
}

@Composable
private fun TotalsCard(activities: List<ActivityEntity>, units: UnitSystem) {
    ElevatedCard(Modifier.fillMaxWidth()) {
        StatRow(
            listOf(
                Stat("Activities", activities.size.toString()),
                Stat("Distance", Formatters.distance(activities.sumOf { it.distanceMeters }, units)),
                Stat("Time", Formatters.duration(activities.sumOf { it.durationMs })),
            ),
            Modifier.padding(vertical = 12.dp),
        )
    }
}

@Composable
private fun ActivityRow(activity: ActivityEntity, units: UnitSystem, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(activity.type.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.size(16.dp))
            Column(Modifier.weight(1f)) {
                Text(activity.type.label, style = MaterialTheme.typography.titleMedium)
                Text(
                    formatDateTime(activity.startTime),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(Formatters.distance(activity.distanceMeters, units), style = MaterialTheme.typography.titleMedium)
                Text(
                    Formatters.duration(activity.durationMs),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
