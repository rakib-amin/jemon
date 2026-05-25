package com.jemon.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.jemon.app.data.CompareResults
import com.jemon.app.data.JudgementWinner
import com.jemon.app.data.SearchHit
import com.jemon.app.data.VideoRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface CompareUiState {
    data object Loading : CompareUiState
    data class Loaded(
        val results: CompareResults,
        val submittedWinner: JudgementWinner? = null,
        val judgementCount: Int? = null,
        val submitInFlight: Boolean = false,
    ) : CompareUiState
    data class Error(val message: String) : CompareUiState
}

class CompareViewModel(
    private val repository: VideoRepository,
    private val videoId: String,
    private val startMs: Long,
    private val endMs: Long,
) : ViewModel() {

    private val _state = MutableStateFlow<CompareUiState>(CompareUiState.Loading)
    val state: StateFlow<CompareUiState> = _state.asStateFlow()

    init { load() }

    fun load() {
        _state.value = CompareUiState.Loading
        viewModelScope.launch {
            try {
                val results = repository.compareByClip(videoId, startMs, endMs, topK = 10)
                _state.value = CompareUiState.Loaded(results = results)
            } catch (t: Throwable) {
                _state.value = CompareUiState.Error(t.message ?: t.toString())
            }
        }
    }

    fun submitJudgement(winner: JudgementWinner) {
        val current = _state.value as? CompareUiState.Loaded ?: return
        if (current.submitInFlight) return
        _state.value = current.copy(submitInFlight = true)
        viewModelScope.launch {
            try {
                val count = repository.recordJudgement(
                    queryVideoId = current.results.queryVideoId,
                    queryStartMs = current.results.queryStartMs,
                    queryEndMs = current.results.queryEndMs,
                    winner = winner,
                    shownClipHits = current.results.clipHits.idsForLog(),
                    shownVjepaHits = current.results.vjepaHits.idsForLog(),
                )
                _state.update {
                    (it as? CompareUiState.Loaded)?.copy(
                        submittedWinner = winner,
                        judgementCount = count,
                        submitInFlight = false,
                    ) ?: it
                }
            } catch (t: Throwable) {
                _state.update {
                    (it as? CompareUiState.Loaded)?.copy(submitInFlight = false) ?: it
                }
            }
        }
    }

    private fun List<SearchHit>.idsForLog(): List<String> =
        map { "${it.videoId}:${it.segmentIndex}" }

    companion object {
        fun factory(
            repository: VideoRepository,
            videoId: String,
            startMs: Long,
            endMs: Long,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                CompareViewModel(repository, videoId, startMs, endMs) as T
        }
    }
}
