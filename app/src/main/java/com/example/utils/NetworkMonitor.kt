package com.example.utils

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

class NetworkMonitor(context: Context) {

    private val connectivityManager: ConnectivityManager? =
        try { context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager } catch (e: Exception) { null }

    private val _isOnline = MutableStateFlow(checkInitialConnectivity())
    val isOnline: StateFlow<Boolean> = _isOnline

    private val _connectivityEpoch = MutableStateFlow(0)
    val connectivityEpoch: StateFlow<Int> = _connectivityEpoch

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            _isOnline.value = true
            _connectivityEpoch.update { it + 1 }
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            val hasInternet = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            _isOnline.value = hasInternet
            if (hasInternet) {
                _connectivityEpoch.update { it + 1 }
            }
        }

        override fun onLost(network: Network) {
            _isOnline.value = checkInitialConnectivity()
            _connectivityEpoch.update { it + 1 }
        }
    }

    init {
        try {
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            connectivityManager?.registerNetworkCallback(request, networkCallback)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun refreshConnectivity(): Boolean {
        val current = checkInitialConnectivity()
        _isOnline.value = current
        return current
    }

    private fun checkInitialConnectivity(): Boolean {
        return try {
            val cm = connectivityManager ?: return true
            val activeNetwork = cm.activeNetwork ?: return false
            val capabilities = cm.getNetworkCapabilities(activeNetwork) ?: return false
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (e: Exception) {
            true // fallback default
        }
    }
}
