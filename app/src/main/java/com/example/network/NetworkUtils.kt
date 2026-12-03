package com.example.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.wifi.WifiManager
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
            val activeNetwork = cm.activeNetwork
            val linkProps = if (activeNetwork != null) cm.getLinkProperties(activeNetwork) else null
            val gateway = linkProps?.routes
                ?.firstOrNull { it.isDefaultRoute && it.gateway is Inet4Address }
                ?.gateway
                ?.hostAddress
            if (!gateway.isNullOrBlank()) {
                return gateway
            }
        }

        // Fallback via WifiManager DHCP gateway on older Android versions
        val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        if (wifiManager != null) {
            @Suppress("DEPRECATION")
            val gwInt = wifiManager.dhcpInfo?.gateway ?: 0
            if (gwInt != 0) {
                return intToIpv4(gwInt)
            }
        }

        return "192.168.43.1"
    }

    private fun intToIpv4(ip: Int): String {
        return "${ip and 0xFF}.${ip shr 8 and 0xFF}.${ip shr 16 and 0xFF}.${ip shr 24 and 0xFF}"
    }
}
