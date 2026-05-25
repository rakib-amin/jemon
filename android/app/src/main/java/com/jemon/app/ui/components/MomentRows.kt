package com.jemon.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jemon.app.data.SearchHit
import com.jemon.app.data.Segment
import com.jemon.app.ui.formatRange
import com.jemon.app.ui.theme.JemonTheme

@Composable
fun MomentResultRow(
    hit: SearchHit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val sp = JemonTheme.spacing
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = sp.md, vertical = sp.sm)
            .semantics {
                contentDescription = "${hit.videoTitle}, ${formatRange(hit.startMs, hit.endMs)}, " +
                    "relevance ${"%.2f".format(hit.score)}"
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(sp.md),
    ) {
        ThumbnailBox(
            url = hit.thumbnailUrl,
            contentDescription = "${hit.videoTitle} thumbnail",
            widthDp = 80,
            heightDp = 56,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = hit.videoTitle,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.size(2.dp))
            Text(
                text = formatRange(hit.startMs, hit.endMs),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        ScoreChip(score = hit.score)
    }
}

@Composable
fun SegmentRow(
    segment: Segment,
    onClick: () -> Unit,
    onCompare: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val sp = JemonTheme.spacing
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = sp.md, vertical = sp.sm)
            .semantics {
                contentDescription = "Segment ${segment.segmentIndex}, " +
                    formatRange(segment.startMs, segment.endMs)
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(sp.md),
    ) {
        ThumbnailBox(
            url = segment.thumbnailUrl,
            contentDescription = "Segment ${segment.segmentIndex} thumbnail",
            widthDp = 72,
            heightDp = 48,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = formatRange(segment.startMs, segment.endMs),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        if (onCompare != null) {
            // IconButton's own clickable wins over the outer row click, so
            // tapping the icon launches compare while tapping elsewhere plays.
            IconButton(onClick = onCompare) {
                Icon(
                    Icons.Filled.CompareArrows,
                    contentDescription = "Find similar moments to this segment",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Icon(
            Icons.Filled.PlayCircle,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(28.dp),
        )
    }
}
