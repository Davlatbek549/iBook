package com.example.dz

import android.app.Application
import android.content.pm.ApplicationInfo
import com.example.dz.core.di.billingModule
import com.example.dz.core.di.coreModule
import com.example.dz.core.di.platformModule
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin

class IBookApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        startKoin {
            androidContext(this@IBookApplication)
            // A debuggable build sells through the fake store; a release build sells nothing yet.
            val debuggable = applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
            modules(coreModule, platformModule, billingModule(useFakeStore = debuggable))
        }
    }
}
