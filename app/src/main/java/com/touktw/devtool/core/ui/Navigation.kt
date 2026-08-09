package com.touktw.devtool.core.ui

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.touktw.devtool.feature.deviceinfo.AppDetailScreen
import com.touktw.devtool.feature.deviceinfo.DeviceInfoScreen
import com.touktw.devtool.feature.deviceinfo.InstalledAppsScreen
import com.touktw.devtool.feature.devoptions.DevOptionsScreen
import com.touktw.devtool.feature.encoding.EncodingDetailScreen
import com.touktw.devtool.feature.encoding.EncodingListScreen
import com.touktw.devtool.feature.encoding.EncodingToolId
import com.touktw.devtool.feature.home.HomeScreen
import com.touktw.devtool.feature.intents.DeepLinkTesterScreen
import com.touktw.devtool.feature.librarysearch.LibrarySearchScreen
import com.touktw.devtool.feature.logcat.LogcatScreen
import com.touktw.devtool.feature.network.QrGenerateScreen
import com.touktw.devtool.feature.network.QrScanScreen
import com.touktw.devtool.feature.quicklaunch.AddQuickLaunchScreen
import com.touktw.devtool.feature.quicklaunch.QuickLaunchScreen
import kotlinx.serialization.Serializable

@Serializable
data object HomeKey : NavKey

@Serializable
data object EncodingListKey : NavKey

@Serializable
data class EncodingDetailKey(val toolId: EncodingToolId) : NavKey

@Serializable
data object DeviceSpecKey : NavKey

@Serializable
data object InstalledAppsKey : NavKey

@Serializable
data class AppDetailKey(val packageName: String) : NavKey


@Serializable
data object QrGenerateKey : NavKey

@Serializable
data object QrScanKey : NavKey

@Serializable
data object DevOptionsKey : NavKey

@Serializable
data object QuickLaunchKey : NavKey

@Serializable
data object AddQuickLaunchKey : NavKey

@Serializable
data object LogcatKey : NavKey

@Serializable
data object DeepLinkTesterKey : NavKey

@Serializable
data object LibrarySearchKey : NavKey

@Serializable
data object UpdateInfoKey : NavKey

@Composable
fun DevToolNavDisplay(startDestination: NavKey = HomeKey) {
    val backStack = rememberNavBackStack(startDestination)

    NavDisplay(
        backStack = backStack,
        onBack = { backStack.removeLastOrNull() },
        entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator(),
            rememberViewModelStoreNavEntryDecorator(),
        ),
        entryProvider = entryProvider {
            entry<HomeKey> {
                HomeScreen(navigate = { key -> backStack.add(key) })
            }
            entry<EncodingListKey> {
                EncodingListScreen(onToolClick = { tool -> backStack.add(EncodingDetailKey(tool)) })
            }
            entry<EncodingDetailKey> { key ->
                EncodingDetailScreen(key.toolId)
            }
            entry<DeviceSpecKey> { DeviceInfoScreen() }
            entry<InstalledAppsKey> {
                InstalledAppsScreen(onAppClick = { pkg -> backStack.add(AppDetailKey(pkg)) })
            }
            entry<AppDetailKey> { key ->
                AppDetailScreen(key.packageName)
            }
            entry<QrGenerateKey> { QrGenerateScreen() }
            entry<QrScanKey> { QrScanScreen() }
            entry<DevOptionsKey> { DevOptionsScreen() }
            entry<LogcatKey> { LogcatScreen() }
            entry<DeepLinkTesterKey> { DeepLinkTesterScreen() }
            entry<LibrarySearchKey> { LibrarySearchScreen() }
            entry<AddQuickLaunchKey> { AddQuickLaunchScreen() }
            entry<QuickLaunchKey> { QuickLaunchScreen(onAddClick = { backStack.add(AddQuickLaunchKey) }) }
            // Each feature task appends its own NavKey declaration(s) above,
            // and its own entry<...> { ... } line inside this block.
            entry<UpdateInfoKey> {}
        }
    )
}
