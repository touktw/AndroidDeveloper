package com.touktw.devtool.feature.network

import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test

class NetworkStatusProviderTest {

    @Test
    fun `reports disconnected when there is no active network`() {
        val connectivityManager = mockk<ConnectivityManager> {
            every { activeNetwork } returns null
        }

        val status = AndroidNetworkStatusProvider(connectivityManager).getStatus()

        assertFalse(status.isConnected)
        assertEquals(NetworkTransport.NONE, status.transport)
    }

    @Test
    fun `classifies wifi transport when active network has wifi capability`() {
        val network = mockk<Network>()
        val capabilities = mockk<NetworkCapabilities> {
            every { hasTransport(NetworkCapabilities.TRANSPORT_WIFI) } returns true
            every { hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) } returns false
            every { hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) } returns false
        }
        val connectivityManager = mockk<ConnectivityManager> {
            every { activeNetwork } returns network
            every { getNetworkCapabilities(network) } returns capabilities
        }

        val status = AndroidNetworkStatusProvider(connectivityManager).getStatus()

        assertEquals(NetworkTransport.WIFI, status.transport)
    }
}
