package com.jemon.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DockedSearchBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jemon.app.data.SearchHit
import com.jemon.app.data.Video
import com.jemon.app.data.VideoRepository
import com.jemon.app.ui.components.EmptyLibrary
import com.jemon.app.ui.components.InlineErrorBanner
import com.jemon.app.ui.components.MomentResultRow
import com.jemon.app.ui.components.MomentResultRowSkeleton
import com.jemon.app.ui.components.SectionHeader
import com.jemon.app.ui.components.ServerUnreachableScreen
import com.jemon.app.ui.components.VideoLibraryCard
import com.jemon.app.ui.components.VideoLibraryCardSkeleton
import com.jemon.app.ui.theme.JemonTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    repository: VideoRepository,
    onSettingsClick: () -> Unit,
    onVideoClick: (Video) -> Unit,
    onHitClick: (SearchHit) -> Unit,
    vm: HomeViewModel = viewModel(factory = HomeViewModel.factory(repository)),
) {
    val ui by vm.state.collectAsState()
    val sp = JemonTheme.spacing
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val listState = rememberLazyListState()
    val library = ui.library

    // FAB hides while user scrolls down.
    val fabVisible by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex == 0 || listState.firstVisibleItemScrollOffset == 0
        }
    }

    var showUploadSheet by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { vm.refreshLibrary() }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text("Jemon") },
                scrollBehavior = scrollBehavior,
                actions = {
                    IconButton(onClick = onSettingsClick) {
                        Icon(Icons.Filled.Settings, contentDescription = "Settings")
                    }
                },
            )
        },
        floatingActionButton = {
            AnimatedVisibility(
                visible = fabVisible,
                enter = fadeIn(tween(JemonTheme.motion.fabHideMs)),
                exit = fadeOut(tween(JemonTheme.motion.fabHideMs)),
            ) {
                ExtendedFloatingActionButton(
                    onClick = { showUploadSheet = true },
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = { Text("Upload") },
                )
            }
        },
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            SearchSurface(
                searchActive = ui.searchActive,
                searchState = ui.search,
                onActiveChange = vm::setSearchActive,
                onSearch = vm::search,
                onHitClick = onHitClick,
                modifier = Modifier.fillMaxWidth(),
            )

            when (library) {
                is LibraryState.Loading -> LibrarySkeleton()
                is LibraryState.Error -> {
                    Spacer(Modifier.height(sp.md))
                    ServerUnreachableScreen(
                        detail = library.message,
                        onRetry = vm::refreshLibrary,
                        onSettings = onSettingsClick,
                    )
                }
                is LibraryState.Loaded -> {
                    if (library.videos.isEmpty()) {
                        EmptyLibrary(onUpload = { showUploadSheet = true })
                    } else {
                        LibraryList(
                            videos = library.videos,
                            onVideoClick = onVideoClick,
                            listState = listState,
                        )
                    }
                }
            }
        }

        if (showUploadSheet) {
            UploadSheet(
                repository = repository,
                onDismiss = {
                    showUploadSheet = false
                    vm.refreshLibrary()
                },
                onSearchNow = {
                    showUploadSheet = false
                    vm.refreshLibrary()
                    vm.setSearchActive(true)
                },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchSurface(
    searchActive: Boolean,
    searchState: SearchState,
    onActiveChange: (Boolean) -> Unit,
    onSearch: (String) -> Unit,
    onHitClick: (SearchHit) -> Unit,
    modifier: Modifier = Modifier,
) {
    val sp = JemonTheme.spacing
    var query by remember { mutableStateOf("") }

    DockedSearchBar(
        query = query,
        onQueryChange = { query = it },
        onSearch = {
            onSearch(query.trim())
        },
        active = searchActive,
        onActiveChange = onActiveChange,
        modifier = modifier.padding(horizontal = sp.md, vertical = sp.sm),
        placeholder = { Text("Search your videos…") },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = {
                    query = ""
                    onActiveChange(false)
                }) {
                    Icon(Icons.Filled.Clear, contentDescription = "Clear search")
                }
            }
        },
    ) {
        SearchResultsContent(state = searchState, onHitClick = onHitClick)
    }
}

@Composable
private fun SearchResultsContent(
    state: SearchState,
    onHitClick: (SearchHit) -> Unit,
) {
    val sp = JemonTheme.spacing
    when (state) {
        SearchState.Idle -> {
            Text(
                "Try \"dog catching a ball\"",
                modifier = Modifier.padding(sp.md),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        SearchState.Loading -> {
            LazyColumn(contentPadding = PaddingValues(vertical = sp.sm)) {
                items(5) { MomentResultRowSkeleton() }
            }
        }
        is SearchState.Error -> {
            InlineErrorBanner(
                message = "Search failed: ${state.message}",
                modifier = Modifier.padding(sp.md),
            )
        }
        is SearchState.Loaded -> {
            if (state.hits.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(sp.lg),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "No moments found for \"${state.query}\". Try rephrasing.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                LazyColumn(contentPadding = PaddingValues(vertical = sp.sm)) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = sp.md, vertical = sp.sm)
                                .semantics { liveRegion = LiveRegionMode.Polite },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "${state.hits.size} moments",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.weight(1f))
                            Text(
                                "${state.elapsedMs} ms",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    items(state.hits, key = { "${it.videoId}:${it.segmentIndex}" }) { hit ->
                        MomentResultRow(hit = hit, onClick = { onHitClick(hit) })
                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.outline,
                            modifier = Modifier.padding(start = sp.md + 80.dp + sp.md),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryList(
    videos: List<Video>,
    onVideoClick: (Video) -> Unit,
    listState: androidx.compose.foundation.lazy.LazyListState,
) {
    val sp = JemonTheme.spacing
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = sp.md, vertical = sp.sm),
        verticalArrangement = Arrangement.spacedBy(sp.sm),
    ) {
        item {
            SectionHeader("Library", count = videos.size)
        }
        items(videos, key = { it.id }) { v ->
            VideoLibraryCard(video = v, onClick = { onVideoClick(v) })
        }
        item { Spacer(Modifier.height(sp.xxl)) }   // FAB clearance
    }
}

@Composable
private fun LibrarySkeleton() {
    val sp = JemonTheme.spacing
    LazyColumn(
        contentPadding = PaddingValues(horizontal = sp.md, vertical = sp.sm),
        verticalArrangement = Arrangement.spacedBy(sp.sm),
    ) {
        items(3) { VideoLibraryCardSkeleton() }
    }
}
