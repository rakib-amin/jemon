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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jemon.app.data.CompareResults
import com.jemon.app.data.JudgementWinner
import com.jemon.app.data.SearchHit
import com.jemon.app.data.VideoRepository
import com.jemon.app.ui.components.InlineErrorBanner
import com.jemon.app.ui.components.MomentResultRow
import com.jemon.app.ui.components.SectionHeader
import com.jemon.app.ui.theme.JemonTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompareScreen(
    videoId: String,
    startMs: Long,
    endMs: Long,
    repository: VideoRepository,
    onBack: () -> Unit,
    onHitClick: (SearchHit) -> Unit,
    vm: CompareViewModel = viewModel(
        factory = CompareViewModel.factory(repository, videoId, startMs, endMs),
        key = "$videoId:$startMs:$endMs",
    ),
) {
    val ui by vm.state.collectAsState()
    val sp = JemonTheme.spacing

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Compare moments") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
        bottomBar = {
            val loaded = ui as? CompareUiState.Loaded
            if (loaded != null && loaded.results.vjepaAvailable) {
                JudgementBar(
                    submitted = loaded.submittedWinner,
                    inFlight = loaded.submitInFlight,
                    judgementCount = loaded.judgementCount,
                    onPick = vm::submitJudgement,
                )
            }
        },
    ) { padding ->
        when (val state = ui) {
            CompareUiState.Loading -> LoadingBlock(padding)
            is CompareUiState.Error -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(sp.md),
            ) {
                InlineErrorBanner(
                    message = "Could not load comparison: ${state.message}",
                )
            }
            is CompareUiState.Loaded -> LoadedBlock(
                results = state.results,
                onHitClick = onHitClick,
                contentPadding = padding,
            )
        }
    }
}

@Composable
private fun LoadingBlock(padding: PaddingValues) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator()
    }
}

@Composable
private fun LoadedBlock(
    results: CompareResults,
    onHitClick: (SearchHit) -> Unit,
    contentPadding: PaddingValues,
) {
    val sp = JemonTheme.spacing
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding),
        contentPadding = PaddingValues(bottom = sp.xxl),
    ) {
        item {
            QueryHeader(
                startMs = results.queryStartMs,
                endMs = results.queryEndMs,
                vjepaAvailable = results.vjepaAvailable,
            )
        }

        item {
            SectionHeader(
                title = "CLIP",
                count = results.clipHits.size,
                modifier = Modifier.padding(top = sp.md, bottom = sp.xs),
            )
        }
        if (results.clipHits.isEmpty()) {
            item { EmptyHits("No CLIP matches.") }
        } else {
            items(results.clipHits, key = { "clip:${it.videoId}:${it.segmentIndex}" }) { hit ->
                MomentResultRow(hit = hit, onClick = { onHitClick(hit) })
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.padding(start = sp.md + 80.dp + sp.md),
                )
            }
        }

        item {
            SectionHeader(
                title = "V-JEPA",
                count = results.vjepaHits.size,
                modifier = Modifier.padding(top = sp.lg, bottom = sp.xs),
            )
        }
        if (!results.vjepaAvailable) {
            item {
                VjepaDisabledNotice(modifier = Modifier.padding(horizontal = sp.md, vertical = sp.sm))
            }
        } else if (results.vjepaHits.isEmpty()) {
            item { EmptyHits("No V-JEPA matches. Has this video been re-indexed since enabling V-JEPA?") }
        } else {
            items(results.vjepaHits, key = { "vjepa:${it.videoId}:${it.segmentIndex}" }) { hit ->
                MomentResultRow(hit = hit, onClick = { onHitClick(hit) })
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.padding(start = sp.md + 80.dp + sp.md),
                )
            }
        }
    }
}

@Composable
private fun QueryHeader(startMs: Long, endMs: Long, vjepaAvailable: Boolean) {
    val sp = JemonTheme.spacing
    val scheme = MaterialTheme.colorScheme
    Surface(
        color = scheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .padding(sp.md),
        shape = MaterialTheme.shapes.medium,
    ) {
        Column(
            modifier = Modifier.padding(sp.md),
            verticalArrangement = Arrangement.spacedBy(sp.xs),
        ) {
            Text(
                "Query clip",
                style = MaterialTheme.typography.labelMedium,
                color = scheme.onSurfaceVariant,
            )
            Text(
                formatRange(startMs, endMs),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                if (vjepaAvailable)
                    "Comparing CLIP and V-JEPA results for this moment."
                else
                    "Comparing CLIP only — V-JEPA is disabled on the server.",
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun VjepaDisabledNotice(modifier: Modifier = Modifier) {
    val sp = JemonTheme.spacing
    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer,
        shape = MaterialTheme.shapes.small,
        modifier = modifier,
    ) {
        Text(
            "Set JEMON_RERANK_BACKEND=vjepa on the backend and re-index videos to enable V-JEPA comparison.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onTertiaryContainer,
            modifier = Modifier.padding(sp.md),
        )
    }
}

@Composable
private fun EmptyHits(text: String) {
    val sp = JemonTheme.spacing
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = sp.md, vertical = sp.sm),
        textAlign = TextAlign.Start,
    )
}

@Composable
private fun JudgementBar(
    submitted: JudgementWinner?,
    inFlight: Boolean,
    judgementCount: Int?,
    onPick: (JudgementWinner) -> Unit,
) {
    val sp = JemonTheme.spacing
    val scheme = MaterialTheme.colorScheme
    Surface(
        color = scheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(horizontal = sp.md, vertical = sp.sm)) {
            if (submitted != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(sp.sm),
                    modifier = Modifier.padding(vertical = sp.xs),
                ) {
                    Icon(
                        Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = scheme.primary,
                    )
                    Text(
                        "Recorded: ${submitted.label()}" +
                            (judgementCount?.let { " · $it total judgement${if (it == 1) "" else "s"}" } ?: ""),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            } else {
                Text(
                    "Which list was more relevant?",
                    style = MaterialTheme.typography.labelLarge,
                    color = scheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(sp.xs))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(sp.sm),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    FilledTonalButton(
                        onClick = { onPick(JudgementWinner.CLIP) },
                        enabled = !inFlight,
                        modifier = Modifier.weight(1f),
                    ) { Text("CLIP") }
                    FilledTonalButton(
                        onClick = { onPick(JudgementWinner.VJEPA) },
                        enabled = !inFlight,
                        modifier = Modifier.weight(1f),
                    ) { Text("V-JEPA") }
                    OutlinedButton(
                        onClick = { onPick(JudgementWinner.TIE) },
                        enabled = !inFlight,
                    ) { Text("Tie") }
                    OutlinedButton(
                        onClick = { onPick(JudgementWinner.NEITHER) },
                        enabled = !inFlight,
                    ) { Text("Neither") }
                }
            }
        }
    }
}

private fun JudgementWinner.label(): String = when (this) {
    JudgementWinner.CLIP -> "CLIP wins"
    JudgementWinner.VJEPA -> "V-JEPA wins"
    JudgementWinner.TIE -> "Tie"
    JudgementWinner.NEITHER -> "Neither relevant"
}
