package com.jemon.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.jemon.app.ui.components.ScoreChip
import com.jemon.app.ui.theme.JemonTheme
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
fun PlayerScreen(
    streamUrl: String,
    startMs: Long,
    endMs: Long,
    videoTitle: String,
    score: Double?,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val sp = JemonTheme.spacing

    val exoPlayer = remember(streamUrl) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(streamUrl))
            prepare()
            seekTo(startMs.coerceAtLeast(0L))
            playWhenReady = true
        }
    }

    var currentMs by remember { mutableLongStateOf(startMs.coerceAtLeast(0L)) }
    var totalMs by remember { mutableLongStateOf(0L) }
    var didAutoPause by remember { mutableStateOf(false) }

    // Poll position so the slider tracks playback.
    LaunchedEffect(exoPlayer) {
        while (true) {
            currentMs = exoPlayer.currentPosition
            if (totalMs == 0L) totalMs = exoPlayer.duration.coerceAtLeast(0L)
            // Auto-pause at endMs (once per playback session)
            if (endMs > 0 && !didAutoPause && currentMs >= endMs) {
                exoPlayer.pause()
                exoPlayer.seekTo(endMs)
                didAutoPause = true
            }
            delay(100)
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    if (totalMs == 0L) totalMs = exoPlayer.duration.coerceAtLeast(0L)
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    Scaffold(
        containerColor = Color.Black,
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White,
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White,
                    actionIconContentColor = Color.White,
                ),
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(Color.Black),
        ) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        player = exoPlayer
                        useController = true
                        contentDescription = "Video player, $videoTitle"
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f),
            )

            MomentRangeBar(
                startMs = startMs,
                endMs = endMs,
                currentMs = currentMs,
                totalMs = totalMs.coerceAtLeast(endMs),
                onScrub = { value ->
                    exoPlayer.seekTo(value.toLong())
                    didAutoPause = false
                },
            )

            Column(
                modifier = Modifier.padding(sp.md),
                verticalArrangement = Arrangement.spacedBy(sp.sm),
            ) {
                Text(
                    videoTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(sp.sm)) {
                    AssistChip(
                        onClick = {},
                        enabled = false,
                        label = { Text(formatRange(startMs, endMs)) },
                        leadingIcon = { Icon(Icons.Filled.Timer, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        colors = AssistChipDefaults.assistChipColors(
                            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            disabledLabelColor = MaterialTheme.colorScheme.onSurface,
                            disabledLeadingIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                        border = null,
                    )
                    if (score != null) ScoreChip(score = score)
                }
            }

            Spacer(Modifier.weight(1f))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = sp.md, vertical = sp.md),
                horizontalArrangement = Arrangement.spacedBy(sp.sm),
            ) {
                FilledTonalButton(
                    onClick = {
                        exoPlayer.seekTo(startMs.coerceAtLeast(0L))
                        exoPlayer.play()
                        didAutoPause = false
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Filled.Replay, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("Replay moment")
                }
            }
        }
    }
}

@Composable
private fun MomentRangeBar(
    startMs: Long,
    endMs: Long,
    currentMs: Long,
    totalMs: Long,
    onScrub: (Float) -> Unit,
) {
    val sp = JemonTheme.spacing
    val safeTotal = totalMs.coerceAtLeast(1L)
    Column(modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = sp.md, vertical = sp.sm),
    ) {
        Slider(
            value = currentMs.toFloat().coerceIn(0f, safeTotal.toFloat()),
            onValueChange = onScrub,
            valueRange = 0f..safeTotal.toFloat(),
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = Color.White.copy(alpha = 0.25f),
            ),
            modifier = Modifier
                .fillMaxWidth()
                .semantics {
                    contentDescription = "Playback position, ${formatTime(currentMs)} of ${formatTime(safeTotal)}"
                },
        )
        Row(modifier = Modifier.fillMaxWidth()) {
            Text(
                formatTime(currentMs),
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
            )
            Spacer(Modifier.weight(1f))
            Text(
                "moment ${formatRange(startMs, endMs)} · total ${formatTime(safeTotal)}",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.7f),
            )
        }
    }
}
