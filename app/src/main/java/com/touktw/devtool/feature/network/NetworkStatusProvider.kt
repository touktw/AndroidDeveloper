package com.touktw.devtool.feature.network

import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.SocketException

interface NetworkStatusProvider {
    fun getStatus(): NetworkStatusInfo
}

class AndroidNetworkStatusProvider(private val connectivityManager: ConnectivityManager) : NetworkStatusProvider {

    override fun getStatus(): NetworkStatusInfo {
        val network = connectivityManager.activeNetwork
            ?: return NetworkStatusInfo(isConnected = false, transport = NetworkTransport.NONE, ipAddress = null)
        val capabilities = connectivityManager.getNetworkCapabilities(network)
            ?: return NetworkStatusInfo(isConnected = false, transport = NetworkTransport.NONE, ipAddress = null)

        val transport = when {
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkTransport.WIFI
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkTransport.CELLULAR
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkTransport.ETHERNET
            else -> NetworkTransport.OTHER
        }

        return NetworkStatusInfo(isConnected = true, transport = transport, ipAddress = findDeviceIpAddress())
    }

    private fun findDeviceIpAddress(): String? = try {
        NetworkInterface.getNetworkInterfaces().asSequence()
            .flatMap { it.inetAddresses.asSequence() }
            .firstOrNull { !it.isLoopbackAddress && it is Inet4Address }
            ?.hostAddress
    } catch (e: SocketException) {
        null
    }
}
