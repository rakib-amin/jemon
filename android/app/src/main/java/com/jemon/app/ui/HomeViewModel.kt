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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface LibraryState {
    data object Loading : LibraryState
    data class Loaded(val videos: List<Video>) : LibraryState
    data class Error(val message: String) : LibraryState
}

sealed interface SearchState {
    data object Idle : SearchState
    data object Loading : SearchState
    data class Loaded(val query: String, val hits: List<SearchHit>, val elapsedMs: Long) : SearchState
    data class Error(val message: String) : SearchState
}

data class HomeUi(
    val library: LibraryState = LibraryState.Loading,
    val search: SearchState = SearchState.Idle,
    val searchActive: Boolean = false,
)

class HomeViewModel(private val repository: VideoRepository) : ViewModel() {

    private val _state = MutableStateFlow(HomeUi())
    val state: StateFlow<HomeUi> = _state.asStateFlow()

    fun refreshLibrary() {
        viewModelScope.launch {
            _state.update { it.copy(library = LibraryState.Loading) }
            runCatching { repository.listVideos() }
                .onSuccess { vs -> _state.update { it.copy(library = LibraryState.Loaded(vs)) } }
                .onFailure { e -> _state.update { it.copy(library = LibraryState.Error(e.message ?: e.toString())) } }
        }
    }

    fun setSearchActive(active: Boolean) {
        _state.update { it.copy(searchActive = active) }
        if (!active) {
            _state.update { it.copy(search = SearchState.Idle) }
        }
    }

    fun search(query: String) {
        if (query.isBlank()) return
        viewModelScope.launch {
            _state.update { it.copy(search = SearchState.Loading) }
            val start = System.currentTimeMillis()
            runCatching { repository.search(query) }
                .onSuccess { r ->
                    _state.update {
                        it.copy(
                            search = SearchState.Loaded(
                                query = r.query,
                                hits = r.hits,
                                elapsedMs = System.currentTimeMillis() - start,
                            ),
                        )
                    }
                }
                .onFailure { e ->
                    _state.update { it.copy(search = SearchState.Error(e.message ?: e.toString())) }
                }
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
