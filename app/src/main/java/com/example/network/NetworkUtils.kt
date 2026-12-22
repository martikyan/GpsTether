package com.example.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import com.example.config.TetherDefaults
import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.Collections

object NetworkUtils {

    fun getLocalIpAddress(): String {
        return runCatching {
            val interfaces = Collections.list(NetworkInterface.getNetworkInterfaces())
            val candidates = mutableListOf<Pair<Int, String>>()

            for (intf in interfaces) {
                if (!intf.isUp || intf.isLoopback) continue
                val name = intf.name.lowercase()
                val priority = when {
                    name.startsWith("ap") || name.startsWith("swlan") -> 0
                    name.startsWith("wlan") -> 1
                    name.startsWith("rndis") || name.startsWith("eth") -> 2
                    else -> 3
                }
                for (addr in Collections.list(intf.inetAddresses)) {
                    if (!addr.isLoopbackAddress && addr is Inet4Address) {
                        val hostAddress = addr.hostAddress ?: continue
                        candidates.add(priority to hostAddress)
                    }
                }
            }
            candidates.minByOrNull { it.first }?.second ?: "0.0.0.0"
        }.getOrDefault("0.0.0.0")
    }

    fun detectHotspotGatewayIp(context: Context): String {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        if (cm != null) {
            // 1. Prefer Wi-Fi networks explicitly so cellular gateways aren't picked
            //    when connected to a hotspot without mobile internet.
            @Suppress("DEPRECATION")
            val wifiGateway = cm.allNetworks
                .asSequence()
                .filter { network ->
                    cm.getNetworkCapabilities(network)
                        ?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
                }
                .mapNotNull { network -> extractIpv4Gateway(cm.getLinkProperties(network)) }
                .firstOrNull()
            if (!wifiGateway.isNullOrBlank()) {
                return wifiGateway
            }

            // 2. Fall back to the active network gateway (e.g., Ethernet / USB tether)
            val activeGateway = cm.activeNetwork
                ?.let { cm.getLinkProperties(it) }
                ?.let { extractIpv4Gateway(it) }
            if (!activeGateway.isNullOrBlank()) {
                return activeGateway
            }
        }

        // 3. Fallback via WifiManager DHCP gateway on older Android versions
        val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        if (wifiManager != null) {
            @Suppress("DEPRECATION")
            val gwInt = wifiManager.dhcpInfo?.gateway ?: 0
            if (gwInt != 0) {
                return intToIpv4(gwInt)
            }
        }

        return TetherDefaults.DEFAULT_HOST_IP
    }

    private fun extractIpv4Gateway(linkProps: LinkProperties?): String? {
        if (linkProps == null) return null
        return linkProps.routes
            .asSequence()
            .filter { it.isDefaultRoute }
            .mapNotNull { it.gateway as? Inet4Address }
            .filter { !it.isAnyLocalAddress && !it.isLoopbackAddress }
            .mapNotNull { it.hostAddress }
            .firstOrNull { it.isNotBlank() && it != "0.0.0.0" }
    }

    private fun intToIpv4(ip: Int): String {
        return "${ip and 0xFF}.${ip shr 8 and 0xFF}.${ip shr 16 and 0xFF}.${ip shr 24 and 0xFF}"
    }
}
