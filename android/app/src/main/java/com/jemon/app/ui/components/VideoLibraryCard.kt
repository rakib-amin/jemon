package com.jemon.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.jemon.app.data.JobStatus
import com.jemon.app.data.Video
import com.jemon.app.ui.formatDuration
import com.jemon.app.ui.theme.JemonTheme

@Composable
fun VideoLibraryCard(
    video: Video,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val sp = JemonTheme.spacing
    val scheme = MaterialTheme.colorScheme
    val showProgress = video.status == JobStatus.PROCESSING || video.status == JobStatus.PENDING

    Card(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = "${video.filename}, ${video.status.name.lowercase()}" },
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp, pressedElevation = 0.dp),
    ) {
        Column {
            Row(
                modifier = Modifier.padding(sp.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ThumbnailBox(
                    url = video.thumbnailUrl,
                    contentDescription = "${video.filename} thumbnail",
                    widthDp = 104,
                    heightDp = 72,
                )
                Spacer(Modifier.width(sp.md))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(sp.xs)) {
                    Text(
                        text = video.filename,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${formatDuration(video.durationSeconds)} · ${video.segmentCount} segments",
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.onSurfaceVariant,
                    )
                    StatusBadge(status = video.status)
                }
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                )
            }
            if (showProgress) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = scheme.primary,
                    trackColor = scheme.surfaceContainerHighest,
                )
            }
        }
    }
}

@Composable
internal fun ThumbnailBox(
    url: String?,
    contentDescription: String,
    widthDp: Int,
    heightDp: Int,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val thumbShape = RoundedCornerShape(12.dp)
    val box = Modifier
        .size(width = widthDp.dp, height = heightDp.dp)
        .clip(thumbShape)
        .border(width = 0.5.dp, color = scheme.outlineVariant, shape = thumbShape)

    if (url == null) {
        Box(
            modifier = box
                .background(scheme.surfaceContainerHigh)
                .then(modifier),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Filled.VideoFile,
                contentDescription = contentDescription,
                tint = scheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
            )
        }
    } else {
        SubcomposeAsyncImage(
            model = url,
            contentDescription = contentDescription,
            modifier = box.then(modifier),
            contentScale = ContentScale.Crop,
            loading = {
                Box(modifier = Modifier.fillMaxSize().background(shimmerBrush()))
            },
            error = {
                Box(
                    modifier = Modifier.fillMaxSize().background(scheme.surfaceContainerHigh),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.VideoFile,
                        contentDescription = contentDescription,
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp),
                    )
                }
            },
        )
    }
}
