package com.example

import android.app.Application
import com.example.data.AnalyzedAppRepository
import com.example.data.AsiDatabase
import com.example.data.DeviceTelemetryProvider
import com.example.data.SettingsPreferences
import com.example.installer.IpaImportManager

class AsiApplication : Application() {

    val database: AsiDatabase by lazy {
        AsiDatabase.getInstance(this)
    }

    val repository: AnalyzedAppRepository by lazy {
        AnalyzedAppRepository(database.analyzedAppDao(), this)
    }

    val telemetryProvider: DeviceTelemetryProvider by lazy {
        DeviceTelemetryProvider(this)
    }

    val settingsPreferences: SettingsPreferences by lazy {
        SettingsPreferences(this)
    }

    val importManager: IpaImportManager by lazy {
        IpaImportManager(
            context = this,
            telemetryProvider = telemetryProvider,
            settingsPreferences = settingsPreferences
        )
    }
}
