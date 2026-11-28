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
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withTimeoutOrNull

/** A heart rate broadcaster seen while looking for the paired sensor. */
private data class SeenSensor(val device: BluetoothDevice, val name: String?)

data class FoundSensor(val address: String, val name: String, val rssi: Int)

sealed interface SensorEvent {
    data object Connecting : SensorEvent
    data object Connected : SensorEvent
    data class Measurement(val bpm: Int) : SensorEvent

    /** The paired sensor was found under a new address, which should replace the stored one. */
    data class AddressChanged(val address: String) : SensorEvent

    /** A connection ended without heart rate; [details] says what the sensor answered. It is retried. */
    data class Problem(val details: String) : SensorEvent

    /** A step of finding or connecting to the sensor, for the sensor details shown in the app. */
    data class Note(val text: String) : SensorEvent

    /** Connecting isn't possible at all, e.g. without Bluetooth permission; nothing more follows. */
    data class Failed(val cause: Throwable) : SensorEvent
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
            send(SensorEvent.Note("searching for $name ($current)"))
            // Scan rather than connect to a paired device directly: a watch or band paired through its own app
            // (e.g. the Fitbit Air through Google Health) only offers heart rate while it advertises it, in its
            // share heart rate mode. Connected outside that mode, it has no heart rate service.
            val device = if (context.hasBluetoothPermissions() && adapter.isEnabled) {
                var found: BluetoothDevice? = null
                while (found == null) {
                    val seen = ConcurrentHashMap<String, SeenSensor>()
                    found = withTimeoutOrNull(SCAN_TIMEOUT_MS) { findSensor(current, name, seen) }
                    if (found == null) {
                        // Watches come back from a dropped connection under a new address, without their name or
                        // with another one (the Fitbit Air does). When exactly one heart rate broadcaster was seen
                        // in the whole scan, it is taken to be the sensor, as re-adding it in Settings would.
                        val only = seen.values.singleOrNull()
                        if (only != null) {
                            found = only.device
                            send(SensorEvent.Note("taking the only heart rate broadcaster: ${only.name ?: "no name"} (${only.device.address})"))
                        } else {
                            val list = seen.values.joinToString { "${it.name ?: "no name"} (${it.device.address})" }
                            send(
                                SensorEvent.Problem(
                                    "no heart rate broadcast from $name (${current}) in ${SCAN_TIMEOUT_MS / 1000} s; " +
                                        if (seen.isEmpty()) "no heart rate broadcasts seen at all; ${connectedDevices()}" else "seen: $list",
                                ),
                            )
                        }
                    }
                }
                found
            } else {
                adapter.getRemoteDevice(current)
            }
            if (!device.address.equals(current, ignoreCase = true)) {
                current = device.address
                send(SensorEvent.AddressChanged(current))
            }
            send(SensorEvent.Note("connecting to ${device.address}"))
            // Ends when the connection drops or the attempt times out.
            session(device).collect { send(it) }
            delay(RETRY_DELAY_MS)
        }
    }

    /**
     * Bluetooth LE devices the phone is connected to (by any app), e.g. "connected: Fitbit Air". A connected
     * band usually stops broadcasting, which explains a scan that finds nothing.
     */
    private fun connectedDevices(): String {
        val devices = runCatching {
            context.getSystemService(BluetoothManager::class.java)?.getConnectedDevices(BluetoothProfile.GATT).orEmpty()
        }.getOrDefault(emptyList())
        return if (devices.isEmpty()) "phone connected to no LE devices" else "phone connected to: " +
            devices.joinToString { "${it.name ?: "no name"} (${it.address})" }
    }

    /** Scans until the paired sensor shows up; suspends while it is out of range or not sharing. */
    private suspend fun findSensor(
        address: String,
        name: String,
        seen: MutableMap<String, SeenSensor>,
    ): BluetoothDevice = callbackFlow {
        val scanner = adapter?.bluetoothLeScanner
        if (scanner == null) {
            close(IllegalStateException("Bluetooth is unavailable"))
            return@callbackFlow
        }
        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val foundName = result.scanRecord?.deviceName ?: result.device.name
                seen[result.device.address] = SeenSensor(result.device, foundName)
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

    /**
     * One GATT connection to [device]; completes when it disconnects, fails, or stays silent. When it ends
     * without a measurement, a [SensorEvent.Problem] says what the sensor answered, for troubleshooting.
     */
    private fun session(device: BluetoothDevice): Flow<SensorEvent> = callbackFlow {
        // Set once a notification arrives; without one the session is dropped and connect() tries again.
        val measured = AtomicBoolean(false)
        var subscribeAttempts = 0
        val retries = Channel<BluetoothGatt>(Channel.CONFLATED)
        // What happened in this session, newest last, reported when it ends without data.
        val notes = ConcurrentLinkedQueue<String>()
        var cacheRefreshed = false
        fun note(text: String) {
            notes.add(text)
            if (notes.size > MAX_NOTES) notes.poll()
            trySend(SensorEvent.Note(text))
        }
        fun fail(reason: String) {
            note(reason)
            if (!measured.get()) trySend(SensorEvent.Problem(notes.joinToString("; ")))
            close()
        }

        /**
         * Turns on heart rate notifications. The write can fail, e.g. while another GATT operation is still
         * running, or with an authentication error while a watch sets up encryption or bonding, so it is retried.
         */
        fun subscribe(gatt: BluetoothGatt) {
            val service = gatt.getService(HEART_RATE_SERVICE)
            val characteristic = service?.getCharacteristic(HEART_RATE_MEASUREMENT)
            if (characteristic == null) {
                val services = gatt.services.joinToString { shortUuid(it.uuid) }
                if (!cacheRefreshed) {
                    // Android keeps the services of a paired device. Saved while the band wasn't sharing, they
                    // lack heart rate even when it is, so clear them once and discover again.
                    cacheRefreshed = true
                    note("no heart rate service in the saved list (services: $services), refreshing")
                    refreshCache(gatt)
                    launch {
                        delay(REDISCOVER_DELAY_MS)
                        gatt.discoverServices()
                    }
                    return
                }
                fail(if (service == null) "no heart rate service (services: $services)" else "no heart rate measurement")
                return
            }
            if (!gatt.setCharacteristicNotification(characteristic, true)) note("notification setup refused")
            val descriptor = characteristic.getDescriptor(CLIENT_CONFIG)
            if (descriptor == null) {
                // Some sensors notify without the descriptor; wait for data like after a successful write.
                note("no notification descriptor")
                return
            }
            subscribeAttempts++
            val result = gatt.writeDescriptor(descriptor, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
            if (result != BluetoothGatt.GATT_SUCCESS) {
                note("subscribe request $subscribeAttempts refused ($result)")
                retries.trySend(gatt)
            }
        }
        launch {
            for (gatt in retries) {
                if (subscribeAttempts >= MAX_SUBSCRIBE_ATTEMPTS) {
                    fail("gave up subscribing after $subscribeAttempts attempts")
                    break
                }
                delay(SUBSCRIBE_RETRY_MS)
                subscribe(gatt)
            }
        }

        val callback = object : BluetoothGattCallback() {
            override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                when (newState) {
                    BluetoothProfile.STATE_CONNECTED -> {
                        note("connected, ${bondName(gatt.device.bondState)}")
                        trySend(SensorEvent.Connected)
                        gatt.discoverServices()
                    }
                    BluetoothProfile.STATE_DISCONNECTED -> fail("disconnected by the sensor or Android (status $status)")
                }
            }

            override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    fail("service discovery failed (status $status)")
                    return
                }
                subscribe(gatt)
            }

            override fun onDescriptorWrite(gatt: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
                if (descriptor.uuid != CLIENT_CONFIG) return
                if (status == BluetoothGatt.GATT_SUCCESS) {
                    note("subscribed")
                    return
                }
                note("subscribe rejected (status $status), ${bondName(gatt.device.bondState)}")
                // Bands such as the Fitbit Air may only send heart rate to a bonded phone; Android then shows a
                // pairing request, and the retry subscribes once it is accepted.
                if (status in AUTH_ERRORS && gatt.device.bondState == BluetoothDevice.BOND_NONE) {
                    note("asked Android to pair")
                    gatt.device.createBond()
                }
                retries.trySend(gatt)
            }

            override fun onCharacteristicChanged(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                value: ByteArray,
            ) {
                if (characteristic.uuid != HEART_RATE_MEASUREMENT) return
                // Notifications work, even if the sensor reports no contact (0 bpm, dropped by the parser).
                measured.set(true)
                HeartRate.parseMeasurement(value)?.let { trySend(SensorEvent.Measurement(it)) }
            }
        }
        // The BluetoothGattConnectionSettings replacement requires API 37; minSdk is 36.
        @Suppress("DEPRECATION")
        val gatt = device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
        // Connected but silent: start over rather than wait forever, but give a pairing request time to be answered.
        launch {
            var waited = 0L
            while (!measured.get()) {
                delay(WATCHDOG_STEP_MS)
                waited += WATCHDOG_STEP_MS
                val pairing = device.bondState == BluetoothDevice.BOND_BONDING
                if (!pairing && waited >= NO_DATA_TIMEOUT_MS || waited >= PAIRING_TIMEOUT_MS) {
                    fail("no heart rate within ${waited / 1000} s")
                    break
                }
            }
        }
        awaitClose {
            gatt?.disconnect()
            gatt?.close()
        }
    }

    /**
     * Clears Android's saved service list of [gatt]'s device. There is no public API for it; the hidden
     * `refresh()` has been used by BLE apps for years. Failing that, the saved list is used as before.
     */
    private fun refreshCache(gatt: BluetoothGatt): Boolean = runCatching {
        gatt.javaClass.getMethod("refresh").invoke(gatt) as Boolean
    }.getOrDefault(false)

    private fun bondName(state: Int) = when (state) {
        BluetoothDevice.BOND_BONDED -> "paired"
        BluetoothDevice.BOND_BONDING -> "pairing"
        else -> "not paired"
    }

    /** "180d" for a standard 16-bit UUID, otherwise the whole UUID. */
    private fun shortUuid(uuid: UUID): String {
        val text = uuid.toString()
        return if (text.endsWith("-0000-1000-8000-00805f9b34fb")) text.substring(4, 8) else text
    }

    private companion object {
        val HEART_RATE_SERVICE: UUID = UUID.fromString("0000180d-0000-1000-8000-00805f9b34fb")
        val HEART_RATE_MEASUREMENT: UUID = UUID.fromString("00002a37-0000-1000-8000-00805f9b34fb")
        val CLIENT_CONFIG: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
        const val RETRY_DELAY_MS = 2_000L
        const val SUBSCRIBE_RETRY_MS = 1_000L
        /** Enough attempts to accept a pairing request in between. */
        const val MAX_SUBSCRIBE_ATTEMPTS = 15

        /** GATT_INSUFFICIENT_AUTHENTICATION, GATT_INSUFFICIENT_ENCRYPTION and GATT_AUTH_FAIL (137). */
        val AUTH_ERRORS = setOf(BluetoothGatt.GATT_INSUFFICIENT_AUTHENTICATION, BluetoothGatt.GATT_INSUFFICIENT_ENCRYPTION, 137)

        /** Sensors send about once a second; this long without a measurement means the session is stuck. */
        const val NO_DATA_TIMEOUT_MS = 15_000L

        /** While Android shows a pairing request, wait this long for it to be answered. */
        const val PAIRING_TIMEOUT_MS = 60_000L
        const val WATCHDOG_STEP_MS = 1_000L

        /** How long to scan for the sensor before trying its saved address directly. */
        const val SCAN_TIMEOUT_MS = 20_000L
        const val REDISCOVER_DELAY_MS = 1_000L
        const val MAX_NOTES = 8
    }
}
