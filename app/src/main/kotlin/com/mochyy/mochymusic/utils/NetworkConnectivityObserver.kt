// NetworkConnectivityObserver.kt

package com.mochyy.mochymusic.utils

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class NetworkConnectivityObserver(context: Context) {
    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val _networkStatus = MutableStateFlow(isCurrentlyConnected())
    val networkStatus: kotlinx.coroutines.flow.Flow<Boolean> = _networkStatus.asStateFlow()

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        private var current: Network? = null

        override fun onAvailable(network: Network) {
            // Keep the previous status until validation arrives for the new default.
            current = network
        }

        // Availability can precede validation after Wi-Fi or mobile handover.
        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            if (current != null && current != network) return
            current = network
            _networkStatus.value = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        }

        override fun onLost(network: Network) {
            if (current != network) return
            current = null
            _networkStatus.value = false
        }
    }

    private val registered = try {
        connectivityManager.registerDefaultNetworkCallback(networkCallback)
        true
    } catch (_: Exception) {
        false
    }

    fun unregister() {
        if (registered) connectivityManager.unregisterNetworkCallback(networkCallback)
    }

    fun isCurrentlyConnected(): Boolean {
        return try {
            val activeNetwork = connectivityManager.activeNetwork
            val networkCapabilities = connectivityManager.getNetworkCapabilities(activeNetwork)

            val hasInternet = networkCapabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true

            val isValidated =
                networkCapabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true

            hasInternet && isValidated
        } catch (e: Exception) {
            false
        }
    }
}
