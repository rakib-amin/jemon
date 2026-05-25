package com.jemon.app.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.jemon.app.data.UploadProgress
import com.jemon.app.data.VideoRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

sealed interface UploadUiState {
    data object Idle : UploadUiState
    data class Working(val label: String) : UploadUiState
    data class Done(val videoId: String, val segmentCount: Int) : UploadUiState
    data class Failed(val message: String) : UploadUiState
}

class UploadViewModel(private val repository: VideoRepository) : ViewModel() {

    private val _state = MutableStateFlow<UploadUiState>(UploadUiState.Idle)
    val state: StateFlow<UploadUiState> = _state.asStateFlow()

    private var uploadJob: Job? = null

    fun start(uri: Uri, displayName: String, mimeType: String) {
        uploadJob?.cancel()
        uploadJob = viewModelScope.launch {
            try {
                repository.upload(uri, displayName, mimeType)
                    .onEach { _state.value = it.toUi() }
                    .catch { _state.value = UploadUiState.Failed(it.message ?: it.toString()) }
                    .collect { /* state updates above */ }
            } catch (e: Throwable) {
                _state.value = UploadUiState.Failed(e.message ?: e.toString())
            }
        }
    }

    /** Cancel any in-flight upload and clear state. Call when the sheet is dismissed
     *  so the next time it opens it starts fresh at the picker. */
    fun reset() {
        uploadJob?.cancel()
        uploadJob = null
        _state.value = UploadUiState.Idle
    }

    private fun UploadProgress.toUi(): UploadUiState = when (this) {
        UploadProgress.Preparing -> UploadUiState.Working("Preparing…")
        UploadProgress.Uploading -> UploadUiState.Working("Uploading…")
        is UploadProgress.Queued -> UploadUiState.Working("Queued for indexing")
        is UploadProgress.Indexing -> UploadUiState.Working("Indexing video…")
        is UploadProgress.Ready -> UploadUiState.Done(videoId, segmentCount)
        is UploadProgress.Failed -> UploadUiState.Failed(message)
    }

    companion object {
        fun factory(repository: VideoRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    UploadViewModel(repository) as T
            }
    }
}
