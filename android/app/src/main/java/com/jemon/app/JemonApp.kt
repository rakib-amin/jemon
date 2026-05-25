package com.jemon.app

import android.app.Application
import com.jemon.app.data.SettingsStore
import com.jemon.app.data.VideoRepository
import com.jemon.app.network.ApiClientFactory

class JemonApp : Application() {

    val settingsStore by lazy { SettingsStore(applicationContext) }

    val apiClientFactory by lazy { ApiClientFactory() }

    val repository by lazy {
        VideoRepository(
            settingsStore = settingsStore,
            apiFactory = apiClientFactory,
            contentResolver = contentResolver,
        )
    }
}
