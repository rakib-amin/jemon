package com.jemon.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.jemon.app.data.SearchHit
import com.jemon.app.data.Video
import com.jemon.app.data.VideoRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface HomeUiState {
    data object Loading : HomeUiState
    data class Error(val message: String) : HomeUiState
    data class Loaded(
        val videos: List<Video> = emptyList(),
        val hits: List<SearchHit> = emptyList(),
        val lastQuery: String = "",
    ) : HomeUiState
}

class HomeViewModel(private val repository: VideoRepository) : ViewModel() {

    private val _state = MutableStateFlow<HomeUiState>(HomeUiState.Loading)
    val state: StateFlow<HomeUiState> = _state.asStateFlow()

    fun refreshVideos() {
        viewModelScope.launch {
            _state.value = HomeUiState.Loading
            runCatching { repository.listVideos() }
                .onSuccess { vs -> _state.value = HomeUiState.Loaded(videos = vs) }
                .onFailure { e -> _state.value = HomeUiState.Error(e.message ?: e.toString()) }
        }
    }

    fun search(query: String) {
        viewModelScope.launch {
            val current = (_state.value as? HomeUiState.Loaded) ?: HomeUiState.Loaded()
            _state.value = current.copy(lastQuery = query)
            runCatching { repository.search(query) }
                .onSuccess { r ->
                    _state.value = HomeUiState.Loaded(
                        videos = current.videos,
                        hits = r.hits,
                        lastQuery = query,
                    )
                }
                .onFailure { e -> _state.value = HomeUiState.Error(e.message ?: e.toString()) }
        }
    }

    companion object {
        fun factory(repository: VideoRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    HomeViewModel(repository) as T
            }
    }
}
