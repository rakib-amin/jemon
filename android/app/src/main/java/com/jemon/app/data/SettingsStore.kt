package com.jemon.app.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "jemon_settings")

class SettingsStore(private val context: Context) {

    val baseUrl: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[KEY_BASE_URL] ?: DEFAULT_BASE_URL
    }

    suspend fun setBaseUrl(value: String) {
        context.dataStore.edit { it[KEY_BASE_URL] = value }
    }

    companion object {
        // 10.0.2.2 is the Android emulator's loopback to the host machine.
        const val DEFAULT_BASE_URL: String = "http://10.0.2.2:8000"
        private val KEY_BASE_URL = stringPreferencesKey("base_url")
    }
}
