package com.example

import android.app.Application
import com.example.data.local.PreferencesManager
import com.example.data.local.RysalDatabase
import com.example.data.media.NotificationHelper

class RysalApplication : Application() {
    lateinit var database: RysalDatabase
        private set
    lateinit var preferencesManager: PreferencesManager
        private set

    override fun onCreate() {
        super.onCreate()
        database = RysalDatabase.getInstance(this)
        preferencesManager = PreferencesManager(this)
        NotificationHelper.createChannels(this)
    }
}
