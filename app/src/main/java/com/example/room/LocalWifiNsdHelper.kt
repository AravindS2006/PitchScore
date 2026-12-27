package com.example.room

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.util.Log
import com.example.model.DiscoveredLocalRoom
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.Inet4Address
import java.net.NetworkInterface

private const val NSD_TAG = "PitchScoreNsd"
const val PITCHSCORE_SERVICE_TYPE = "_pitchscore._tcp."
const val PITCHSCORE_DEFAULT_PORT = 47474

object LocalNetworkUtils {
    private val IGNORED_INTERFACE_PREFIXES = listOf(
        "rmnet", "ccmni", "pdp", "tun", "ppp", "dummy", "v4-", "sit", "ip6", "lo"
    )

    fun getLocalIpv4Address(): String? {
        return try {
            val interfaces = NetworkInterface.getNetworkInterfaces()?.toList() ?: return null
            var hotspotIp: String? = null
            var wifiIp: String? = null
            var ethIp: String? = null
            var privateFallback: String? = null

            for (intf in interfaces) {
                if (!intf.isUp || intf.isLoopback) continue
                val name = intf.name.lowercase()
                if (IGNORED_INTERFACE_PREFIXES.any { name.startsWith(it) }) continue

                for (addr in intf.inetAddresses) {
                    if (addr !is Inet4Address || addr.isLoopbackAddress) continue
                    val ip = addr.hostAddress ?: continue
                    if (!isPrivateIpv4(ip)) continue

                    when {
                        name.contains("ap") || name.contains("swlan") || name.contains("softap") ||
                            name.contains("tether") || name.contains("rndis") -> {
                            hotspotIp = ip
                        }
                        name.contains("wlan") || name.contains("wifi") -> {
                            wifiIp = ip
                        }
                        name.contains("eth") -> {
                            ethIp = ip
                        }
                        else -> {
                            privateFallback = ip
                        }
                    }
                }
            }
            wifiIp ?: hotspotIp ?: ethIp ?: privateFallback
        } catch (e: Exception) {
            Log.w(NSD_TAG, "Failed to resolve local IP", e)
            null
        }
    }

    private fun isPrivateIpv4(ip: String): Boolean {
        if (ip.startsWith("192.168.") || ip.startsWith("10.")) return true
        if (ip.startsWith("172.")) {
            val second = ip.substringAfter("172.").substringBefore(".").toIntOrNull() ?: return false
            return second in 16..31
        }
        return false
    }
}

class LocalWifiNsdHelper(context: Context) {
    private val nsdManager = context.applicationContext.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private var registrationListener: NsdManager.RegistrationListener? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null

    private val _discoveredRooms = MutableStateFlow<List<DiscoveredLocalRoom>>(emptyList())
    val discoveredRooms: StateFlow<List<DiscoveredLocalRoom>> = _discoveredRooms.asStateFlow()

    fun advertiseRoom(roomCode: String, matchTitle: String, hostName: String, port: Int) {
        stopAdvertising()
        val manager = nsdManager ?: return
        val safeTitle = matchTitle.replace("|", " ").take(24)
        val safeHost = hostName.replace("|", " ").take(16)
        val serviceInfo = NsdServiceInfo().apply {
            serviceName = "PS_${roomCode}_${safeHost}"
            serviceType = PITCHSCORE_SERVICE_TYPE
            setPort(port)
            try {
                setAttribute("code", roomCode)
                setAttribute("title", safeTitle)
                setAttribute("host", safeHost)
            } catch (_: Exception) {
            }
        }
        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) {
                Log.i(NSD_TAG, "Advertised Wi-Fi room: ${info.serviceName}")
            }

            override fun onRegistrationFailed(info: NsdServiceInfo, errorCode: Int) {
                Log.w(NSD_TAG, "NSD register failed: $errorCode")
            }

            override fun onServiceUnregistered(info: NsdServiceInfo) = Unit
            override fun onUnregistrationFailed(info: NsdServiceInfo, errorCode: Int) = Unit
        }
        registrationListener = listener
        try {
            manager.registerService(serviceInfo, NsdManager.PROTOCOL_DNS_SD, listener)
        } catch (e: Exception) {
            Log.w(NSD_TAG, "Could not start NSD advertising", e)
        }
    }

    fun stopAdvertising() {
        val listener = registrationListener ?: return
        registrationListener = null
        try {
            nsdManager?.unregisterService(listener)
        } catch (_: Exception) {
        }
    }

    fun startDiscovery() {
        stopDiscovery()
        _discoveredRooms.value = emptyList()
        val manager = nsdManager ?: return
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) = Unit
            override fun onServiceFound(service: NsdServiceInfo) {
                if (!service.serviceType.contains("_pitchscore")) return
                try {
                    @Suppress("DEPRECATION")
                    manager.resolveService(service, object : NsdManager.ResolveListener {
                        override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit
                        override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                            @Suppress("DEPRECATION")
                            val host = serviceInfo.host?.hostAddress ?: return
                            val port = serviceInfo.port
                            val attrs = try {
                                serviceInfo.attributes
                            } catch (_: Exception) {
                                emptyMap()
                            }
                            val codeFromName = serviceInfo.serviceName
                                .removePrefix("PS_")
                                .substringBefore("_")
                                .uppercase()
                                .take(8)
                            val roomCode = attrs["code"]?.toString(Charsets.UTF_8) ?: codeFromName
                            val matchTitle = attrs["title"]?.toString(Charsets.UTF_8) ?: "Live Turf Match"
                            val hostName = attrs["host"]?.toString(Charsets.UTF_8)
                                ?: serviceInfo.serviceName.substringAfterLast("_", "Host")

                            val entry = DiscoveredLocalRoom(
                                roomCode = roomCode,
                                matchTitle = matchTitle,
                                hostName = hostName,
                                hostAddress = host,
                                port = port
                            )
                            val current = _discoveredRooms.value.filterNot {
                                it.hostAddress == entry.hostAddress && it.port == entry.port
                            }
                            _discoveredRooms.value = current + entry
                        }
                    })
                } catch (_: Exception) {
                }
            }

            override fun onServiceLost(service: NsdServiceInfo) {
                val code = service.serviceName.removePrefix("PS_").substringBefore("_").uppercase()
                _discoveredRooms.value = _discoveredRooms.value.filterNot { it.roomCode == code }
            }

            override fun onDiscoveryStopped(serviceType: String) = Unit
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                stopDiscovery()
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
        }
        discoveryListener = listener
        try {
            manager.discoverServices(PITCHSCORE_SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
        } catch (e: Exception) {
            Log.w(NSD_TAG, "Could not start NSD discovery", e)
        }
    }

    fun stopDiscovery() {
        val listener = discoveryListener ?: return
        discoveryListener = null
        try {
            nsdManager?.stopServiceDiscovery(listener)
        } catch (_: Exception) {
        }
    }
}
