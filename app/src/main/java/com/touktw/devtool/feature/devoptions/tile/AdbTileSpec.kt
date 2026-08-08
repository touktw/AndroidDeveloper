package com.touktw.devtool.feature.devoptions.tile

import com.touktw.devtool.feature.devoptions.AdbSettingsRepository

interface AdbTileSpec {
    val label: String
    fun isActive(repository: AdbSettingsRepository): Boolean
    fun setActive(repository: AdbSettingsRepository, active: Boolean)
    fun isAvailable(repository: AdbSettingsRepository): Boolean = true
}

object UsbDebuggingTileSpec : AdbTileSpec {
    override val label: String = "USB 디버깅"

    override fun isActive(repository: AdbSettingsRepository): Boolean =
        repository.isUsbDebuggingEnabled()

    override fun setActive(repository: AdbSettingsRepository, active: Boolean) {
        repository.setUsbDebuggingEnabled(active)
    }
}

object WirelessDebuggingTileSpec : AdbTileSpec {
    override val label: String = "무선 디버깅"

    override fun isActive(repository: AdbSettingsRepository): Boolean =
        repository.isWirelessDebuggingEnabled()

    override fun setActive(repository: AdbSettingsRepository, active: Boolean) {
        repository.setWirelessDebuggingEnabled(active)
    }

    override fun isAvailable(repository: AdbSettingsRepository): Boolean =
        repository.isWirelessDebuggingSupported()
}

object AllDebuggingTileSpec : AdbTileSpec {
    override val label: String = "디버깅 켜기/끄기"

    override fun isActive(repository: AdbSettingsRepository): Boolean =
        repository.isUsbDebuggingEnabled() && repository.isWirelessDebuggingEnabled()

    override fun setActive(repository: AdbSettingsRepository, active: Boolean) {
        repository.setUsbDebuggingEnabled(active)
        repository.setWirelessDebuggingEnabled(active)
    }

    override fun isAvailable(repository: AdbSettingsRepository): Boolean =
        repository.isWirelessDebuggingSupported()
}
