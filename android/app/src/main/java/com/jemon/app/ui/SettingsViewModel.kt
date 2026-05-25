package com.jemon.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.jemon.app.data.SettingsStore
import com.jemon.app.data.VideoRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class PingState { Idle, Pinging, Reachable, Unreachable }

class SettingsViewModel(
    private val settingsStore: SettingsStore,
    private val repository: VideoRepository,
) : ViewModel() {

    val baseUrl: StateFlow<String> = settingsStore.baseUrl
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SettingsStore.DEFAULT_BASE_URL)

    private val _ping = MutableStateFlow(PingState.Idle)
    val ping: StateFlow<PingState> = _ping.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private var saveJob: Job? = null
    private var pingJob: Job? = null

    /** Save on a debounce. Cancels in-flight save when input changes again. */
    fun onUrlInputChanged(value: String) {
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(600)
            settingsStore.setBaseUrl(value.trim())
            ping()
        }
    }

    /** Save immediately. Use on IME Done. */
    fun saveNow(value: String) {
        saveJob?.cancel()
        viewModelScope.launch {
            settingsStore.setBaseUrl(value.trim())
            ping()
        }
    }

    fun ping() {
        pingJob?.cancel()
        pingJob = viewModelScope.launch {
            _ping.value = PingState.Pinging
            _error.value = null
            runCatching { repository.health() }
                .onSuccess { _ping.value = PingState.Reachable }
                .onFailure {
                    _ping.value = PingState.Unreachable
                    _error.value = it.message ?: it.toString()
                }
        }
    }

    fun clearError() { _error.value = null }

    companion object {
        fun factory(settingsStore: SettingsStore, repository: VideoRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    SettingsViewModel(settingsStore, repository) as T
            }
    }
}
