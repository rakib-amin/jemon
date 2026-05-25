package com.jemon.app.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.jemon.app.data.JobStatus
import com.jemon.app.ui.theme.JemonTheme

private data class BadgeStyle(
    val label: String,
    val icon: ImageVector,
    val iconTint: Color,
    val containerColor: Color,
    val textColor: Color,
    val spokenStatus: String,
)

@Composable
private fun styleFor(status: JobStatus): BadgeStyle {
    val scheme = MaterialTheme.colorScheme
    val statusColors = JemonTheme.statusColors
    return when (status) {
        JobStatus.PENDING -> BadgeStyle(
            label = "Queued",
            icon = Icons.Filled.HourglassTop,
            iconTint = scheme.onSurfaceVariant,
            containerColor = scheme.surfaceContainer,
            textColor = scheme.onSurface,
            spokenStatus = "Queued",
        )
        JobStatus.PROCESSING -> BadgeStyle(
            label = "Indexing",
            icon = Icons.Filled.AutoAwesome,
            iconTint = statusColors.indexing,
            containerColor = scheme.surfaceContainer,
            textColor = scheme.onSurface,
            spokenStatus = "Indexing",
        )
        JobStatus.READY -> BadgeStyle(
            label = "Ready",
            icon = Icons.Filled.CheckCircle,
            iconTint = statusColors.ready,
            containerColor = scheme.surfaceContainer,
            textColor = scheme.onSurface,
            spokenStatus = "Ready",
        )
        JobStatus.FAILED -> BadgeStyle(
            label = "Failed",
            icon = Icons.Filled.Error,
            iconTint = scheme.error,
            containerColor = scheme.errorContainer,
            textColor = scheme.onErrorContainer,
            spokenStatus = "Failed",
        )
        JobStatus.UNKNOWN -> BadgeStyle(
            label = "—",
            icon = Icons.Filled.HourglassTop,
            iconTint = scheme.onSurfaceVariant,
            containerColor = scheme.surfaceContainer,
            textColor = scheme.onSurface,
            spokenStatus = "Unknown",
        )
    }
}

@Composable
fun StatusBadge(
    status: JobStatus,
    modifier: Modifier = Modifier,
) {
    val s = styleFor(status)
    Surface(
        modifier = modifier.semantics { contentDescription = "Status: ${s.spokenStatus}" },
        shape = CircleShape,
        color = s.containerColor,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = s.icon,
                contentDescription = null,
                tint = s.iconTint,
                modifier = Modifier.size(14.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = s.label,
                style = MaterialTheme.typography.labelMedium,
                color = s.textColor,
            )
        }
    }
}

/**
 * Upload-flow specific status (Preparing/Uploading), which doesn't map cleanly
 * onto the backend's job status. Renders with the same chip styling.
 */
@Composable
fun UploadStageBadge(label: String, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.semantics { contentDescription = "Status: $label" },
        shape = CircleShape,
        color = scheme.primaryContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Filled.Upload,
                contentDescription = null,
                tint = scheme.onPrimaryContainer,
                modifier = Modifier.size(14.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = scheme.onPrimaryContainer,
            )
        }
    }
}
