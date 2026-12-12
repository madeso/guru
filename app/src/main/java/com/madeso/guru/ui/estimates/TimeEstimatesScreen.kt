package com.madeso.guru.ui.estimates

import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.madeso.guru.data.TimeEstimateRepository
import com.madeso.guru.data.settings.AppSettings
import com.madeso.guru.domain.DisplayIcon
import com.madeso.guru.domain.TimeEstimateProfile
import com.madeso.guru.domain.TimeEstimates
import com.madeso.guru.domain.UnitSystem
import com.madeso.guru.ui.common.BackTopBar
import com.madeso.guru.ui.common.guruViewModelFactory
import com.madeso.guru.ui.icons.vector
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
class TimeEstimatesViewModel(private val repository: TimeEstimateRepository, settings: Flow<AppSettings>) : ViewModel() {
    /** Null until the first database load completes. */
    val profiles: StateFlow<List<TimeEstimateProfile>?> = repository.observeAll()
        .map<List<TimeEstimateProfile>, List<TimeEstimateProfile>?> { it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val settings: StateFlow<AppSettings> =
        settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    fun addExamples() {
        viewModelScope.launch { repository.addAll(TimeEstimates.EXAMPLES) }
    }

    companion object {
        val Factory = guruViewModelFactory { app, _ ->
            TimeEstimatesViewModel(app.container.timeEstimates, app.container.settingsRepository.settings)
        }
    }
}

/** The icon of a profile, or the default clock. */
val TimeEstimateProfile.image get() = (DisplayIcon.fromStored(icon) ?: TimeEstimates.DEFAULT_ICON).vector

/** Lists the time estimation profiles; [onOpen] opens one in the editor, 0 for a new one. */
@Composable
fun TimeEstimatesScreen(
    onBack: () -> Unit,
    onOpen: (id: Long) -> Unit,
    viewModel: TimeEstimatesViewModel = viewModel(factory = TimeEstimatesViewModel.Factory),
) {
    val profiles by viewModel.profiles.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    Scaffold(
        topBar = { BackTopBar("Time estimates", onBack) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { onOpen(0L) },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("Add profile") },
            )
        },
    ) { padding ->
        val list = profiles
        when {
            list == null -> Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            list.isEmpty() -> Column(
                Modifier.padding(padding).fillMaxSize().padding(32.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    "No profiles yet.\nA profile is a speed and the breaks you take, used to estimate how long routes take.",
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(onClick = viewModel::addExamples) { Text("Add walk, hike and ride examples") }
            }
            else -> LazyColumn(
                modifier = Modifier.padding(padding).fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(list, key = { it.id }) { profile ->
                    ProfileRow(profile, settings.units, onClick = { onOpen(profile.id) })
                }
            }
        }
    }
}

@Composable
private fun ProfileRow(profile: TimeEstimateProfile, units: UnitSystem, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Icon(profile.image, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f)) {
                Text(profile.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    TimeEstimates.describe(profile, units),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** How long [distanceMeters] takes with each profile; [onManage] opens the profiles. */
@Composable
fun TimeEstimatesList(distanceMeters: Double, profiles: List<TimeEstimateProfile>, units: UnitSystem, onManage: () -> Unit) {
    if (profiles.isEmpty()) {
        Text(
            "Add a time estimation profile, a speed and the breaks you take, to see how long this route takes.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(onClick = onManage) { Text("Add profile") }
        return
    }
    for (profile in profiles) {
        val estimate = TimeEstimates.estimate(profile, distanceMeters) ?: continue
        Row(
            Modifier.fillMaxWidth().padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(profile.image, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f)) {
                Text(profile.name, style = MaterialTheme.typography.bodyMedium)
                Text(
                    TimeEstimates.breakdown(estimate),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(TimeEstimates.formatTotal(estimate.totalSeconds), style = MaterialTheme.typography.titleMedium)
        }
    }
    TextButton(onClick = onManage) { Text("Edit profiles") }
}
