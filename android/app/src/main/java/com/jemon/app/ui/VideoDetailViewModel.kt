package com.jemon.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.jemon.app.data.Segment
import com.jemon.app.data.Video
import com.jemon.app.data.VideoRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface VideoDetailState {
    data object Loading : VideoDetailState
    data class Loaded(val video: Video, val segments: List<Segment>) : VideoDetailState
    data class Error(val message: String) : VideoDetailState
}

class VideoDetailViewModel(
    private val repository: VideoRepository,
    private val videoId: String,
) : ViewModel() {

    private val _state = MutableStateFlow<VideoDetailState>(VideoDetailState.Loading)
    val state: StateFlow<VideoDetailState> = _state.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _state.value = VideoDetailState.Loading
            runCatching {
                val video = repository.getVideo(videoId)
                val segments = runCatching { repository.listSegments(videoId) }.getOrDefault(emptyList())
                video to segments
            }.onSuccess { (v, segs) ->
                _state.value = VideoDetailState.Loaded(v, segs)
            }.onFailure { e ->
                _state.value = VideoDetailState.Error(e.message ?: e.toString())
            }
        }
    }

    fun delete(onDone: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            val result = runCatching { repository.deleteVideo(videoId) }
            onDone(result)
        }
    }

    companion object {
        fun factory(repository: VideoRepository, videoId: String): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    VideoDetailViewModel(repository, videoId) as T
            }
    }
}
