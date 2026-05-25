package com.jemon.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.SubcomposeAsyncImage
import com.jemon.app.data.Segment
import com.jemon.app.data.Video
import com.jemon.app.data.VideoRepository
import com.jemon.app.ui.components.HeroThumbnailSkeleton
import com.jemon.app.ui.components.SectionHeader
import com.jemon.app.ui.components.SegmentRow
import com.jemon.app.ui.components.SegmentRowSkeleton
import com.jemon.app.ui.components.ServerUnreachableScreen
import com.jemon.app.ui.theme.JemonTheme
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoDetailScreen(
    videoId: String,
    repository: VideoRepository,
    onBack: () -> Unit,
    onPlaySegment: (Segment, Video) -> Unit,
    onPlayFromStart: (Video) -> Unit,
    onCompareSegment: (Segment) -> Unit,
    onDeleted: () -> Unit,
    vm: VideoDetailViewModel = viewModel(
        factory = VideoDetailViewModel.factory(repository, videoId),
        key = videoId,
    ),
) {
    val state by vm.state.collectAsState()
    val sp = JemonTheme.spacing
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var menuOpen by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val title = (state as? VideoDetailState.Loaded)?.video?.filename ?: ""

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (state is VideoDetailState.Loaded) {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "More")
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text("Delete video") },
                                onClick = {
                                    menuOpen = false
                                    confirmDelete = true
                                },
                            )
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        when (val s = state) {
            VideoDetailState.Loading -> LoadingDetail(padding)
            is VideoDetailState.Error -> ServerUnreachableScreen(
                detail = s.message,
                onRetry = vm::load,
                onSettings = onBack,
                modifier = Modifier.padding(padding),
            )
            is VideoDetailState.Loaded -> LoadedDetail(
                video = s.video,
                segments = s.segments,
                onPlaySegment = { onPlaySegment(it, s.video) },
                onCompareSegment = onCompareSegment,
                onPlayFromStart = { onPlayFromStart(s.video) },
                contentPadding = padding,
            )
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete video?") },
            text = { Text("This removes the video and all indexed segments. It can't be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    vm.delete { result ->
                        result.onSuccess { onDeleted() }
                            .onFailure { e ->
                                scope.launch {
                                    snackbar.showSnackbar("Delete failed: ${e.message ?: e.toString()}")
                                }
                            }
                    }
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun LoadingDetail(padding: PaddingValues) {
    val sp = JemonTheme.spacing
    Column(modifier = Modifier.padding(padding).fillMaxSize()) {
        HeroThumbnailSkeleton()
        Spacer(Modifier.height(sp.md))
        repeat(4) { SegmentRowSkeleton() }
    }
}

@Composable
private fun LoadedDetail(
    video: Video,
    segments: List<Segment>,
    onPlaySegment: (Segment) -> Unit,
    onCompareSegment: (Segment) -> Unit,
    onPlayFromStart: () -> Unit,
    contentPadding: PaddingValues,
) {
    val sp = JemonTheme.spacing
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding),
        contentPadding = PaddingValues(bottom = sp.xxl),
    ) {
        item { HeroBlock(video = video, onPlay = onPlayFromStart) }
        item { VideoMetaRow(video = video) }
        item {
            SectionHeader(
                title = "Segments",
                count = segments.size,
                modifier = Modifier.padding(top = sp.lg, bottom = sp.sm),
            )
        }
        if (segments.isEmpty()) {
            item {
                Text(
                    "No segments indexed yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = sp.md, vertical = sp.md),
                )
            }
        } else {
            items(segments, key = { it.segmentIndex }) { segment ->
                SegmentRow(
                    segment = segment,
                    onClick = { onPlaySegment(segment) },
                    onCompare = { onCompareSegment(segment) },
                )
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.padding(start = sp.md + 72.dp + sp.md),
                )
            }
        }
    }
}

@Composable
private fun HeroBlock(video: Video, onPlay: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(220.dp),
        contentAlignment = Alignment.BottomEnd,
    ) {
        if (video.thumbnailUrl != null) {
            SubcomposeAsyncImage(
                model = video.thumbnailUrl,
                contentDescription = "${video.filename} thumbnail",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                loading = { HeroThumbnailSkeleton() },
                error = {
                    Box(modifier = Modifier.fillMaxSize().background(scheme.surfaceVariant))
                },
            )
        } else {
            Box(modifier = Modifier.fillMaxSize().background(scheme.surfaceVariant))
        }
        // Bottom scrim
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(80.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, scheme.background.copy(alpha = 0.85f)),
                    ),
                ),
        )
        Surface(
            color = scheme.background.copy(alpha = 0.8f),
            shape = MaterialTheme.shapes.extraSmall,
            modifier = Modifier.padding(12.dp),
        ) {
            Text(
                formatDuration(video.durationSeconds),
                style = MaterialTheme.typography.labelMedium,
                color = scheme.onSurface,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun VideoMetaRow(video: Video) {
    val sp = JemonTheme.spacing
    Column(
        modifier = Modifier.padding(horizontal = sp.md, vertical = sp.md),
        verticalArrangement = Arrangement.spacedBy(sp.xs),
    ) {
        Text(video.filename, style = MaterialTheme.typography.titleMedium)
        Text(
            "${formatCreatedAt(video.createdAt)} · ${formatFileSize(video.sizeBytes)} · ${video.segmentCount} segments",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
