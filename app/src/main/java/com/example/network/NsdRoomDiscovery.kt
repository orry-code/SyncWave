package com.example.network

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import com.example.sync.DiscoveredRoom
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class NsdRoomDiscovery(private val context: Context) {

  companion object {
    private const val SERVICE_TYPE = "_syncwave._tcp."
    private const val SERVICE_PREFIX = "SyncWave"
  }

  private val nsdManager: NsdManager? =
    context.getSystemService(Context.NSD_SERVICE) as? NsdManager
  private val wifiManager: WifiManager? =
    context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager

  private var registrationListener: NsdManager.RegistrationListener? = null
  private var discoveryListener: NsdManager.DiscoveryListener? = null
  private var multicastLock: WifiManager.MulticastLock? = null

  private val discoveredMap = linkedMapOf<String, DiscoveredRoom>()
  private val _discoveredRooms = MutableStateFlow<List<DiscoveredRoom>>(emptyList())
  val discoveredRooms: StateFlow<List<DiscoveredRoom>> = _discoveredRooms.asStateFlow()

  fun registerRoom(roomCode: String, wsPort: Int, httpPort: Int, hostName: String) {
    unregisterRoom()
    val manager = nsdManager ?: return
    val safeHost = hostName.replace("|", "").take(18).ifBlank { "Host" }
    val info =
      NsdServiceInfo().apply {
        serviceName = "$SERVICE_PREFIX-$roomCode-$httpPort-$safeHost"
        serviceType = SERVICE_TYPE
        port = wsPort
      }
    val listener =
      object : NsdManager.RegistrationListener {
        override fun onServiceRegistered(serviceInfo: NsdServiceInfo) = Unit
        override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit
        override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) = Unit
        override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit
      }
    registrationListener = listener
    runCatching { manager.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener) }
  }

  fun unregisterRoom() {
    val listener = registrationListener ?: return
    registrationListener = null
    runCatching { nsdManager?.unregisterService(listener) }
  }

  fun startDiscovery() {
    stopDiscovery()
    val manager = nsdManager ?: return
    runCatching {
      multicastLock =
        wifiManager?.createMulticastLock("SyncWaveNsdLock")?.apply {
          setReferenceCounted(false)
          acquire()
        }
    }
    val listener =
      object : NsdManager.DiscoveryListener {
        override fun onDiscoveryStarted(regType: String) = Unit

        override fun onServiceFound(serviceInfo: NsdServiceInfo) {
          if (!serviceInfo.serviceName.startsWith(SERVICE_PREFIX)) return
          resolveService(serviceInfo)
        }

        override fun onServiceLost(serviceInfo: NsdServiceInfo) {
          synchronized(discoveredMap) {
            discoveredMap.remove(serviceInfo.serviceName)
            _discoveredRooms.value = discoveredMap.values.toList()
          }
        }

        override fun onDiscoveryStopped(serviceType: String) = Unit
        override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
        override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
      }
    discoveryListener = listener
    runCatching { manager.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener) }
  }

  private fun resolveService(serviceInfo: NsdServiceInfo) {
    val manager = nsdManager ?: return
    @Suppress("DEPRECATION")
    runCatching {
      manager.resolveService(
        serviceInfo,
        object : NsdManager.ResolveListener {
          override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) = Unit

          override fun onServiceResolved(resolved: NsdServiceInfo) {
            val hostAddress = resolved.host?.hostAddress ?: return
            val parts = resolved.serviceName.split("-", limit = 4)
            if (parts.size < 4) return
            val code = parts[1].uppercase()
            val httpPort = parts[2].toIntOrNull() ?: 8765
            val hostName = parts[3]
            val room =
              DiscoveredRoom(
                serviceName = resolved.serviceName,
                roomCode = code,
                hostIp = hostAddress,
                wsPort = resolved.port,
                httpPort = httpPort,
                hostName = hostName,
              )
            synchronized(discoveredMap) {
              discoveredMap[resolved.serviceName] = room
              _discoveredRooms.value = discoveredMap.values.toList()
            }
          }
        },
      )
    }
  }

  fun stopDiscovery() {
    val listener = discoveryListener
    discoveryListener = null
    if (listener != null) {
      runCatching { nsdManager?.stopServiceDiscovery(listener) }
    }
    runCatching {
      if (multicastLock?.isHeld == true) {
        multicastLock?.release()
      }
    }
    multicastLock = null
    synchronized(discoveredMap) {
      discoveredMap.clear()
      _discoveredRooms.value = emptyList()
    }
  }
}
