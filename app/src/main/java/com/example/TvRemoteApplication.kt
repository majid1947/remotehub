package com.example

import android.app.Application
import com.example.data.ads.AdMobManager
import com.example.data.prefs.PreferencesStore
import com.example.data.tv.IrTransmitter
import com.example.data.tv.TvConnectionManager
import com.example.data.tv.TvDiscoveryManager

class AppContainer(application: Application) {
    val preferencesStore = PreferencesStore(application)
    val irTransmitter = IrTransmitter(application)
    val discoveryManager = TvDiscoveryManager(application, irTransmitter)
    val connectionManager = TvConnectionManager(irTransmitter)
    val adMobManager = AdMobManager(application)
}

class TvRemoteApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.adMobManager.initialize()
    }
}
