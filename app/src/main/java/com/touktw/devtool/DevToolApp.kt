package com.touktw.devtool

import android.app.Application
import com.touktw.devtool.core.di.appModule
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import timber.log.Timber

class DevToolApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Timber.plant(Timber.DebugTree())
        startKoin {
            androidContext(this@DevToolApp)
            modules(appModule)
        }
    }
}
