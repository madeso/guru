package com.madeso.guru.location

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiInfo
import com.madeso.guru.domain.HomeAgain
import kotlinx.coroutines.channels.awaitClose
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
