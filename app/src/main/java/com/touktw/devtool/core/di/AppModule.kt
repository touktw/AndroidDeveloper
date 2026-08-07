package com.touktw.devtool.core.di

import android.net.ConnectivityManager
import com.touktw.devtool.feature.deviceinfo.AndroidDeviceInfoProvider
import com.touktw.devtool.feature.deviceinfo.AndroidInstalledAppsProvider
import com.touktw.devtool.feature.deviceinfo.DeviceInfoProvider
import com.touktw.devtool.feature.deviceinfo.DeviceInfoViewModel
import com.touktw.devtool.feature.deviceinfo.InstalledAppsProvider
import com.touktw.devtool.feature.deviceinfo.InstalledAppsViewModel
import com.touktw.devtool.feature.devoptions.AdbSettingsRepository
import com.touktw.devtool.feature.devoptions.AndroidAdbSettingsRepository
import com.touktw.devtool.feature.devoptions.DevOptionsViewModel
import com.touktw.devtool.feature.devoptions.SecureSettingsPermission
import com.touktw.devtool.feature.home.HomeToolOrderStore
import com.touktw.devtool.feature.network.AndroidNetworkStatusProvider
import com.touktw.devtool.feature.network.NetworkStatusProvider
import com.touktw.devtool.feature.network.NetworkStatusViewModel
import org.koin.android.ext.koin.androidApplication
import org.koin.android.ext.koin.androidContext
import org.koin.androidx.viewmodel.dsl.viewModel
import org.koin.dsl.module

val appModule = module {
    // Each feature task appends its own bindings here.
    single<AdbSettingsRepository> { AndroidAdbSettingsRepository(androidApplication().contentResolver) }
    viewModel {
        DevOptionsViewModel(
            repository = get(),
            hasPermission = {
                SecureSettingsPermission.isGranted(androidApplication())
            }
        )
    }
    single<DeviceInfoProvider> { AndroidDeviceInfoProvider(androidContext()) }
    viewModel { DeviceInfoViewModel(get()) }
    single<InstalledAppsProvider> { AndroidInstalledAppsProvider(androidContext().packageManager) }
    viewModel { InstalledAppsViewModel(get()) }
    single<NetworkStatusProvider> {
        AndroidNetworkStatusProvider(androidContext().getSystemService(ConnectivityManager::class.java))
    }
    viewModel { NetworkStatusViewModel(get()) }
    single { HomeToolOrderStore(androidContext()) }
}
