package com.madeso.guru.ui.health

import android.content.ActivityNotFoundException
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.madeso.guru.domain.HealthDataType
import com.madeso.guru.domain.HealthSync
import com.madeso.guru.domain.ShareState
import com.madeso.guru.healthconnect.HealthConnectManager
import com.madeso.guru.ui.common.BackTopBar
import kotlinx.coroutines.launch

/**
 * Choose which data types Guru writes to Health Connect. The choice is applied with the button at the
 * bottom, which asks Health Connect for any permission still missing and then shows what is shared.
 */
@Composable
fun HealthSharingScreen(
    onBack: () -> Unit,
    viewModel: HealthConnectViewModel = viewModel(factory = HealthConnectViewModel.Factory),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val granted by viewModel.granted.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val grantedTypes = HealthConnectManager.grantedTypes(granted)
    val stored = settings.healthConnect.writeTypes

    // The draft starts from the stored choice once settings have loaded.
    var draftNames by rememberSaveable { mutableStateOf<List<String>?>(null) }
    LaunchedEffect(Unit) {
        viewModel.refreshPermissionsNow()
        if (draftNames == null) draftNames = viewModel.storedWriteTypes().map { it.name }
    }
    val draft = draftNames.orEmpty().mapNotNull { name -> HealthDataType.entries.firstOrNull { it.name == name } }.toSet()

    val needed = draft.flatMap { HealthConnectManager.writePermissions(it) }.toSet()
    val missing = needed - granted
    // Types the user chose but Health Connect didn't allow after the last request.
    var refused by remember { mutableStateOf<Set<HealthDataType>>(emptySet()) }

    val permissionLauncher = rememberLauncherForActivityResult(
        PermissionController.createRequestPermissionResultContract(),
    ) {
        scope.launch {
            val now = HealthConnectManager.grantedTypes(viewModel.refreshPermissionsNow())
            refused = draft - now
            if (refused.isEmpty()) {
                Toast.makeText(context, "Sharing updated", Toast.LENGTH_SHORT).show()
                onBack()
            }
        }
    }

    fun apply() {
        scope.launch {
            viewModel.setWriteTypes(draft)
            if (missing.isEmpty()) {
                Toast.makeText(context, if (draft.isEmpty()) "Nothing is shared" else "Sharing updated", Toast.LENGTH_SHORT).show()
                onBack()
            } else {
                permissionLauncher.launch(missing)
            }
        }
    }

    Scaffold(
        topBar = { BackTopBar("Choose what to share", onBack) },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp)) {
                    Button(onClick = ::apply, enabled = draftNames != null, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                        Text(if (missing.isEmpty()) "Save" else "Request access in Health Connect")
                    }
                }
            }
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "Pick what Guru may write to Health Connect. Nothing is shared until you request access and allow " +
                    "it in Health Connect. Everything is part of an exercise session, so sessions are always included.",
                style = MaterialTheme.typography.bodyMedium,
            )
            for (type in HealthDataType.entries) {
                val now = HealthSync.shareState(type, stored, grantedTypes)
                TypeRow(
                    type = type,
                    checked = type in draft,
                    current = now,
                    onCheckedChange = { on ->
                        refused = emptySet()
                        draftNames = HealthSync.toggle(draft, type, on).map { it.name }
                    },
                )
            }
            HorizontalDivider()
            ElevatedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("With this choice", style = MaterialTheme.typography.titleSmall)
                    val shared = HealthDataType.entries.filter { it in draft }
                    val notShared = HealthDataType.entries.filter { it !in draft }
                    SummaryLine("Shared", shared.joinToString { it.label }.ifEmpty { "Nothing" })
                    SummaryLine(
                        "Not shared",
                        (notShared.map { it.label } + "Water loss (Health Connect has no such type)").joinToString(),
                    )
                    if (missing.isNotEmpty()) {
                        Text(
                            "Health Connect will ask you to allow: " +
                                draft.filter { HealthConnectManager.writePermissions(it).any { p -> p in missing } }.joinToString { it.label },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (refused.isNotEmpty()) {
                Text(
                    "Not allowed in Health Connect, so not shared: ${refused.joinToString { it.label }}. You can allow " +
                        "them in Health Connect's permissions for Guru.",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedButton(
                    onClick = {
                        try {
                            context.startActivity(viewModel.manager.managePermissionsIntent())
                        } catch (_: ActivityNotFoundException) {
                            Toast.makeText(context, "Health Connect settings are not available", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Open Health Connect permissions") }
            }
            Text(
                "Turning a type off stops Guru from writing it. What was already shared stays in Health Connect, and " +
                    "the permission stays granted until you remove it in Health Connect.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun TypeRow(type: HealthDataType, checked: Boolean, current: ShareState, onCheckedChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(checked, role = Role.Checkbox, onValueChange = onCheckedChange),
        verticalAlignment = Alignment.Top,
    ) {
        Checkbox(checked = checked, onCheckedChange = null)
        Column(Modifier.padding(start = 12.dp).weight(1f)) {
            Text(type.label + if (type.estimated) " (estimate)" else "", style = MaterialTheme.typography.bodyLarge)
            Text(type.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            ShareStateLabel(current, prefix = "Now: ")
        }
    }
}

/** Icon and text saying whether a type reaches Health Connect. */
@Composable
fun ShareStateLabel(state: ShareState, prefix: String = "") {
    val (icon, color) = when (state) {
        ShareState.SHARED -> Icons.Filled.CheckCircle to MaterialTheme.colorScheme.primary
        ShareState.OFF -> Icons.Filled.RemoveCircleOutline to MaterialTheme.colorScheme.onSurfaceVariant
        ShareState.NOT_ALLOWED, ShareState.NEEDS_SESSIONS -> Icons.Filled.Warning to MaterialTheme.colorScheme.error
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(14.dp))
        Text(prefix + state.label, style = MaterialTheme.typography.labelSmall, color = color, modifier = Modifier.padding(start = 4.dp))
    }
}

@Composable
private fun SummaryLine(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}
