package com.madeso.guru.location

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.madeso.guru.domain.HomeAgain
import com.madeso.guru.domain.WifiSighting
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The name of the Wi-Fi network the phone is on, or null when it isn't on Wi-Fi or Android hides the name.
 * Android only reveals the name with the location permission and Location turned on.
 */
fun Context.wifiNetworkName(): Flow<String?> = callbackFlow {
    val manager = getSystemService(ConnectivityManager::class.java)
    val request = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build()
    // Without this flag Android leaves the network name out of the capabilities.
    val callback = object : ConnectivityManager.NetworkCallback(FLAG_INCLUDE_LOCATION_INFO) {
        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            trySend(HomeAgain.normalizeSsid((capabilities.transportInfo as? WifiInfo)?.ssid))
        }

        override fun onLost(network: Network) {
            trySend(null)
        }

        override fun onUnavailable() {
            trySend(null)
        }
    }
    trySend(null)
    manager.registerNetworkCallback(request, callback)
    awaitClose { manager.unregisterNetworkCallback(callback) }
}.distinctUntilChanged()

/** The current Wi-Fi network's name, or null when none is known within a few seconds. */
suspend fun Context.currentWifiNetworkName(): String? =
    withTimeoutOrNull(WIFI_LOOKUP_TIMEOUT_MS) { wifiNetworkName().first { it != null } }

private const val WIFI_LOOKUP_TIMEOUT_MS = 3_000L


/**
 * Names of the Wi-Fi networks in range, strongest first, from Android's scan results. Asks for a new scan
 * every [scanEveryMs] (Android throttles them, so results may come from earlier scans, its own or other
 * apps'). Needs the location permission and Wi-Fi or Wi-Fi scanning on; otherwise it stays empty.
 */
@Suppress("DEPRECATION") // startScan is deprecated but still the only way to ask for fresh results.
fun Context.nearbyWifiNames(scanEveryMs: Long = WIFI_SCAN_EVERY_MS): Flow<List<String>> = callbackFlow {
    val wifi = getSystemService(WifiManager::class.java)
    fun publish() {
        val now = SystemClock.elapsedRealtime()
        val sightings = runCatching { wifi.scanResults }.getOrNull().orEmpty().map {
            WifiSighting(it.wifiSsid?.toString(), it.level, now - it.timestamp / 1_000)
        }
        trySend(HomeAgain.nearbyNames(sightings))
    }
    val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = publish()
    }
    ContextCompat.registerReceiver(
        this@nearbyWifiNames,
        receiver,
        IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION),
        ContextCompat.RECEIVER_NOT_EXPORTED,
    )
    publish()
    launch {
        while (true) {
            runCatching { wifi.startScan() }
            delay(scanEveryMs)
            publish()
        }
    }
    awaitClose { unregisterReceiver(receiver) }
}.distinctUntilChanged()

private const val WIFI_SCAN_EVERY_MS = 30_000L