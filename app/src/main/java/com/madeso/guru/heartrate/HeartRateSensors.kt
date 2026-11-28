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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.util.UUID
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive

data class FoundSensor(val address: String, val name: String, val rssi: Int)

sealed interface SensorEvent {
    data object Connecting : SensorEvent
    data object Connected : SensorEvent
    data class Measurement(val bpm: Int) : SensorEvent

    /** The paired sensor was found under a new address, which should replace the stored one. */
    data class AddressChanged(val address: String) : SensorEvent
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
     * Connects to the sensor paired as [address] / [name] and streams heart rate measurements until the flow
     * is cancelled. Each attempt first scans for the sensor (when the scan permission is granted), matching
     * the name too, because watches that share heart rate change their address; then it connects to the
     * device that was found. A dropped connection starts over, so the sensor is picked up again when it
     * comes back in range or starts sharing again.
     */
    fun connect(address: String, name: String): Flow<SensorEvent> = channelFlow {
        val adapter = adapter
        if (adapter == null || !context.hasBluetoothConnectPermission() || !BluetoothAdapter.checkBluetoothAddress(address)) {
            close(IllegalStateException("Cannot connect to heart rate sensor"))
            return@channelFlow
        }
        var current = address
        while (isActive) {
            send(SensorEvent.Connecting)
            val device = if (context.hasBluetoothPermissions() && adapter.isEnabled) {
                findSensor(current, name)
            } else {
                adapter.getRemoteDevice(current)
            }
            if (!device.address.equals(current, ignoreCase = true)) {
                current = device.address
                send(SensorEvent.AddressChanged(current))
            }
            // Ends when the connection drops or the attempt times out.
            session(device).collect { send(it) }
            delay(RETRY_DELAY_MS)
        }
    }

    /** Scans until the paired sensor shows up; suspends while it is out of range or not sharing. */
    private suspend fun findSensor(address: String, name: String): BluetoothDevice = callbackFlow {
        val scanner = adapter?.bluetoothLeScanner
        if (scanner == null) {
            close(IllegalStateException("Bluetooth is unavailable"))
            return@callbackFlow
        }
        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val foundName = result.scanRecord?.deviceName ?: result.device.name
                if (HeartRate.isSameSensor(address, name, result.device.address, foundName)) trySend(result.device)
            }

            override fun onScanFailed(errorCode: Int) {
                close(IllegalStateException("Bluetooth scan failed ($errorCode)"))
            }
        }
        val filter = ScanFilter.Builder().setServiceUuid(ParcelUuid(HEART_RATE_SERVICE)).build()
        // Balanced: this runs for the whole activity whenever the sensor is away.
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_BALANCED).build()
        scanner.startScan(listOf(filter), settings, callback)
        awaitClose { runCatching { scanner.stopScan(callback) } }
    }.first()

    /** One GATT connection to [device]; completes when it disconnects. */
    private fun session(device: BluetoothDevice): Flow<SensorEvent> = callbackFlow {
        val callback = object : BluetoothGattCallback() {
            override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                when (newState) {
                    BluetoothProfile.STATE_CONNECTED -> {
                        trySend(SensorEvent.Connected)
                        gatt.discoverServices()
                    }
                    BluetoothProfile.STATE_DISCONNECTED -> close()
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
        val gatt = device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
        awaitClose {
            gatt?.disconnect()
            gatt?.close()
        }
    }

    private companion object {
        val HEART_RATE_SERVICE: UUID = UUID.fromString("0000180d-0000-1000-8000-00805f9b34fb")
        val HEART_RATE_MEASUREMENT: UUID = UUID.fromString("00002a37-0000-1000-8000-00805f9b34fb")
        val CLIENT_CONFIG: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
        const val RETRY_DELAY_MS = 2_000L
    }
}
