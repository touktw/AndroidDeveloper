package com.touktw.devtool.core.di

import android.net.ConnectivityManager
import androidx.room.Room
import com.touktw.devtool.core.theme.ThemeController
import com.touktw.devtool.core.theme.ThemePreferenceStore
import com.touktw.devtool.feature.deviceinfo.AndroidDeviceInfoProvider
import com.touktw.devtool.feature.deviceinfo.AndroidInstalledAppsProvider
import com.touktw.devtool.feature.deviceinfo.AppDetailViewModel
import com.touktw.devtool.feature.deviceinfo.DeviceInfoProvider
import com.touktw.devtool.feature.deviceinfo.DeviceInfoViewModel
import com.touktw.devtool.feature.deviceinfo.InstalledAppsProvider
import com.touktw.devtool.feature.deviceinfo.InstalledAppsViewModel
import com.touktw.devtool.feature.devoptions.AdbSettingsRepository
import com.touktw.devtool.feature.devoptions.AndroidAdbSettingsRepository
import com.touktw.devtool.feature.devoptions.DevOptionsViewModel
import com.touktw.devtool.feature.devoptions.SecureSettingsPermission
import com.touktw.devtool.feature.home.HomeToolOrderStore
import com.touktw.devtool.feature.home.HomeViewModel
import com.touktw.devtool.feature.home.UpdateRepository
import com.touktw.devtool.feature.home.UpdateRepositoryImpl
import com.touktw.devtool.feature.intents.DeepLinkTesterViewModel
import com.touktw.devtool.feature.intents.IntentHistoryStore
import com.touktw.devtool.feature.librarysearch.GoogleMavenApi
import com.touktw.devtool.feature.librarysearch.LibrarySearchDatabase
import com.touktw.devtool.feature.librarysearch.LibrarySearchRepository
import com.touktw.devtool.feature.librarysearch.LibrarySearchViewModel
import com.touktw.devtool.feature.librarysearch.MavenCentralApi
import com.touktw.devtool.feature.logcat.AndroidLogcatReader
import com.touktw.devtool.feature.logcat.LogcatPermission
import com.touktw.devtool.feature.logcat.LogcatReader
import com.touktw.devtool.feature.logcat.LogcatViewModel
import com.touktw.devtool.feature.logcat.PackageNameResolver
import com.touktw.devtool.feature.logcat.ProcCmdlinePackageNameResolver
import com.touktw.devtool.feature.quicklaunch.AddQuickLaunchViewModel
import com.touktw.devtool.feature.quicklaunch.AndroidQuickLaunchAppFilter
import com.touktw.devtool.feature.quicklaunch.AppLaunchCountStore
import com.touktw.devtool.feature.quicklaunch.DebugOffOnLaunchStore
import com.touktw.devtool.feature.quicklaunch.PinnedAppsStore
import com.touktw.devtool.feature.quicklaunch.QuickLaunchAppFilter
import com.touktw.devtool.feature.quicklaunch.QuickLaunchViewModel
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

private const val NETWORK_TIMEOUT_MS = 15_000L

val appModule = module {
    // Each feature task appends its own bindings here.
    single { ThemePreferenceStore(androidContext()) }
    single { ThemeController(get()) }
    single<AdbSettingsRepository> { AndroidAdbSettingsRepository(androidContext().contentResolver) }
    viewModel {
        DevOptionsViewModel(
            repository = get(),
            hasPermission = {
                SecureSettingsPermission.isGranted(androidContext())
            }
        )
    }
    single<DeviceInfoProvider> {
        AndroidDeviceInfoProvider(
            context = androidContext(),
            connectivityManager = androidContext().getSystemService(ConnectivityManager::class.java)
        )
    }
    viewModel { DeviceInfoViewModel(get()) }
    single<InstalledAppsProvider> { AndroidInstalledAppsProvider(androidContext().packageManager) }
    viewModel { InstalledAppsViewModel(get()) }
    viewModel { (packageName: String) -> AppDetailViewModel(packageName, get()) }
    single<LogcatReader> { AndroidLogcatReader() }
    single<PackageNameResolver> { ProcCmdlinePackageNameResolver() }
    viewModel {
        LogcatViewModel(
            reader = get(),
            packageNameResolver = get(),
            hasPermission = { LogcatPermission.isGranted(androidContext()) },
        )
    }
    single { HomeToolOrderStore(androidContext()) }
    single<QuickLaunchAppFilter> { AndroidQuickLaunchAppFilter(androidContext().packageManager) }
    single { AppLaunchCountStore(androidContext()) }
    single { PinnedAppsStore(androidContext()) }
    single { DebugOffOnLaunchStore(androidContext()) }
    viewModel {
        AddQuickLaunchViewModel(
            installedAppsProvider = get(),
            appFilter = get(),
            launchCountStore = get(),
            pinnedAppsStore = get(),
            debugOffOnLaunchStore = get(),
            adbSettingsRepository = get(),
            hasAdbPermission = {
                SecureSettingsPermission.isGranted(androidContext())
            }
        )
    }
    viewModel {
        QuickLaunchViewModel(
            installedAppsProvider = get(),
            appFilter = get(),
            launchCountStore = get(),
            pinnedAppsStore = get(),
            debugOffOnLaunchStore = get(),
            adbSettingsRepository = get(),
            hasAdbPermission = {
                SecureSettingsPermission.isGranted(androidContext())
            }
        )
    }
    single { IntentHistoryStore(androidContext()) }
    viewModel { DeepLinkTesterViewModel(get()) }
    single {
        HttpClient(OkHttp) {
            // 기본값(false)이면 4xx/5xx 응답도 "성공"으로 취급돼 오류 페이지 본문이 그대로
            // 파서에 넘어가고, 결과적으로 빈 인덱스가 정상 동기화로 캐시에 박힌다.
            expectSuccess = true
            install(HttpTimeout) {
                requestTimeoutMillis = NETWORK_TIMEOUT_MS
                connectTimeoutMillis = NETWORK_TIMEOUT_MS
                socketTimeoutMillis = NETWORK_TIMEOUT_MS
            }
            install(ContentNegotiation) {
                json(Json { ignoreUnknownKeys = true })
            }
        }
    }
    single {
        Room.databaseBuilder(androidContext(), LibrarySearchDatabase::class.java, "library_search.db")
            // 이 DB는 전부 네트워크에서 다시 만들 수 있는 캐시(검색 결과/인덱스 메타)라
            // 사용자 데이터가 없다. 스키마 버전이 올라가면 마이그레이션 대신 그냥 새로 만든다.
            .fallbackToDestructiveMigration(dropAllTables = true)
            .build()
    }
    single { get<LibrarySearchDatabase>().libraryDao() }
    single { get<LibrarySearchDatabase>().googleMavenGroupDao() }
    single { get<LibrarySearchDatabase>().syncMetaDao() }
    single { MavenCentralApi(get()) }
    single { GoogleMavenApi(get()) }
    single {
        LibrarySearchRepository(
            mavenCentralApi = get(),
            googleMavenApi = get(),
            libraryDao = get(),
            groupDao = get(),
            syncMetaDao = get(),
        )
    }
    viewModel { LibrarySearchViewModel(get()) }
    single<UpdateRepository> { UpdateRepositoryImpl(androidContext()) }
    viewModel { HomeViewModel(get()) }
}
