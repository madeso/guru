package com.madeso.guru.ui.settings

import android.bluetooth.BluetoothAdapter
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.madeso.guru.data.settings.HeartRateSensor
import com.madeso.guru.heartrate.FoundSensor
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch

/** Scans for Bluetooth heart rate sensors and lets the user pick one. */
@Composable
fun HeartRateScanDialog(
    isBluetoothEnabled: () -> Boolean,
    scan: () -> Flow<List<FoundSensor>>,
    onSelect: (HeartRateSensor) -> Unit,
    onDismiss: () -> Unit,
) {
    var attempt by remember { mutableIntStateOf(0) }
    var enabled by remember { mutableStateOf(isBluetoothEnabled()) }
    var results by remember { mutableStateOf(emptyList<FoundSensor>()) }
    var error by remember { mutableStateOf<String?>(null) }
    val enableLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        enabled = isBluetoothEnabled()
        attempt++
    }

    LaunchedEffect(attempt, enabled) {
        if (!enabled) return@LaunchedEffect
        error = null
        scan().catch { error = it.message ?: "Scan failed" }.collect { results = it }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Heart rate sensors") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when {
                    !enabled -> Text("Bluetooth is turned off.")
                    error != null -> Text(error.orEmpty(), color = MaterialTheme.colorScheme.error)
                    else -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text(
                                "Searching… Make sure the sensor is worn or awake.",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(start = 12.dp),
                            )
                        }
                        Text(
                            "Using a Fitbit Air or another watch? Start sharing first: in the Google Health app, open " +
                                "Connections, pick the device and tap Share heart rate. Keep it sharing while you track.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        LazyColumn(Modifier.heightIn(max = 320.dp)) {
                            items(results, key = { it.address }) { sensor ->
                                Column(
                                    Modifier
                                        .fillMaxWidth()
                                        .clickable { onSelect(HeartRateSensor(sensor.address, sensor.name)) }
                                        .padding(vertical = 12.dp),
                                ) {
                                    Text(sensor.name, style = MaterialTheme.typography.bodyLarge)
                                    Text(
                                        "${sensor.address} • ${sensor.rssi} dBm",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            when {
                !enabled -> TextButton(onClick = {
                    enableLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                }) { Text("Turn on") }
                error != null -> TextButton(onClick = { attempt++ }) { Text("Retry") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
