package com.jemon.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.jemon.app.data.JobStatus
import com.jemon.app.data.SearchHit
import com.jemon.app.data.VideoRepository

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    repository: VideoRepository,
    onUploadClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onHitClick: (SearchHit) -> Unit,
    vm: HomeViewModel = viewModel(factory = HomeViewModel.factory(repository)),
) {
    val state by vm.state.collectAsState()
    var query by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) { vm.refreshVideos() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Jemon") },
                actions = {
                    IconButton(onClick = onSettingsClick) {
                        Icon(Icons.Filled.Settings, contentDescription = "Settings")
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onUploadClick) {
                Icon(Icons.Filled.Upload, contentDescription = "Upload")
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search moments…") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            Row {
                androidx.compose.material3.TextButton(onClick = {
                    if (query.isNotBlank()) vm.search(query)
                }) { Text("Search") }
                Spacer(Modifier.size(16.dp))
                androidx.compose.material3.TextButton(onClick = { vm.refreshVideos() }) {
                    Text("Refresh")
                }
            }

            when (val s = state) {
                is HomeUiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                is HomeUiState.Error -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Error: ${s.message}", color = MaterialTheme.colorScheme.error)
                }
                is HomeUiState.Loaded -> {
                    if (s.hits.isNotEmpty()) {
                        Text("Results for \"${s.lastQuery}\"", fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(8.dp))
                        HitsList(hits = s.hits, onHitClick = onHitClick)
                    } else {
                        Text("Library", fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(8.dp))
                        VideoList(videos = s.videos)
                    }
                }
            }
        }
    }
}

@Composable
private fun HitsList(hits: List<SearchHit>, onHitClick: (SearchHit) -> Unit) {
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(vertical = 4.dp),
    ) {
        items(hits, key = { "${it.videoId}:${it.segmentIndex}" }) { hit ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                onClick = { onHitClick(hit) },
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (hit.thumbnailUrl != null) {
                        AsyncImage(
                            model = hit.thumbnailUrl,
                            contentDescription = null,
                            modifier = Modifier.size(64.dp),
                        )
                        Spacer(Modifier.size(12.dp))
                    }
                    Column {
                        Text(
                            "Segment ${hit.segmentIndex} · ${formatTime(hit.startMs)}–${formatTime(hit.endMs)}",
                            fontWeight = FontWeight.Medium,
                        )
                        Text("Score ${"%.3f".format(hit.score)}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoList(videos: List<com.jemon.app.data.Video>) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(videos, key = { it.id }) { v ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (v.thumbnailUrl != null) {
                        AsyncImage(
                            model = v.thumbnailUrl,
                            contentDescription = null,
                            modifier = Modifier.size(64.dp),
                        )
                        Spacer(Modifier.size(12.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(v.filename, fontWeight = FontWeight.Medium)
                        Text(
                            "${statusLabel(v.status)} · ${v.segmentCount} segments",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        if (v.errorMessage != null) {
                            Text(v.errorMessage, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}

private fun statusLabel(s: JobStatus): String = when (s) {
    JobStatus.PENDING -> "Pending"
    JobStatus.PROCESSING -> "Indexing…"
    JobStatus.READY -> "Ready"
    JobStatus.FAILED -> "Failed"
    JobStatus.UNKNOWN -> "Unknown"
}

internal fun formatTime(ms: Long): String {
    val totalSeconds = ms / 1000
    val m = totalSeconds / 60
    val s = totalSeconds % 60
    return "%d:%02d".format(m, s)
}
