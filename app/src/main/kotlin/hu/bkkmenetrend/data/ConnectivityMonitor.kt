package hu.bkkmenetrend.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class NetState(val online: Boolean, val unmetered: Boolean)

/** Online/offline állapot figyelése (validált internetkapcsolat). */
class ConnectivityMonitor(context: Context) {
    private val cm = context.getSystemService(ConnectivityManager::class.java)
    private val _state = MutableStateFlow(current())
    val state: StateFlow<NetState> = _state

    private fun current(): NetState {
        val caps = cm.getNetworkCapabilities(cm.activeNetwork)
        return caps.toState()
    }

    private fun NetworkCapabilities?.toState() = NetState(
        online = this != null && hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
        unmetered = this != null && hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED),
    )

    fun start() {
        val req = NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build()
        cm.registerNetworkCallback(req, object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { _state.value = current() }
            override fun onLost(network: Network) { _state.value = current() }
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) { _state.value = current() }
        })
    }

    val isOnline get() = _state.value.online
}
