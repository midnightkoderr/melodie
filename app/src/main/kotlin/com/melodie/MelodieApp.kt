package com.melodie

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Holds the two objects that the UI and the playback service share. */
class MelodieApp : Application() {
    lateinit var repository: SettingsRepository
        private set
    val playback = PlaybackController(this)

    override fun onCreate() {
        super.onCreate()
        repository = SettingsRepository(this, CoroutineScope(SupervisorJob() + Dispatchers.Default))
    }
}
