package com.madeso.guru.ui.health

import android.content.ActivityNotFoundException
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.madeso.guru.domain.HealthDataType
import com.madeso.guru.domain.HealthSync
import com.madeso.guru.domain.HealthDeleteBehavior
import com.madeso.guru.healthconnect.HealthConnectManager
import com.madeso.guru.ui.common.BackTopBar
import com.madeso.guru.ui.common.formatDateTime
import kotlinx.coroutines.launch

@Composable
fun HealthConnectScreen(
    onBack: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSharing: () -> Unit,
    onOpenImport: (allHistory: Boolean) -> Unit,
    onOpenTypeMapping: () -> Unit = {},
    viewModel: HealthConnectViewModel = viewModel(factory = HealthConnectViewModel.Factory),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val granted by viewModel.granted.collectAsStateWithLifecycle()
    val pending by viewModel.pendingExport.collectAsStateWithLifecycle()
    val exportedCount by viewModel.exportedCount.collectAsStateWithLifecycle()
    val importedCount by viewModel.importedCount.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val sourceApps by viewModel.sourceApps.collectAsStateWithLifecycle()
    val hc = settings.healthConnect
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showImport by remember { mutableStateOf(false) }
    var confirmRemoveAll by remember { mutableStateOf(false) }
    var confirmDeleteImported by remember { mutableStateOf(false) }

    // Permissions can be revoked in Health Connect at any time, so re-check whenever we come back.
    LifecycleResumeEffect(Unit) {
        viewModel.refreshPermissions()
        onPauseOrDispose {}
    }

    var onPermissionResult by remember { mutableStateOf<((Set<String>) -> Unit)?>(null) }
    val permissionLauncher = rememberLauncherForActivityResult(
        PermissionController.createRequestPermissionResultContract(),
    ) {
        val callback = onPermissionResult
        onPermissionResult = null
        scope.launch { callback?.invoke(viewModel.refreshPermissionsNow()) }
    }

    fun toast(message: String) = Toast.makeText(context, message, Toast.LENGTH_SHORT).show()

    /** Runs [action] with the permissions granted; [required] must be granted, the rest is optional. */
    fun withPermissions(permissions: Set<String>, required: Set<String> = permissions, action: () -> Unit) {
        if (granted.containsAll(permissions)) {
            action()
            return
        }
        onPermissionResult = { now ->
            if (now.containsAll(required)) action() else toast("Permission not granted in Health Connect")
        }
        permissionLauncher.launch(permissions)
    }

    Scaffold(topBar = { BackTopBar("Health Connect", onBack) }) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (!viewModel.isAvailable) {
                Description("Health Connect is not available on this device.")
                return@Column
            }
            Description(
                "Guru keeps your activities on this device. Choose exactly what, if anything, is shared with " +
                    "Health Connect; you can change this or revoke permissions at any time.",
            )
            TextButton(onClick = onOpenPrivacy, contentPadding = ButtonDefaults.TextButtonContentPadding) {
                Text("How Guru uses health data")
            }
            SwitchRow("Share with Health Connect", null, hc.enabled, onChange = viewModel::setEnabled)

            busy?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium)
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }

            if (hc.enabled) {
                HorizontalDivider()
                SectionTitle("What is shared with Health Connect")
                val grantedTypes = HealthConnectManager.grantedTypes(granted)
                for (type in HealthDataType.entries) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(type.label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        ShareStateLabel(HealthSync.shareState(type, hc.writeTypes, grantedTypes))
                    }
                }
                Description("Water loss is never shared; Health Connect has no matching data type.")
                Button(onClick = onOpenSharing, modifier = Modifier.fillMaxWidth()) { Text("Choose what to share") }
                OutlinedButton(onClick = onOpenTypeMapping, modifier = Modifier.fillMaxWidth()) { Text("Activity type mapping") }
                SwitchRow(
                    "Sync automatically",
                    "Share each activity when it finishes. You can always sync or remove single activities from their detail page.",
                    hc.autoSync,
                    enabled = HealthDataType.SESSION in hc.writeTypes,
                    onChange = viewModel::setAutoSync,
                )

                HorizontalDivider()
                SectionTitle("Read from Health Connect")
                PreferredSourceSetting(
                    selected = hc.preferredSourceApp,
                    apps = sourceApps,
                    onSelect = viewModel::setPreferredSourceApp,
                )
                DuplicateRulesSetting(hc.duplicateRules, viewModel::setDuplicateRules)
                if (hc.duplicateRules.enabled) ExistingMatchSetting(hc.existingMatch, viewModel::setExistingMatch)
                if (hc.skippedApps.isNotEmpty()) {
                    Text("Skipped apps", style = MaterialTheme.typography.bodyLarge)
                    for (pkg in hc.skippedApps.sortedBy { viewModel.appLabel(it).lowercase() }) {
                        AppImportRow(viewModel.appLabel(pkg), null, imported = false) { viewModel.setAppSkipped(pkg, !it) }
                    }
                }
                Description("Choose apps to skip in the import preview.")
                SwitchRow(
                    "Use latest weight",
                    "Replaces the weight in your profile with the newest weight in Health Connect for calorie estimates.",
                    hc.readWeight && granted.containsAll(HealthConnectManager.WEIGHT_PERMISSIONS),
                    onChange = { on ->
                        if (on) {
                            withPermissions(HealthConnectManager.WEIGHT_PERMISSIONS) { viewModel.setReadWeight(true) }
                        } else {
                            viewModel.setReadWeight(false)
                        }
                    },
                )

                HorizontalDivider()
                SectionTitle("When an activity is deleted in Guru")
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    HealthDeleteBehavior.entries.forEachIndexed { index, option ->
                        SegmentedButton(
                            selected = option == hc.deleteBehavior,
                            onClick = { viewModel.setDeleteBehavior(option) },
                            shape = SegmentedButtonDefaults.itemShape(index, HealthDeleteBehavior.entries.size),
                        ) { Text(option.label, maxLines = 1) }
                    }
                }
                Description(
                    when (hc.deleteBehavior) {
                        HealthDeleteBehavior.ASK -> "Choose each time whether the copy in Health Connect is removed too."
                        HealthDeleteBehavior.DELETE -> "The copy in Health Connect is removed together with the activity."
                        HealthDeleteBehavior.KEEP -> "The copy in Health Connect is kept."
                    },
                )

                HorizontalDivider()
                SectionTitle("Past activities")
                Description(
                    if (pending.isEmpty()) {
                        "All activities recorded in Guru are in Health Connect."
                    } else {
                        "${pending.size} activities recorded in Guru are not in Health Connect yet. " +
                            "Activities already exported are updated, never duplicated."
                    },
                )
                Button(
                    onClick = { scope.launch { toast(viewModel.exportPending()) } },
                    enabled = busy == null && pending.isNotEmpty() && HealthDataType.SESSION in hc.writeTypes,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Export to Health Connect") }
                Description(
                    "Importing first shows what will happen: which workouts are added, and which are skipped as " +
                        "already in Guru, from a skipped app or the same workout as another.",
                )
                OutlinedButton(
                    onClick = { showImport = true },
                    enabled = busy == null,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Import from Health Connect") }
            }

            HorizontalDivider()
            SectionTitle("Shared data")
            Description(
                "$exportedCount activities shared" +
                    (hc.lastSyncAt?.let { " • last synced ${formatDateTime(it)}" } ?: ""),
            )
            OutlinedButton(onClick = onOpenHistory, modifier = Modifier.fillMaxWidth()) { Text("Sync history") }
            OutlinedButton(
                onClick = {
                    try {
                        context.startActivity(viewModel.manager.managePermissionsIntent())
                    } catch (_: ActivityNotFoundException) {
                        toast("Health Connect settings are not available")
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Manage permissions in Health Connect") }
            OutlinedButton(
                onClick = { confirmRemoveAll = true },
                enabled = busy == null,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) { Text("Remove all Guru data from Health Connect") }
            if (importedCount > 0) {
                OutlinedButton(
                    onClick = { confirmDeleteImported = true },
                    enabled = busy == null,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text("Delete all $importedCount imported activities") }
            }
        }
    }

    if (showImport) {
        ImportDialog(
            onDismiss = { showImport = false },
            onImport = { allHistory ->
                showImport = false
                val permissions = HealthConnectManager.IMPORT_PERMISSIONS +
                    if (allHistory) setOf(HealthConnectManager.HISTORY_PERMISSION) else emptySet()
                withPermissions(permissions, setOf(HealthConnectManager.IMPORT_REQUIRED)) { onOpenImport(allHistory) }
            },
        )
    }

    if (confirmDeleteImported) {
        AlertDialog(
            onDismissRequest = { confirmDeleteImported = false },
            title = { Text("Delete imported activities?") },
            text = {
                Text(
                    "The $importedCount activities imported from Health Connect are deleted from Guru, with their gear " +
                        "links, weather and plan marks. Health Connect keeps the workouts, so importing again brings them back. " +
                        "Activities recorded in Guru are kept.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDeleteImported = false
                    scope.launch { toast(viewModel.deleteImported()) }
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDeleteImported = false }) { Text("Cancel") } },
        )
    }

    if (confirmRemoveAll) {
        AlertDialog(
            onDismissRequest = { confirmRemoveAll = false },
            title = { Text("Remove from Health Connect?") },
            text = {
                Text(
                    "Everything Guru has written to Health Connect is deleted there. Your activities in Guru are kept.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmRemoveAll = false
                    scope.launch { toast(viewModel.removeAll()) }
                }) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { confirmRemoveAll = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun ImportDialog(onDismiss: () -> Unit, onImport: (allHistory: Boolean) -> Unit) {
    var allHistory by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Import from Health Connect") },
        text = {
            Column {
                Text("Exercise sessions from other apps are added to Guru with their distance, steps, calories, heart rate and route where available.")
                Text(
                    "Health Connect shares another app's route only if you allow Guru to always read exercise routes " +
                        "in Health Connect's permissions for Guru. Otherwise workouts come without a route, and you can " +
                        "get it later with Get route on the activity.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
                for ((value, label) in listOf(false to "Last 30 days", true to "All history (extra permission)")) {
                    Row(
                        Modifier.fillMaxWidth().selectable(allHistory == value, role = Role.RadioButton) { allHistory = value },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = allHistory == value, onClick = null)
                        Text(label, Modifier.padding(start = 12.dp, top = 12.dp, bottom = 12.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onImport(allHistory) }) { Text("Preview") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun SwitchRow(
    title: String,
    description: String?,
    checked: Boolean,
    enabled: Boolean = true,
    isWarning: Boolean = false,
    onChange: (Boolean) -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (description != null) {
                Text(
                    description,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isWarning) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
}

@Composable
private fun Description(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Shown from Health Connect's permission screen and from the Health Connect settings. */
@Composable
fun HealthPrivacyScreen(onBack: () -> Unit) {
    Scaffold(topBar = { BackTopBar("Health data & privacy", onBack) }) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val body = MaterialTheme.typography.bodyMedium
            Text("Guru is local first: activities are stored only on this device unless you choose to share them.", style = body)
            Text("With your permission Guru can:", style = MaterialTheme.typography.titleSmall)
            Text(
                "• Write the data types you turn on (exercise sessions, GPS routes, distance, heart rate, steps and " +
                    "estimated active calories) for activities you record, so other health apps can use them.",
                style = body,
            )
            Text("• Read your latest weight to improve calorie estimates, if you turn it on.", style = body)
            Text(
                "• Read exercise sessions with their distance, steps, calories, heart rate and route when you import them.",
                style = body,
            )
            Text(
                "Health data is never sent anywhere else, used for advertising or shared with third parties. You can " +
                    "remove everything Guru wrote to Health Connect from Settings → Health Connect, and revoke " +
                    "permissions in Health Connect at any time.",
                style = body,
            )
        }
    }
}
