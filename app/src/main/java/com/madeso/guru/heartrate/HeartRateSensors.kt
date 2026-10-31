package com.madeso.guru.heartrate

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.ParcelUuid
import androidx.core.content.ContextCompat
import com.madeso.guru.domain.HeartRate
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.util.UUID

data class FoundSensor(val address: String, val name: String, val rssi: Int)

sealed interface SensorEvent {
    data object Connecting : SensorEvent
    data object Connected : SensorEvent
    data class Measurement(val bpm: Int) : SensorEvent
}

val BluetoothPermissions = arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)

fun Context.hasBluetoothConnectPermission(): Boolean =
    ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

fun Context.hasBluetoothPermissions(): Boolean = BluetoothPermissions.all {
    ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
}

/** Scans for and connects to standard Bluetooth LE heart rate sensors (Heart Rate Profile). */
@SuppressLint("MissingPermission") // Permissions are checked before every Bluetooth call below.
class HeartRateSensors(private val context: Context) {
    private val adapter: BluetoothAdapter? = context.getSystemService(BluetoothManager::class.java)?.adapter

    val isSupported: Boolean
        get() = adapter != null && context.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)

    val isEnabled: Boolean get() = adapter?.isEnabled == true

    /** Emits all heart rate sensors found so far, until the flow is cancelled. */
    fun scan(): Flow<List<FoundSensor>> = callbackFlow {
        val scanner = adapter?.takeIf { it.isEnabled }?.bluetoothLeScanner
        if (scanner == null || !context.hasBluetoothPermissions()) {
            close(IllegalStateException("Bluetooth is unavailable"))
            return@callbackFlow
        }
        val found = linkedMapOf<String, FoundSensor>()
        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val device = result.device
                val name = result.scanRecord?.deviceName ?: device.name ?: device.address
                found[device.address] = FoundSensor(device.address, name, result.rssi)
                trySend(found.values.toList())
            }

            override fun onScanFailed(errorCode: Int) {
                close(IllegalStateException("Bluetooth scan failed ($errorCode)"))
            }
        }
        val filter = ScanFilter.Builder().setServiceUuid(ParcelUuid(HEART_RATE_SERVICE)).build()
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
        scanner.startScan(listOf(filter), settings, callback)
        awaitClose { runCatching { scanner.stopScan(callback) } }
    }

    /**
     * Connects to the sensor and streams heart rate measurements until the flow is cancelled.
     * Dropped connections are re-established automatically when the sensor comes back in range.
     */
    fun connect(address: String): Flow<SensorEvent> = callbackFlow {
        val adapter = adapter
        if (adapter == null || !context.hasBluetoothConnectPermission() || !BluetoothAdapter.checkBluetoothAddress(address)) {
            close(IllegalStateException("Cannot connect to heart rate sensor"))
            return@callbackFlow
        }
        trySend(SensorEvent.Connecting)
        val callback = object : BluetoothGattCallback() {
            override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                when (newState) {
                    BluetoothProfile.STATE_CONNECTED -> {
                        trySend(SensorEvent.Connected)
                        gatt.discoverServices()
                    }
                    BluetoothProfile.STATE_DISCONNECTED -> {
                        trySend(SensorEvent.Connecting)
                        // Waits in the background until the sensor is reachable again.
                        gatt.connect()
                    }
                }
            }

            override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                val characteristic = gatt.getService(HEART_RATE_SERVICE)
                    ?.getCharacteristic(HEART_RATE_MEASUREMENT) ?: return
                gatt.setCharacteristicNotification(characteristic, true)
                characteristic.getDescriptor(CLIENT_CONFIG)?.let {
                    gatt.writeDescriptor(it, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
                }
            }

            override fun onCharacteristicChanged(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                value: ByteArray,
            ) {
                if (characteristic.uuid != HEART_RATE_MEASUREMENT) return
                HeartRate.parseMeasurement(value)?.let { trySend(SensorEvent.Measurement(it)) }
            }
        }
        // The BluetoothGattConnectionSettings replacement requires API 37; minSdk is 36.
        @Suppress("DEPRECATION")
        val gatt = adapter.getRemoteDevice(address)
            .connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
        awaitClose {
            gatt?.disconnect()
            gatt?.close()
        }
    }

    private companion object {
        val HEART_RATE_SERVICE: UUID = UUID.fromString("0000180d-0000-1000-8000-00805f9b34fb")
        val HEART_RATE_MEASUREMENT: UUID = UUID.fromString("00002a37-0000-1000-8000-00805f9b34fb")
        val CLIENT_CONFIG: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    }
}
