package com.example.network

import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import kotlin.random.Random

object NetworkUtils {

  private const val CODE_ALPHABET = "23456789ABCDEFGHJKMNPQRSTUVWXYZ"

  fun generateRoomCode(): String {
    return buildString(4) {
      repeat(4) {
        append(CODE_ALPHABET[Random.nextInt(CODE_ALPHABET.length)])
      }
    }
  }

  fun findAvailablePort(preferredPort: Int): Int {
    return try {
      ServerSocket(preferredPort).use { it.localPort }
    } catch (_: Exception) {
      ServerSocket(0).use { it.localPort }
    }
  }

  fun getLocalIpv4Address(): String {
    return try {
      val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
      val candidates =
        interfaces
          .filter { iface ->
            iface.isUp && !iface.isLoopback && !iface.isVirtual
          }
          .flatMap { iface ->
            iface.inetAddresses.toList().map { addr -> iface.name to addr }
          }
          .filter { (_, addr) ->
            addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress
          }

      val preferred =
        candidates.firstOrNull { (name, _) ->
          name.startsWith("wlan") || name.startsWith("ap") || name.startsWith("eth")
        } ?: candidates.firstOrNull()

      preferred?.second?.hostAddress ?: "127.0.0.1"
    } catch (_: Exception) {
      "127.0.0.1"
    }
  }
}
