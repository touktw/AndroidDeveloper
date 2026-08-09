package com.touktw.devtool.feature.devoptions.tile

import com.touktw.devtool.R
import com.touktw.devtool.feature.devoptions.AdbSettingsRepository

interface AdbTileSpec {
    val label: String
    val icon: Int
    fun isActive(repository: AdbSettingsRepository): Boolean
    fun setActive(repository: AdbSettingsRepository, active: Boolean)
    fun isAvailable(repository: AdbSettingsRepository): Boolean = true
}

object UsbDebuggingTileSpec : AdbTileSpec {
    override val label: String = "USB 디버깅"
    override val icon: Int = R.drawable.ic_tile_usb

    override fun isActive(repository: AdbSettingsRepository): Boolean =
        repository.getDevOptions().usbDebugging

    override fun setActive(repository: AdbSettingsRepository, active: Boolean) {
        repository.setUsbDebuggingEnabled(active)
    }
}

object WirelessDebuggingTileSpec : AdbTileSpec {
    override val label: String = "무선 디버깅"
    override val icon: Int = R.drawable.ic_tile_wireless

    override fun isActive(repository: AdbSettingsRepository): Boolean =
        repository.getDevOptions().wirelessDebugging

    override fun setActive(repository: AdbSettingsRepository, active: Boolean) {
        repository.setWirelessDebuggingEnabled(active)
    }

    override fun isAvailable(repository: AdbSettingsRepository): Boolean =
        repository.isWirelessDebuggingSupported()
}

object AllDebuggingTileSpec : AdbTileSpec {
    override val label: String = "디버깅 켜기/끄기"
    override val icon: Int = R.drawable.ic_tile_debug_all

    override fun isActive(repository: AdbSettingsRepository): Boolean =
        repository.getDevOptions().let { devOptions ->
            devOptions.usbDebugging && devOptions.wirelessDebugging
        }

    override fun setActive(repository: AdbSettingsRepository, active: Boolean) {
        repository.setUsbDebuggingEnabled(active)
        repository.setWirelessDebuggingEnabled(active)
    }

    override fun isAvailable(repository: AdbSettingsRepository): Boolean =
        repository.isWirelessDebuggingSupported()
}
