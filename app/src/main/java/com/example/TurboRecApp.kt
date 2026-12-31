package com.example

import android.app.Application
import com.example.data.ClipRepository
import com.example.data.DeviceTelemetryProvider
import com.example.data.SettingsRepository

class AppContainer(application: Application) {
    val settingsRepository = SettingsRepository(application)
    val clipRepository = ClipRepository(application)
    val telemetryProvider = DeviceTelemetryProvider(application)
}

class TurboRecApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        // Immediately release thumbnail memory under RAM pressure (critical for 6GB RAM gaming)
        if (level >= TRIM_MEMORY_UI_HIDDEN || level >= TRIM_MEMORY_RUNNING_LOW) {
            container.clipRepository.clearThumbnailCache()
        }
    }
}
