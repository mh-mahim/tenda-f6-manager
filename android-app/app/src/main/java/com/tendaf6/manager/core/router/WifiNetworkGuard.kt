package com.tendaf6.manager.core.router

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.Inet4Address

data class WifiLinkSnapshot(
    val hasWifi: Boolean = false,
    val gatewayIp: String? = null,
    val localIpv4: String? = null,
    val networkHandle: Long = 0L,
    val timestampMs: Long = System.currentTimeMillis(),
)

enum class RouterLinkStatus {
    NO_WIFI,
    DIFFERENT_SUBNET,
    SAME_SUBNET,
    HOSTNAME_WIFI_ON,
}

/**
 * Monitors Wi-Fi connectivity and gateway/subnet changes in real time using
 * ConnectivityManager.NetworkCallback so switching Wi-Fi updates the UI in <500ms.
 */
class WifiNetworkGuard(private val context: Context) {

    private val _linkState = MutableStateFlow(readCurrentSnapshot())
    val linkState: StateFlow<WifiLinkSnapshot> = _linkState.asStateFlow()

    @Volatile
    private var monitoring = false

    private val wifiCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            emitSnapshot()
        }

        override fun onLost(network: Network) {
            emitSnapshot()
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            emitSnapshot()
        }

        override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
            emitSnapshot()
        }
    }

    private val defaultCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            emitSnapshot()
        }

        override fun onLost(network: Network) {
            emitSnapshot()
        }

        override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
            emitSnapshot()
        }
    }

    fun startMonitoring() {
        if (monitoring) return
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        runCatching {
            val req = NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .build()
            cm.registerNetworkCallback(req, wifiCallback)
            cm.registerDefaultNetworkCallback(defaultCallback)
            monitoring = true
            emitSnapshot()
        }
    }

    fun refreshNow() {
        emitSnapshot()
    }

    private fun emitSnapshot() {
        val next = readCurrentSnapshot()
        val prev = _linkState.value
        if (next.hasWifi != prev.hasWifi ||
            next.gatewayIp != prev.gatewayIp ||
            next.localIpv4 != prev.localIpv4 ||
            next.networkHandle != prev.networkHandle
        ) {
            _linkState.value = next
        }
    }

    private fun readCurrentSnapshot(): WifiLinkSnapshot {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return WifiLinkSnapshot()
        val active = cm.activeNetwork
        val activeCaps = active?.let { cm.getNetworkCapabilities(it) }
        val targetNet = if (activeCaps != null &&
            (activeCaps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                activeCaps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))
        ) {
            active
        } else {
            // Also check active Wi-Fi network even if phone keeps cellular as default (e.g. no internet on router Wi-Fi)
            @Suppress("DEPRECATION")
            cm.allNetworks.firstOrNull { net ->
                val caps = cm.getNetworkCapabilities(net)
                caps != null && (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))
            }
        } ?: return WifiLinkSnapshot(hasWifi = false)

        val linkProps = cm.getLinkProperties(targetNet)
        val gateway = linkProps?.let { extractGatewayIp(it) }
        val localIp = linkProps?.linkAddresses
            ?.mapNotNull { it.address as? Inet4Address }
            ?.firstOrNull { !it.isLoopbackAddress }
            ?.hostAddress
        return WifiLinkSnapshot(
            hasWifi = true,
            gatewayIp = gateway,
            localIpv4 = localIp,
            networkHandle = targetNet.networkHandle,
            timestampMs = System.currentTimeMillis(),
        )
    }

    private fun extractGatewayIp(linkProps: LinkProperties): String? {
        val routeGateway = linkProps.routes
            .firstOrNull { route ->
                route.isDefaultRoute && route.gateway is Inet4Address && !route.gateway!!.isAnyLocalAddress
            }?.gateway?.hostAddress
        if (!routeGateway.isNullOrBlank() && routeGateway != "0.0.0.0") {
            return routeGateway
        }
        return linkProps.routes
            .mapNotNull { it.gateway as? Inet4Address }
            .firstOrNull { !it.isAnyLocalAddress && !it.isLoopbackAddress }
            ?.hostAddress
    }

    fun evaluateLink(snapshot: WifiLinkSnapshot, routerHost: String): RouterLinkStatus {
        if (!snapshot.hasWifi) return RouterLinkStatus.NO_WIFI
        if (!TendaSerializers.isValidIp(routerHost)) return RouterLinkStatus.HOSTNAME_WIFI_ON
        val localIp = snapshot.localIpv4 ?: return RouterLinkStatus.NO_WIFI
        return if (TendaSerializers.isIpInSameSegment(localIp, "255.255.255.0", routerHost, "255.255.255.0")) {
            RouterLinkStatus.SAME_SUBNET
        } else {
            RouterLinkStatus.DIFFERENT_SUBNET
        }
    }

    fun isConnectedToWifi(): Boolean = readCurrentSnapshot().hasWifi

    /** Returns the current Wi-Fi/LAN IPv4 default gateway (e.g. "192.168.0.11"), or null. */
    fun detectGatewayIp(): String? = readCurrentSnapshot().gatewayIp

    /** Checks if the phone's Wi-Fi IP appears to be on the same /24 subnet as the target router IP. */
    fun isOnSameSubnetAs(routerHost: String): Boolean {
        val status = evaluateLink(readCurrentSnapshot(), routerHost)
        return status == RouterLinkStatus.SAME_SUBNET || status == RouterLinkStatus.HOSTNAME_WIFI_ON
    }
}
