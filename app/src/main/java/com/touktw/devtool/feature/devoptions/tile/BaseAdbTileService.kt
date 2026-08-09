package com.touktw.devtool.feature.devoptions.tile

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.touktw.devtool.MainActivity
import com.touktw.devtool.feature.devoptions.AdbSettingsRepository
import com.touktw.devtool.feature.devoptions.SecureSettingsPermission
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import timber.log.Timber

abstract class BaseAdbTileService : TileService(), KoinComponent {

    abstract val spec: AdbTileSpec

    private val repository: AdbSettingsRepository by inject()
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onStartListening() {
        super.onStartListening()
        serviceScope.launch { refreshTile() }
    }

    override fun onClick() {
        super.onClick()
        if (!SecureSettingsPermission.isGranted(this)) {
            openAppToDevOptions()
            return
        }
        serviceScope.launch {
            val currentlyActive = runCatching { spec.isActive(repository) }.getOrDefault(false)
            runCatching { spec.setActive(repository, !currentlyActive) }
            refreshTile()
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    /** IO 디스패처(serviceScope)에서 호출되어야 함. */
    private suspend fun refreshTile() {
        Timber.d("### refreshTile")
        val hasPermission = SecureSettingsPermission.isGranted(this@BaseAdbTileService)
        val available = runCatching { spec.isAvailable(repository) }.getOrDefault(false)
        val active = hasPermission && runCatching { spec.isActive(repository) }.getOrDefault(false)
        withContext(Dispatchers.Main) {
            val tile = qsTile ?: return@withContext
            tile.label = spec.label
            tile.state = when {
                !available -> Tile.STATE_UNAVAILABLE
                active -> Tile.STATE_ACTIVE
                else -> Tile.STATE_INACTIVE
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tile.subtitle = when {
                    !available -> "Unavailable"
                    active -> "On"
                    else -> "Off"
                }
            }
            tile.updateTile()
        }
    }

    private fun openAppToDevOptions() {
        val intent = Intent(this, MainActivity::class.java).apply {
            putExtra(MainActivity.EXTRA_OPEN_DEV_OPTIONS, true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pendingIntent = PendingIntent.getActivity(
                this, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            startActivityAndCollapse(pendingIntent)
        } else {
            @Suppress("DEPRECATION", "StartActivityAndCollapseDeprecated")
            startActivityAndCollapse(intent)
        }
    }
}
